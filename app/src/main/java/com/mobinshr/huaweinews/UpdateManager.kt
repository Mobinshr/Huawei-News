package com.mobinshr.huaweinews

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class UpdateInfo(
    val version: String,
    val downloadUrl: String,
    val releaseNotes: String,
    val publishedAt: String
)

class UpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkForUpdate(callback: (UpdateInfo?, String?) -> Unit) {
        if (BuildConfig.DEBUG) {
            callback(null, null)
            return
        }
        executor.execute {
            try {
                val update = fetchLatestRelease()
                mainHandler.post { callback(update, null) }
            } catch (error: Exception) {
                mainHandler.post { callback(null, error.message ?: "بررسی به‌روزرسانی ناموفق بود.") }
            }
        }
    }

    private fun fetchLatestRelease(): UpdateInfo? {
        val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "Huawei-News-Android")
        }
        try {
            if (connection.responseCode == 404) return null
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("دریافت اطلاعات نسخه از GitHub ممکن نشد.")
            }
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val release = org.json.JSONObject(json)
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null

            val tag = release.optString("tag_name").removePrefix("v")
            val current = BuildConfig.VERSION_NAME.substringBefore("-")
            if (AppVersion.compare(tag, current) <= 0) return null

            val assets = release.optJSONArray("assets") ?: return null
            var downloadUrl: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                if (asset.optString("name") == APK_ASSET_NAME) {
                    downloadUrl = asset.optString("browser_download_url")
                    break
                }
            }
            if (downloadUrl.isNullOrBlank()) {
                throw IllegalStateException("فایل نصب این نسخه در انتشار GitHub پیدا نشد.")
            }
            return UpdateInfo(
                version = tag,
                downloadUrl = downloadUrl,
                releaseNotes = release.optString("body").take(1500),
                publishedAt = release.optString("published_at")
            )
        } finally {
            connection.disconnect()
        }
    }

    fun downloadAndVerify(
        update: UpdateInfo,
        onProgress: (Int) -> Unit,
        callback: (File?, String?) -> Unit
    ) {
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val folder = File(appContext.cacheDir, "updates")
                if (!folder.exists() && !folder.mkdirs()) {
                    throw IllegalStateException("پوشهٔ موقت به‌روزرسانی ساخته نشد.")
                }
                val apk = File(folder, APK_ASSET_NAME)
                apk.delete()

                connection = URL(update.downloadUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 45_000
                connection.setRequestProperty("User-Agent", "Huawei-News-Android")
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("دانلود APK از GitHub ناموفق بود.")
                }

                val total = connection.contentLengthLong
                var downloaded = 0L
                connection.inputStream.use { input ->
                    apk.outputStream().buffered().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            if (total > 0) {
                                val progress = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                mainHandler.post { onProgress(progress) }
                            }
                        }
                    }
                }

                if (!apk.exists() || apk.length() < 100_000L) {
                    throw IllegalStateException("فایل APK ناقص دانلود شده است.")
                }

                val packageInfo = readPackageInfo(apk.absolutePath)
                    ?: throw IllegalStateException("فایل دانلودشده یک APK معتبر نیست.")
                if (packageInfo.packageName != BuildConfig.RELEASE_APPLICATION_ID) {
                    throw IllegalStateException("این فایل برای برنامهٔ دیگری ساخته شده است.")
                }
                if (AppVersion.compare(packageInfo.versionName.orEmpty(), update.version) != 0) {
                    throw IllegalStateException("شمارهٔ نسخهٔ فایل APK با نسخهٔ انتشار یکسان نیست.")
                }
                val downloadedVersion = if (Build.VERSION.SDK_INT >= 28) {
                    packageInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    packageInfo.versionCode.toLong()
                }
                if (downloadedVersion <= BuildConfig.VERSION_CODE.toLong()) {
                    throw IllegalStateException("نسخهٔ دانلودشده جدیدتر از نسخهٔ نصب‌شده نیست.")
                }

                mainHandler.post { callback(apk, null) }
            } catch (error: Exception) {
                mainHandler.post { callback(null, error.message ?: "به‌روزرسانی ناموفق بود.") }
            } finally {
                connection?.disconnect()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readPackageInfo(path: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= 33) {
            appContext.packageManager.getPackageArchiveInfo(
                path,
                android.content.pm.PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            appContext.packageManager.getPackageArchiveInfo(path, 0)
        }
    }

    fun close() {
        executor.shutdown()
    }

    companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/Mobinshr/Huawei-News/releases/latest"
        const val APK_ASSET_NAME = "Huawei-News.apk"
    }
}
