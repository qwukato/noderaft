// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.maket.AppInfo
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A published release, as the app shows it. */
data class UpdateInfo(
    val version: String,
    /** Short lines of what's new (markdown removed). */
    val notes: List<String>,
    val apkUrl: String?,
    val msiUrl: String?,
    val pageUrl: String,
    val apkSize: Long,
    /** The file for the system this app runs on (null = not in this release), and its size in bytes. */
    val fileUrl: String? = null,
    val fileSize: Long = 0L,
)

/**
 * Over-the-air updates from GitHub Releases: the newest published release is the update.
 * Publishing one (Actions → Release → Run workflow) is all it takes for every installed app to offer it.
 */
object Updates {
    var latest by mutableStateOf<UpdateInfo?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    /** Last check failed (offline…). */
    var failed by mutableStateOf(false)
        private set
    /** Download progress 0..1 while an update downloads; null otherwise. */
    var progress by mutableStateOf<Float?>(null)

    val available: Boolean get() = latest?.let { isNewer(it.version, AppInfo.VERSION) } == true

    suspend fun check() {
        if (checking) return
        checking = true
        try {
            val text = app.maket.platform.httpGetText("https://api.github.com/repos/${AppInfo.REPO}/releases/latest")
            val info = text?.let { runCatching { parse(it) }.getOrNull() }
            failed = info == null
            if (info != null) latest = info
        } finally {
            checking = false
        }
    }

    internal fun parse(json: String): UpdateInfo? {
        val o = Repository.json.parseToJsonElement(json).jsonObject
        val tag = o["tag_name"]?.jsonPrimitive?.content ?: return null
        val version = tag.removePrefix("v").removePrefix("build-")
        // Old builds were tagged build-N: not a version, never an update
        if (!version.contains('.')) return null
        val assets = (o["assets"] as? JsonArray)?.map { it.jsonObject } ?: emptyList()
        fun asset(ext: String): JsonObject? = assets.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(ext, ignoreCase = true) == true }
        val apk = asset(".apk")
        val mine = app.maket.platform.updateFiles().firstNotNullOfOrNull { asset(it) }
        return UpdateInfo(
            version = version,
            notes = notesFrom(o["body"]?.jsonPrimitive?.content.orEmpty()),
            apkUrl = apk?.get("browser_download_url")?.jsonPrimitive?.content,
            msiUrl = (asset(".exe") ?: asset(".msi"))?.get("browser_download_url")?.jsonPrimitive?.content,
            pageUrl = o["html_url"]?.jsonPrimitive?.content ?: "https://github.com/${AppInfo.REPO}/releases/latest",
            apkSize = apk?.get("size")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            fileUrl = mine?.get("browser_download_url")?.jsonPrimitive?.content,
            fileSize = mine?.get("size")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
        )
    }

    /** The bullet lines of release notes, without markdown; tables and headings are left out. */
    internal fun notesFrom(body: String): List<String> = body.lines()
        .map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") || it.startsWith("• ") }
        .map { l ->
            l.drop(2)
                .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
                .replace("**", "").replace("__", "").replace("`", "")
                .trim()
        }
        .filter { it.isNotEmpty() }
        .take(8)

    /** "1.10.0" > "1.9.3"; extra parts and suffixes are compared sensibly. */
    fun isNewer(a: String, b: String): Boolean {
        fun parts(v: String) = v.split('.', '-').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** Downloads the file for this system and installs it; without one (or where apps can't do that) opens the release's page. */
    suspend fun install(): Boolean {
        val u = latest ?: return false
        val url = u.fileUrl ?: u.pageUrl
        progress = 0f
        return try {
            app.maket.platform.downloadAndInstall(url) { progress = it }
        } finally {
            progress = null
        }
    }
}
