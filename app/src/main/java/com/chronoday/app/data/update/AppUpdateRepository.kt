package com.chronoday.app.data.update

import com.chronoday.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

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
}
