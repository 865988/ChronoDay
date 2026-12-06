package com.chronoday.app.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 将用户从相册选择的壁纸按合理分辨率采样并保存到应用私有目录，
 * 避免系统重启后 URI 临时权限失效，同时防止大图 OOM。
 */
object WallpaperStorage {

    private const val MAX_DIMENSION = 1600

    suspend fun saveWallpaperFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            require(boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) { "无法解析所选图片" }

            var sampleSize = 1
            while ((boundsOpts.outWidth / sampleSize) > MAX_DIMENSION ||
                (boundsOpts.outHeight / sampleSize) > MAX_DIMENSION
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: error("读取图片失败")

            // 每次使用带时间戳的新文件名，确保 Compose 立即刷新而不会命中旧路径缓存
            val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, "wallpaper_${System.currentTimeMillis()}.jpg")
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bitmap.recycle()
            target.absolutePath
        }
    }

    suspend fun clearWallpaper(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            File(context.filesDir, "wallpapers").listFiles()?.forEach { it.delete() }
        }
    }

    suspend fun loadWallpaperBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        val file = File(path)
        if (!file.exists()) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }
}
