package com.emill21.nesos

import android.app.Application
import android.content.Context
import kotlin.concurrent.thread

/** Starts reading the icon library early, so icons are ready before they're needed. */
class NesosApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        IconLibrary.start(this)
        PicStore.start(this)
    }
}

/**
 * More of Android's own Material icons than the ones built into [Glyphs], kept in assets/icons/android.txt,
 * one per line: name|label|path. Their keys start with "a-".
 *
 * An older, bigger set (library.txt, keys starting with "m-") isn't offered anymore. It's only read
 * if one of its icons was picked before, so those keep working.
 */
object IconLibrary {
    class Entry(val key: String, val label: String, val path: String)

    private const val ANDROID = "a-"
    private const val OLD = "m-"
    @Volatile private var ctx: Context? = null

    fun start(c: Context) {
        val app = c.applicationContext
        ctx = app
        thread(name = "nesos-icons") {
            android.size
            if (Prefs.sp(app).all.values.any { it is String && ":$OLD" in it }) old.size
        }
    }

    private fun read(file: String, entry: (List<String>) -> Entry?): Map<String, Entry> {
        val c = ctx ?: return emptyMap()
        return try {
            c.assets.open("icons/$file").bufferedReader().useLines { lines -> lines.mapNotNull { entry(it.split('|')) }.associateBy { it.key } }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private val android by lazy { read("android.txt") { f -> if (f.size == 3) Entry(ANDROID + f[0], f[1], f[2]) else null } }
    private val old by lazy { read("library.txt") { f -> if (f.size == 5) Entry(OLD + f[0], f[1], f[4]) else null } }

    fun get(key: String): Entry? = when {
        key.startsWith(ANDROID) -> android[key]
        key.startsWith(OLD) -> old[key]
        else -> null
    }
}
