package com.jenil.expensetracker.services

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale

private const val GITHUB_LATEST_RELEASE_URL =
    "https://api.github.com/repos/jenilvala-app/personal-expense-tracker/releases/latest"
private const val UPDATES_DIR = "updates"

/** Metadata for a newer APK published on GitHub Releases. */
data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val apkUrl: String,
    val apkFileName: String,
    val sizeBytes: Long,
    val releaseNotes: String,
    val releasePageUrl: String,
)

/** Outcome of checking GitHub Releases for an update. */
sealed interface AppUpdateCheckOutcome {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckOutcome
    data class UpToDate(val latestTag: String?) : AppUpdateCheckOutcome
    data class Error(val message: String) : AppUpdateCheckOutcome
}

/** Pure semantic version parser and comparator (pure Kotlin, JVM-testable). */
object AppVersionComparator {
    fun stripPrefix(raw: String): String =
        raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()

    fun parseSegments(raw: String): List<Int> {
        val clean = stripPrefix(raw)
        if (clean.isEmpty()) return emptyList()
        return clean.split('.').mapNotNull { seg ->
            val digits = seg.takeWhile { it.isDigit() }
            digits.toIntOrNull()
        }
    }

    fun isRemoteNewer(currentVersion: String, remoteTagOrVersion: String): Boolean {
        val cur = parseSegments(currentVersion)
        val rem = parseSegments(remoteTagOrVersion)
        if (cur.isEmpty() || rem.isEmpty()) return false
        val len = maxOf(cur.size, rem.size)
        for (i in 0 until len) {
            val c = cur.getOrElse(i) { 0 }
            val r = rem.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}

/** Pure Kotlin parser for GitHub `/releases/latest` JSON responses (JVM-testable). */
object ReleaseJsonParser {
    fun parseLatestRelease(json: String): AppUpdateInfo? {
        val root = runCatching { MiniJsonReader(json).parseObject() }.getOrNull() ?: return null
        if (root["draft"] == true || root["prerelease"] == true) return null

        val tagName = (root["tag_name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val versionName = AppVersionComparator.stripPrefix(tagName).ifEmpty { tagName }
        val releasePageUrl = (root["html_url"] as? String)?.trim().orEmpty()
        val notes = (root["body"] as? String)?.trim().orEmpty()

        val assets = (root["assets"] as? List<*>)?.mapNotNull { it as? Map<*, *> }.orEmpty()
        val apkAssets = assets.filter { asset ->
            val name = (asset["name"] as? String).orEmpty().lowercase(Locale.ENGLISH)
            val url = (asset["browser_download_url"] as? String).orEmpty()
            name.endsWith(".apk") && url.startsWith("https://")
        }
        // Prefer release APK over *-debug.apk if both were ever uploaded.
        val chosenAsset = apkAssets.firstOrNull { asset ->
            !(asset["name"] as? String).orEmpty().lowercase(Locale.ENGLISH).contains("-debug")
        } ?: apkAssets.firstOrNull() ?: return null

        val apkName = (chosenAsset["name"] as? String)?.trim() ?: "Expense_Tracker_$tagName.apk"
        val apkUrl = (chosenAsset["browser_download_url"] as? String)?.trim() ?: return null
        val sizeBytes = (chosenAsset["size"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L

        return AppUpdateInfo(
            tagName = tagName,
            versionName = versionName,
            apkUrl = apkUrl,
            apkFileName = apkName,
            sizeBytes = sizeBytes,
            releaseNotes = notes,
            releasePageUrl = releasePageUrl,
        )
    }

    private class MiniJsonReader(private val text: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?> {
            skipWs()
            return readObject()
        }

        private fun readAny(): Any? {
            skipWs()
            require(pos < text.length) { "Unexpected EOF" }
            return when (text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLit("true", true)
                'f' -> readLit("false", false)
                'n' -> readLit("null", null)
                '-', in '0'..'9' -> readNumber()
                else -> error("Unexpected char '${text[pos]}'")
            }
        }

        private fun readObject(): Map<String, Any?> {
            expect('{')
            val map = linkedMapOf<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                map[key] = readAny()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected , or }")
                }
            }
        }

        private fun readArray(): List<Any?> {
            expect('[')
            val list = mutableListOf<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += readAny()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected , or ]")
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    val esc = text[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = text.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun readNumber(): Number {
            val start = pos
            if (text[pos] == '-') pos++
            while (pos < text.length && text[pos].isDigit()) pos++
            var isFloat = false
            if (pos < text.length && text[pos] == '.') {
                isFloat = true
                pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            val raw = text.substring(start, pos)
            return if (isFloat) raw.toDouble() else raw.toLong()
        }

        private fun readLit(lit: String, v: Any?): Any? {
            require(text.startsWith(lit, pos)) { "Expected $lit" }
            pos += lit.length
            return v
        }

        private fun skipWs() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        private fun expect(c: Char) {
            require(pos < text.length && text[pos] == c) { "Expected '$c'" }
            pos++
        }

        private fun peek(): Char = text.getOrElse(pos) { '\u0000' }
    }
}

/** Handles checking GitHub Releases, streaming the signed APK to private cache, and launching Android's installer. */
object AppUpdateService {
    fun formatMegabytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        return String.format(Locale.ENGLISH, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }

    suspend fun checkLatestRelease(currentVersionName: String): AppUpdateCheckOutcome =
        withContext(Dispatchers.IO) {
            try {
                val conn = (URL(GITHUB_LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "ExpenseTracker-Android/$currentVersionName")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        return@withContext AppUpdateCheckOutcome.Error("Update check failed (HTTP $code).")
                    }
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = ReleaseJsonParser.parseLatestRelease(body)
                        ?: return@withContext AppUpdateCheckOutcome.UpToDate(null)

                    if (AppVersionComparator.isRemoteNewer(currentVersionName, parsed.versionName)) {
                        AppUpdateCheckOutcome.UpdateAvailable(parsed)
                    } else {
                        AppUpdateCheckOutcome.UpToDate(parsed.tagName)
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: UnknownHostException) {
                AppUpdateCheckOutcome.Error("No internet connection.")
            } catch (e: IOException) {
                AppUpdateCheckOutcome.Error(e.localizedMessage ?: "Network error while checking updates.")
            }
        }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        val safeName = info.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "Expense_Tracker_${info.versionName}.apk" }
        val destFile = File(dir, safeName)
        if (destFile.exists() && info.sizeBytes > 0L && destFile.length() == info.sizeBytes) {
            onProgress(info.sizeBytes, info.sizeBytes)
            return@withContext Result.success(destFile)
        }
        val tmpFile = File(dir, "$safeName.tmp")
        var conn: HttpURLConnection? = null
        try {
            var currentUrl = info.apkUrl
            var redirects = 0
            while (true) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 45_000
                    setRequestProperty("Accept", "application/octet-stream")
                }
                val code = conn.responseCode
                if (code in 300..399 && redirects < 5) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (loc.isNullOrBlank()) return@withContext Result.failure(IOException("Missing redirect location."))
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    return@withContext Result.failure(IOException("Download failed (HTTP $code)."))
                }
                break
            }

            val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
            var downloaded = 0L
            var lastReported = 0L
            onProgress(0L, total)

            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 32 * 1024L || (total > 0L && downloaded >= total)) {
                            lastReported = downloaded
                            onProgress(downloaded, total)
                        }
                    }
                    output.flush()
                }
            }

            if (tmpFile.length() < 100_000L) {
                tmpFile.delete()
                return@withContext Result.failure(IOException("Downloaded APK appears incomplete."))
            }
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            onProgress(destFile.length(), if (total > 0L) total else destFile.length())
            Result.success(destFile)
        } catch (_: UnknownHostException) {
            tmpFile.delete()
            Result.failure(IOException("No internet connection."))
        } catch (e: Exception) {
            tmpFile.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    fun clearOldUpdateApks(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, UPDATES_DIR)
            if (dir.exists()) dir.listFiles()?.forEach { it.delete() }
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun createUnknownSourcesIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
