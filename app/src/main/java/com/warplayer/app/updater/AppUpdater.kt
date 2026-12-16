package com.warplayer.app.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.warplayer.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val buildNumber: Int,
    val tagName: String,
    val releaseName: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

object AppUpdater {
    private const val RELEASES_API = "https://api.github.com/repos/Kayres-Collects/War-Player/releases?per_page=10"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Checks GitHub Releases for a build newer than [BuildConfig.VERSION_CODE].
     * Returns [AppUpdateInfo] if a newer APK is available, or null if up to date / offline.
     */
    suspend fun checkForUpdate(currentBuildCode: Int = BuildConfig.VERSION_CODE): AppUpdateInfo? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(RELEASES_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "War-Player/${BuildConfig.VERSION_NAME}")
                    .build()

                val body = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    resp.body?.string().orEmpty()
                }
                parseLatestUpdate(body, currentBuildCode)
            }.getOrNull()
        }

    internal fun parseLatestUpdate(releasesJson: String, currentBuildCode: Int): AppUpdateInfo? {
        val arr = JSONArray(releasesJson)
        var best: AppUpdateInfo? = null
        val buildRegex = Regex("""build\.(\d+)""", RegexOption.IGNORE_CASE)

        for (i in 0 until arr.length()) {
            val rel = arr.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false)) continue
            val tag = rel.optString("tag_name", "")
            val name = rel.optString("name", tag)
            val buildNum = buildRegex.find(tag)?.groupValues?.get(1)?.toIntOrNull()
                ?: buildRegex.find(name)?.groupValues?.get(1)?.toIntOrNull()
                ?: continue

            if (buildNum <= currentBuildCode) continue

            val assets = rel.optJSONArray("assets") ?: continue
            var apkUrl: String? = null
            var apkSize = 0L
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val assetName = asset.optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl != null && (best == null || buildNum > best.buildNumber)) {
                best = AppUpdateInfo(
                    buildNumber = buildNum,
                    tagName = tag,
                    releaseName = name.ifBlank { tag },
                    downloadUrl = apkUrl,
                    sizeBytes = apkSize
                )
            }
        }
        return best
    }

    /**
     * Downloads the APK to cacheDir/updates/war-player-update.apk, reporting progress 0f..1f.
     */
    suspend fun downloadApk(
        context: Context,
        update: AppUpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
            val apkFile = File(updatesDir, "war-player-build-${update.buildNumber}.apk")

            val req = Request.Builder()
                .url(update.downloadUrl)
                .header("User-Agent", "War-Player/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed: HTTP ${resp.code}")
                val body = resp.body ?: error("Empty download body")
                val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            onProgress(1f)
            apkFile
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
