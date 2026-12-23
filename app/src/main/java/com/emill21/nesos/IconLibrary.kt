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
 * Thousands of extra icons (Material Design Icons, Apache 2.0) kept in assets/icons/library.txt,
 * one per line: name|label|category|search words|path. Their keys start with "m-".
 */
object IconLibrary {
    class Entry(val key: String, val label: String, val category: String, val search: String, val path: String)

    const val PREFIX = "m-"
    @Volatile private var ctx: Context? = null

    fun start(c: Context) {
        ctx = c.applicationContext
        thread(name = "nesos-icons") { byKey.size }
    }

    /** Every icon, sorted by category and then by name. */
    val entries: List<Entry> by lazy {
        val c = ctx ?: return@lazy emptyList()
        try {
            c.assets.open("icons/library.txt").bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val f = line.split('|')
                    if (f.size != 5) null
                    else Entry(PREFIX + f[0], f[1], f[2], (f[1] + " " + f[3]).lowercase(), f[4])
                }.toList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    val categories: List<String> by lazy { entries.map { it.category }.distinct() }

    private val byKey: Map<String, Entry> by lazy { entries.associateBy { it.key } }

    fun get(key: String): Entry? = byKey[key]
}
