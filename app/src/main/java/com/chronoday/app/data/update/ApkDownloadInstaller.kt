package com.chronoday.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * App 内 APK 流式下载与系统安装器拉起工具：
 * - 流式写入 cacheDir/updates/ 并实时回调已下载字节与总字节；
 * - 下载完毕校验文件有效性后，通过 FileProvider 拉起系统安装界面；
 * - 若未授予「安装未知应用」权限，自动跳转授权页。
 */
object ApkDownloadInstaller {

    suspend fun downloadApk(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "chronoday_update.apk")
            val tempFile = File(updatesDir, "chronoday_update.apk.part")
            if (tempFile.exists()) tempFile.delete()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ChronoDay-Android")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("空响应体")
                val totalBytes = body.contentLength()
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                var lastReportMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastReportMs = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (tempFile.length() < 512 * 1024L) {
                tempFile.delete()
                throw IllegalStateException("下载的安装包不完整，请改用浏览器下载")
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            targetFile
        }
    }

    /**
     * 拉起系统 APK 安装器；若缺少「允许安装未知应用」权限则先引导去系统授权页。
     * 返回 true 表示已调起安装器，false 表示跳转了授权页。
     */
    fun launchInstall(context: Context, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }
}
