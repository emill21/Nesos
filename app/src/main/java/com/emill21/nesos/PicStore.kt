package com.emill21.nesos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * The user's own pictures and GIFs, kept in the app's private storage and used as icons.
 * They are cut to a square and kept small, since the island never shows them bigger than a fingertip.
 */
object PicStore {
    const val PREFIX = "image:"
    private const val SIZE = 144
    private const val MAX_FRAMES = 48
    private const val MAX_BYTES = 25L * 1024 * 1024

    /** One picture, ready to draw. A still has a single frame. */
    private class Pic(val frames: List<Bitmap>, val length: Long)

    private var dir: File? = null
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val loading = HashSet<String>()

    // Only the last few are kept in memory.
    private val cache = object : LinkedHashMap<String, Pic>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pic>?) = size > 6
    }

    fun start(c: Context) {
        dir = File(c.filesDir, "pictures").apply { mkdirs() }
    }

    private fun file(id: String): File? = dir?.let { d -> listOf("gif", "png").map { File(d, "$id.$it") }.firstOrNull { it.exists() } }

    /** Every saved picture, newest first. */
    fun ids(): List<String> = dir?.listFiles()?.map { it.nameWithoutExtension }?.sortedDescending() ?: emptyList()

    fun exists(id: String) = file(id) != null

    fun delete(id: String) {
        file(id)?.delete()
        cache.remove(id)
    }

    /** Saves a picked picture. Returns its id, or null if it can't be used. Call off the main thread. */
    fun add(c: Context, uri: Uri): String? = try {
        val d = dir ?: File(c.filesDir, "pictures").apply { mkdirs() }.also { dir = it }
        val id = "p" + System.currentTimeMillis()
        val gif = c.contentResolver.getType(uri) == "image/gif"
        if (gif) {
            val out = File(d, "$id.gif")
            val tmp = File(c.cacheDir, "$id.tmp")
            var total = 0L
            c.contentResolver.openInputStream(uri)!!.use { input ->
                tmp.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) break
                        o.write(buf, 0, n)
                    }
                }
            }
            val ok = total <= MAX_BYTES && decode(tmp, true) != null && tmp.copyTo(out, true).exists()
            tmp.delete()
            if (ok) id else null
        } else {
            val bmp = still(ImageDecoder.createSource(c.contentResolver, uri))
            File(d, "$id.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            id
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** True while [id] needs new frames drawn: it moves, or it's still being read. */
    fun moving(id: String): Boolean {
        val p = cache[id]
        if (p != null) return p.frames.size > 1
        load(id)
        return id in loading
    }

    /** The picture as it should look at [now], or null while it loads. */
    fun frame(id: String, now: Long): Bitmap? {
        val p = cache[id]
        if (p == null) {
            load(id)
            return null
        }
        if (p.frames.isEmpty()) return null
        if (p.frames.size == 1) return p.frames[0]
        return p.frames[(Math.floorMod(now, p.length) * p.frames.size / p.length).toInt().coerceIn(0, p.frames.size - 1)]
    }

    private fun load(id: String) {
        if (id in loading) return
        val f = file(id)
        if (f == null) {
            cache[id] = Pic(emptyList(), 1)
            return
        }
        loading += id
        worker.execute {
            val pic = try {
                decode(f, f.extension == "gif")
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
            main.post {
                cache[id] = pic ?: Pic(emptyList(), 1)
                loading -= id
                IslandService.instance?.redraw()
            }
        }
    }

    private fun still(src: ImageDecoder.Source): Bitmap {
        val full = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = SIZE * 2f / max(1, min(info.size.width, info.size.height))
            if (k < 1f) dec.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt()))
        }
        val s = min(full.width, full.height)
        return Bitmap.createBitmap(full, (full.width - s) / 2, (full.height - s) / 2, s, s)
    }

    private fun decode(f: File, gif: Boolean): Pic? {
        if (!gif) return Pic(listOf(still(ImageDecoder.createSource(f))), 1)
        val bytes = f.readBytes()
        // Once through for the timing, then again keeping only the frames that will be shown.
        val waits = ArrayList<Int>()
        Gif(bytes).frames { _, ms -> waits += ms }
        if (waits.isEmpty()) return Pic(listOf(still(ImageDecoder.createSource(f))), 1)
        val length = waits.sumOf { it.toLong() }
        val n = if (waits.size == 1) 1 else (length / 40L).coerceIn(2L, MAX_FRAMES.toLong()).toInt()
        val frames = ArrayList<Bitmap>(n)
        val gifFile = Gif(bytes)
        var passed = 0L
        var full: Bitmap? = null
        var frame = 0
        gifFile.frames { px, _ ->
            passed += waits[frame++]
            var small: Bitmap? = null
            // This picture is up for every moment before [passed]; a held frame is shared, not copied.
            while (frames.size < n && length * frames.size / n < passed) {
                val s = small ?: run {
                    val big = full ?: Bitmap.createBitmap(gifFile.width, gifFile.height, Bitmap.Config.ARGB_8888).also { full = it }
                    big.setPixels(px, 0, gifFile.width, 0, 0, gifFile.width, gifFile.height)
                    square(big).also { small = it }
                }
                frames += s
            }
        }
        return if (frames.isEmpty()) null else Pic(frames, max(1L, length))
    }

    /** The middle square of [b], at icon size. */
    private fun square(b: Bitmap): Bitmap {
        val s = min(b.width, b.height)
        val from = android.graphics.Rect((b.width - s) / 2, (b.height - s) / 2, (b.width + s) / 2, (b.height + s) / 2)
        return Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(b, from, android.graphics.Rect(0, 0, SIZE, SIZE), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        }
    }
}
