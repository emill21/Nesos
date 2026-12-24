package com.emill21.nesos

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject

/** Looks on GitHub for a newer Nesos. It only looks; you download and install it yourself. */
object Updater {
    class Found(val build: Int, val name: String, val url: String, val notes: String)

    private const val API = "https://api.github.com/repos/emill21/Nesos/releases?per_page=20"
    private const val EVERY = 12 * 3600_000L

    /** The number of this build. It goes up by itself with every build GitHub makes. */
    fun current(c: Context): Int = try {
        c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode.toInt()
    } catch (_: Exception) {
        Int.MAX_VALUE
    }

    /** "v1.0.84" and "redesign-84" are both build 84. */
    fun buildOf(tag: String): Int? = Regex("""(\d+)$""").find(tag)?.value?.toIntOrNull()

    /** The newest release in GitHub's answer. Test builds count only if [beta] is on. */
    fun newest(json: String, beta: Boolean): Found? {
        val a = try {
            org.json.JSONArray(json)
        } catch (_: Exception) {
            return null
        }
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            if (o.optBoolean("draft") || (o.optBoolean("prerelease") && !beta)) return@mapNotNull null
            val build = buildOf(o.optString("tag_name")) ?: return@mapNotNull null
            val assets = o.optJSONArray("assets") ?: return@mapNotNull null
            val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") }
                ?: return@mapNotNull null
            val url = apk.optString("browser_download_url")
            if (!url.startsWith("https://github.com/")) return@mapNotNull null
            Found(build, o.optString("name").ifBlank { "Build $build" }, url, o.optString("body").trim())
        }.maxByOrNull { it.build }
    }

    /** Asks GitHub. Call off the main thread. Returns false if it couldn't be reached. */
    fun check(c: Context): Boolean {
        val json = Net.getText(API) ?: return false
        val f = newest(json, Prefs.sp(c).getBoolean(Prefs.UPDATE_BETA, false))
        val e = Prefs.sp(c).edit().putString(Prefs.UPDATE_AT, System.currentTimeMillis().toString())
        if (f != null) e.putString(Prefs.UPDATE_FOUND, JSONObject().put("build", f.build).put("name", f.name).put("url", f.url).put("notes", f.notes).toString())
        else e.remove(Prefs.UPDATE_FOUND)
        e.apply()
        return true
    }

    fun due(c: Context): Boolean {
        val at = Prefs.sp(c).getString(Prefs.UPDATE_AT, "0")?.toLongOrNull() ?: 0L
        return Prefs.bool(c, Prefs.UPDATE_AUTO) && System.currentTimeMillis() - at !in 0..EVERY
    }

    /** The update waiting to be installed, if there is one. */
    fun waiting(c: Context): Found? = try {
        val o = JSONObject(Prefs.sp(c).getString(Prefs.UPDATE_FOUND, null) ?: "{}")
        Found(o.getInt("build"), o.getString("name"), o.getString("url"), o.optString("notes")).takeIf { it.build > current(c) }
    } catch (_: Exception) {
        null
    }

    fun download(c: Context, f: Found) {
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
