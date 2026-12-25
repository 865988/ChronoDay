package com.chronoday.app.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class WebDavBackupFile(
    val fileName: String,
    val sizeBytes: Long,
    val lastModified: String
)

/**
 * 纯 OkHttp 实现的轻量 WebDAV 客户端（兼容坚果云、群晖/威联通/飞牛 NAS、AList、Nextcloud、Koofr 等）。
 * - 零第三方云盘 SDK 依赖；
 * - 自动创建目标目录，按时间戳保存快照并自动保留最近 5 份历史备份。
 */
class WebDavSyncClient(
    private val okHttpClient: OkHttpClient
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val fileTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            ensureRemoteDir(config)
            val files = listBackupsInternal(config)
            "连接成功，云端目录已有 ${files.size} 份备份"
        }
    }

    suspend fun uploadBackup(config: WebDavConfig, jsonContent: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            ensureRemoteDir(config)

            val fileName = "$BACKUP_PREFIX${LocalDateTime.now().format(fileTimeFormatter)}.json"
            val fileUrl = buildDirUrl(config) + fileName
            val request = Request.Builder()
                .url(fileUrl)
                .header("Authorization", authHeader(config))
                .put(jsonContent.toRequestBody(jsonMediaType))
                .build()

            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException(formatHttpError(resp.code, "上传备份失败"))
                }
            }

            // 仅保留最新 5 份历史快照，自动清理更早的旧备份
            runCatching {
                val all = listBackupsInternal(config)
                if (all.size > MAX_CLOUD_SNAPSHOTS) {
                    all.drop(MAX_CLOUD_SNAPSHOTS).forEach { old ->
                        deleteFileInternal(config, old.fileName)
                    }
                }
            }
            fileName
        }
    }

    suspend fun listBackups(config: WebDavConfig): Result<List<WebDavBackupFile>> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            ensureRemoteDir(config)
            listBackupsInternal(config)
        }
    }

    suspend fun downloadBackup(config: WebDavConfig, fileName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            validateConfig(config)
            val fileUrl = buildDirUrl(config) + fileName
            val request = Request.Builder()
                .url(fileUrl)
                .header("Authorization", authHeader(config))
                .get()
                .build()

            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException(formatHttpError(resp.code, "下载备份失败"))
                }
                resp.body?.string()?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("云端备份文件为空")
            }
        }
    }

    private fun ensureRemoteDir(config: WebDavConfig) {
        val dirUrl = buildDirUrl(config)
        val mkcol = Request.Builder()
            .url(dirUrl)
            .header("Authorization", authHeader(config))
            .method("MKCOL", ByteArray(0).toRequestBody(null))
            .build()

        okHttpClient.newCall(mkcol).execute().use { resp ->
            // 201 Created / 405 Method Not Allowed (目录已存在) / 200 / 204 均视为成功
            if (resp.code !in listOf(200, 201, 204, 301, 302, 405)) {
                throw IllegalStateException(formatHttpError(resp.code, "创建或访问云端目录失败"))
            }
        }
    }

    private fun listBackupsInternal(config: WebDavConfig): List<WebDavBackupFile> {
        val propfindBody = """
            <?xml version="1.0" encoding="utf-8" ?>
            <D:propfind xmlns:D="DAV:">
              <D:prop>
                <D:getcontentlength/>
                <D:getlastmodified/>
              </D:prop>
            </D:propfind>
        """.trimIndent()

        val request = Request.Builder()
            .url(buildDirUrl(config))
            .header("Authorization", authHeader(config))
            .header("Depth", "1")
            .method("PROPFIND", propfindBody.toRequestBody(xmlMediaType))
            .build()

        val xml = okHttpClient.newCall(request).execute().use { resp ->
            if (resp.code != 207 && !resp.isSuccessful) {
                throw IllegalStateException(formatHttpError(resp.code, "读取云端目录失败"))
            }
            resp.body?.string().orEmpty()
        }

        val responseRegex = Regex("<(?:[a-zA-Z0-9_-]+:)?response\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?response>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val hrefRegex = Regex("<(?:[a-zA-Z0-9_-]+:)?href\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?href>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val lenRegex = Regex("<(?:[a-zA-Z0-9_-]+:)?getcontentlength\\b[^>]*>(\\d+)</(?:[a-zA-Z0-9_-]+:)?getcontentlength>", RegexOption.IGNORE_CASE)
        val modRegex = Regex("<(?:[a-zA-Z0-9_-]+:)?getlastmodified\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?getlastmodified>", RegexOption.IGNORE_CASE)

        return responseRegex.findAll(xml).mapNotNull { match ->
            val block = match.groupValues[1]
            val rawHref = hrefRegex.find(block)?.groupValues?.get(1)?.trim() ?: return@mapNotNull null
            val decoded = runCatching { URLDecoder.decode(rawHref, "UTF-8") }.getOrDefault(rawHref)
            val fileName = decoded.trimEnd('/').substringAfterLast('/')
            if (!fileName.startsWith(BACKUP_PREFIX) || !fileName.endsWith(".json")) {
                return@mapNotNull null
            }
            val size = lenRegex.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val mod = modRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            WebDavBackupFile(
                fileName = fileName,
                sizeBytes = size,
                lastModified = mod
            )
        }.sortedByDescending { it.fileName }.toList()
    }

    private fun deleteFileInternal(config: WebDavConfig, fileName: String) {
        val req = Request.Builder()
            .url(buildDirUrl(config) + fileName)
            .header("Authorization", authHeader(config))
            .delete()
            .build()
        okHttpClient.newCall(req).execute().close()
    }

    private fun validateConfig(config: WebDavConfig) {
        require(config.serverUrl.isNotBlank()) { "请填写 WebDAV 服务器地址" }
        require(config.serverUrl.trim().startsWith("https://")) { "出于安全要求，WebDAV 服务器地址需使用 https://" }
        require(config.username.isNotBlank()) { "请填写 WebDAV 账号" }
        require(config.password.isNotBlank()) { "请填写 WebDAV 应用密码" }
    }

    private fun buildDirUrl(config: WebDavConfig): String {
        val base = config.serverUrl.trim().trimEnd('/')
        val dir = config.remoteDir.trim().trim('/').ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR }
        return "$base/$dir/"
    }

    private fun authHeader(config: WebDavConfig): String =
        Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)

    private fun formatHttpError(code: Int, fallback: String): String = when (code) {
        401 -> "账号或应用密码错误（401），坚果云请使用「应用专用密码」"
        403 -> "没有访问权限（403），请检查目录权限或应用密码"
        404 -> "服务器地址路径不存在（404），请检查 WebDAV 地址"
        else -> "$fallback（HTTP $code）"
    }

    companion object {
        private const val BACKUP_PREFIX = "chronoday_backup_"
        private const val MAX_CLOUD_SNAPSHOTS = 5
    }
}
