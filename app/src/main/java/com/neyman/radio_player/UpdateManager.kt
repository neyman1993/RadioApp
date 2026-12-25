package com.neyman.radio_player

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object UpdateManager {
    private const val RELEASES_API = "https://api.github.com/repos/neyman1993/radio_player/releases?per_page=15"

    data class UpdateInfo(
        val version: String,
        val title: String,
        val releaseNotes: String,
        val apkUrl: String,
        val apkSize: Long,
        val htmlUrl: String
    )

    fun getCurrentVersionName(context: Context): String {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
    }

    fun isNewerVersion(remote: String, current: String): Boolean {
        val rClean = remote.trim().removePrefix("v").removePrefix("V").split("-", " ")[0]
        val cClean = current.trim().removePrefix("v").removePrefix("V").split("-", " ")[0]
        val rParts = rClean.split(".").map { it.toIntOrNull() ?: 0 }
        val cParts = cClean.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun extractLocalizedNotes(rawBody: String, lang: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return ""

        val markers = listOf("[lang:$lang]", "[lang:en]", "[lang:ru]")
        for (marker in markers) {
            val startIdx = trimmed.indexOf(marker, ignoreCase = true)
            if (startIdx >= 0) {
                val contentStart = startIdx + marker.length
                val nextMarkerIdx = trimmed.indexOf("[lang:", contentStart, ignoreCase = true)
                val section = if (nextMarkerIdx >= 0) {
                    trimmed.substring(contentStart, nextMarkerIdx)
                } else {
                    trimmed.substring(contentStart)
                }
                return cleanMarkdownForDisplay(section)
            }
        }
        return cleanMarkdownForDisplay(trimmed)
    }

    private fun cleanMarkdownForDisplay(text: String): String {
        return text.lines()
            .joinToString("\n") { line ->
                line.trimStart().let { l ->
                    if (l.startsWith("### ")) l.removePrefix("### ")
                    else if (l.startsWith("## ")) l.removePrefix("## ")
                    else if (l.startsWith("# ")) l.removePrefix("# ")
                    else line
                }
            }
            .trim()
    }

    fun checkForUpdate(context: Context, onResult: (UpdateInfo?, String?) -> Unit) {
        thread {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("User-Agent", "RadioPlayer-Android")
                    setRequestProperty("Accept", "application/vnd.github.v3+json")
                }
                val code = conn.responseCode
                if (code != 200) {
                    onResult(null, "HTTP $code")
                    return@thread
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val releases = org.json.JSONArray(body)
                val currentVersion = getCurrentVersionName(context)
                val lang = context.getSharedPreferences("radio_prefs", Context.MODE_PRIVATE)
                    .getString("language", "system")
                    ?.let { if (it == "system") java.util.Locale.getDefault().language.lowercase(java.util.Locale.ROOT) else it }
                    ?: "ru"

                var latestVersion = ""
                var latestTitle = ""
                var latestApkUrl = ""
                var latestApkSize = 0L
                var latestHtmlUrl = ""
                val combinedNotes = StringBuilder()

                for (rIdx in 0 until releases.length()) {
                    val json = releases.getJSONObject(rIdx)
                    if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) continue

                    var apkUrl = ""
                    var apkSize = 0L
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val assetName = asset.optString("name", "")
                            if (assetName.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url", "")
                                apkSize = asset.optLong("size", 0L)
                                break
                            }
                        }
                    }
                    if (apkUrl.isEmpty()) continue

                    val tagName = json.optString("tag_name", "").trim()
                    val remoteVersion = tagName
                        .removePrefix("android-")
                        .removePrefix("ANDROID-")
                        .removePrefix("v")
                        .removePrefix("V")

                    if (remoteVersion.isEmpty() || !isNewerVersion(remoteVersion, currentVersion)) {
                        break
                    }

                    if (latestVersion.isEmpty()) {
                        latestVersion = remoteVersion
                        latestTitle = json.optString("name", "Radio Player v$remoteVersion")
                        latestApkUrl = apkUrl
                        latestApkSize = apkSize
                        latestHtmlUrl = json.optString("html_url", "https://github.com/neyman1993/radio_player/releases")
                    }

                    val sectionNotes = extractLocalizedNotes(json.optString("body", ""), lang)
                    if (sectionNotes.isNotEmpty()) {
                        if (combinedNotes.isNotEmpty()) {
                            combinedNotes.append("\n\n")
                        }
                        combinedNotes.append(sectionNotes)
                    }
                }

                if (latestVersion.isNotEmpty() && latestApkUrl.isNotEmpty()) {
                    onResult(UpdateInfo(latestVersion, latestTitle, combinedNotes.toString(), latestApkUrl, latestApkSize, latestHtmlUrl), null)
                } else {
                    onResult(null, null)
                }
            } catch (e: Exception) {
                onResult(null, e.localizedMessage ?: e.toString())
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun downloadApk(
        context: Context,
        apkUrl: String,
        expectedSize: Long,
        isCancelled: () -> Boolean,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onFinished: (File?, String?) -> Unit
    ) {
        thread {
            var conn: HttpURLConnection? = null
            try {
                val updateDir = File(context.cacheDir, "update")
                if (!updateDir.exists()) updateDir.mkdirs()
                val tmpFile = File(updateDir, "radio_player.apk.tmp")
                val targetFile = File(updateDir, "radio_player.apk")
                if (tmpFile.exists()) tmpFile.delete()

                conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "RadioPlayer-Android")
                }

                val code = conn.responseCode
                if (code != 200) {
                    onFinished(null, "HTTP $code")
                    return@thread
                }

                val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: expectedSize
                var downloaded = 0L
                var lastNotifyTime = 0L

                BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            if (isCancelled()) {
                                tmpFile.delete()
                                onFinished(null, null)
                                return@thread
                            }
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastNotifyTime >= 150) {
                                lastNotifyTime = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                onProgress(downloaded, totalBytes)
                onFinished(targetFile, null)
            } catch (e: Exception) {
                onFinished(null, e.localizedMessage ?: e.toString())
            } finally {
                conn?.disconnect()
            }
        }
    }
}
