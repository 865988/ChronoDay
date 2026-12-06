package com.chronoday.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.chronoday.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val remoteBuildNumber: Int?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : ApkDownloadState
    data class Completed(val apkFile: File) : ApkDownloadState
    data class Failed(val message: String) : ApkDownloadState
}

object UpdateVersionParser {
    private val buildTagRegex = Regex("""build-(\d+)(?:-.*)?""", RegexOption.IGNORE_CASE)
    private val semverRegex = Regex("""v?(\d+)\.(\d+)\.(\d+)""")

    fun extractBuildNumber(tagName: String): Int? {
        return buildTagRegex.matchEntire(tagName.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun isRemoteNewer(
        remoteTag: String,
        localBuildNumber: Int,
        localVersionName: String
    ): Boolean {
        val remoteBuild = extractBuildNumber(remoteTag)
        if (remoteBuild != null) {
            return remoteBuild > localBuildNumber
        }
        val remoteSemver = parseSemver(remoteTag) ?: return false
        val localSemver = parseSemver(localVersionName) ?: return false
        for (i in 0 until 3) {
            if (remoteSemver[i] != localSemver[i]) {
                return remoteSemver[i] > localSemver[i]
            }
        }
        return false
    }

    private fun parseSemver(text: String): List<Int>? {
        val m = semverRegex.find(text.trim()) ?: return null
        return listOf(
            m.groupValues[1].toIntOrNull() ?: 0,
            m.groupValues[2].toIntOrNull() ?: 0,
            m.groupValues[3].toIntOrNull() ?: 0
        )
    }
}

class AppUpdateRepository(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ChronoDay-Android/${BuildConfig.VERSION_NAME}")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("检查更新失败（HTTP ${resp.code}）")
                }
                val raw = resp.body?.string().orEmpty()
                val dto = json.decodeFromString<GitHubReleaseDto>(raw)
                val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                val remoteBuild = UpdateVersionParser.extractBuildNumber(dto.tagName)
                val isNewer = UpdateVersionParser.isRemoteNewer(
                    remoteTag = dto.tagName,
                    localBuildNumber = BuildConfig.BUILD_NUMBER,
                    localVersionName = BuildConfig.VERSION_NAME
                )
                if (!isNewer) {
                    UpdateCheckResult.UpToDate("v${BuildConfig.VERSION_NAME}")
                } else {
                    UpdateCheckResult.UpdateAvailable(
                        AppReleaseInfo(
                            tagName = dto.tagName,
                            title = dto.name.ifBlank { dto.tagName },
                            releaseNotes = dto.body.ifBlank { "包含最新功能改进与问题修复。" },
                            htmlUrl = dto.htmlUrl,
                            apkDownloadUrl = apkAsset?.browserDownloadUrl,
                            apkFileName = apkAsset?.name,
                            apkSizeBytes = apkAsset?.size ?: 0L,
                            remoteBuildNumber = remoteBuild
                        )
                    )
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error("无法连接更新服务器：${err.message ?: "请检查网络"}")
        }
    }

    fun downloadApk(downloadUrl: String, fileName: String): Flow<ApkDownloadState> = flow {
        emit(ApkDownloadState.Downloading(0, 0L, 0L))
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // 清理旧安装包
        updatesDir.listFiles()?.forEach { it.delete() }
        val targetFile = File(updatesDir, fileName.ifBlank { "ChronoDay-update.apk" })

        val request = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", "ChronoDay-Android/${BuildConfig.VERSION_NAME}")
            .build()

        try {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    emit(ApkDownloadState.Failed("下载失败（HTTP ${resp.code}）"))
                    return@flow
                }
                val body = resp.body ?: run {
                    emit(ApkDownloadState.Failed("下载响应为空"))
                    return@flow
                }
                val total = body.contentLength()
                var downloaded = 0L
                var lastPercent = -1
                body.byteStream().use { input ->
                    targetFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val percent = if (total > 0L) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                            if (percent != lastPercent) {
                                lastPercent = percent
                                emit(ApkDownloadState.Downloading(percent, downloaded, total))
                            }
                        }
                    }
                }
                emit(ApkDownloadState.Completed(targetFile))
            }
        } catch (e: Exception) {
            targetFile.delete()
            emit(ApkDownloadState.Failed("下载中断：${e.message ?: "网络异常"}"))
        }
    }.flowOn(Dispatchers.IO)

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun buildInstallPermissionIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun buildInstallApkIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
