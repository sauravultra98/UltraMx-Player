package com.sauravultra.ultramx.ota

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.sauravultra.ultramx.BuildConfig
import com.sauravultra.ultramx.data.OtaReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class OtaCheckResult {
    data class UpdateAvailable(val release: OtaReleaseInfo) : OtaCheckResult()
    data class UpToDate(val currentVersionName: String, val remote: OtaReleaseInfo?) : OtaCheckResult()
    data class Error(val message: String) : OtaCheckResult()
}

object OtaUpdateManager {

    suspend fun checkForUpdates(): OtaCheckResult = withContext(Dispatchers.IO) {
        try {
            val fromUpdateJson = fetchUpdateJson(BuildConfig.OTA_URL)
            val release = fromUpdateJson ?: fetchLatestGitHubReleaseApi()
                ?: return@withContext OtaCheckResult.Error("No release metadata found on GitHub yet.")

            if (release.versionCode > BuildConfig.VERSION_CODE) {
                OtaCheckResult.UpdateAvailable(release)
            } else {
                OtaCheckResult.UpToDate(BuildConfig.VERSION_NAME, release)
            }
        } catch (e: Exception) {
            OtaCheckResult.Error(e.localizedMessage ?: "Failed to check OTA updates.")
        }
    }

    private fun fetchUpdateJson(urlString: String): OtaReleaseInfo? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "UltraMxPlayer/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(body)
            OtaReleaseInfo(
                versionCode = json.optInt("versionCode", 0),
                versionName = json.optString("versionName", ""),
                apkName = json.optString("apkName", "UltraMxPlayer.apk"),
                apkUrl = json.optString("apkUrl", ""),
                changelog = json.optString("changelog", ""),
                publishedAt = json.optString("publishedAt", "")
            ).takeIf { it.apkUrl.isNotBlank() && it.versionCode > 0 }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchLatestGitHubReleaseApi(): OtaReleaseInfo? {
        val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "UltraMxPlayer/${BuildConfig.VERSION_NAME}")
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return null
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        val assets = json.optJSONArray("assets") ?: return null
        var apkName = ""
        var apkUrl = ""
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name", "")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkName = name
                apkUrl = asset.optString("browser_download_url", "")
                break
            }
        }
        if (apkUrl.isBlank()) return null
        val versionName = Regex("v(\\d+\\.\\d+\\.\\d+)").find(apkName)?.groupValues?.get(1)
            ?: json.optString("tag_name", BuildConfig.VERSION_NAME)
        return OtaReleaseInfo(
            versionCode = BuildConfig.VERSION_CODE + 1,
            versionName = versionName,
            apkName = apkName,
            apkUrl = apkUrl,
            changelog = json.optString("body", "Latest GitHub Release"),
            publishedAt = json.optString("published_at", "")
        )
    }

    suspend fun downloadApk(
        context: Context,
        release: OtaReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val otaDir = File(context.cacheDir, "ota").apply { mkdirs() }
            otaDir.listFiles()?.forEach { if (it.name != release.apkName) it.delete() }
            val destFile = File(otaDir, release.apkName.ifBlank { "UltraMxPlayer-update.apk" })

            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "UltraMxPlayer/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(IllegalStateException("HTTP ${conn.responseCode} downloading APK"))
            }

            val total = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        withContext(Dispatchers.Main) {
                            onProgress(downloaded, total)
                        }
                    }
                    output.flush()
                }
            }
            conn.disconnect()
            Result.success(destFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun installApk(context: Context, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
