package com.chronoday.app.domain.anniversary

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.chronoday.app.domain.model.AnniversaryComputed
import java.io.File
import java.time.LocalDate

/**
 * 将纪念日渲染为高分辨率渐变海报图片（1080×1440），并通过系统分享面板分享到微信/朋友圈或保存相册。
 */
object AnniversaryPosterHelper {

    fun buildSharePosterIntent(context: Context, computed: AnniversaryComputed): Intent {
        val bitmap = renderPosterBitmap(computed)
        val shareDir = File(context.cacheDir, "shares").apply { mkdirs() }
        shareDir.listFiles()?.forEach { it.delete() }
        val file = File(shareDir, "chronoday_poster_${System.currentTimeMillis()}.png")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "${computed.anniversary.title} · ${computed.prefixLabel} ${computed.primaryDisplayText}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "分享纪念日海报")
    }

    private fun renderPosterBitmap(computed: AnniversaryComputed): Bitmap {
        val width = 1080
        val height = 1440
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val baseColor = computed.anniversary.colorHex.toInt()
        val darkerColor = darkenColor(baseColor, 0.72f)
        val lighterColor = lightenColor(baseColor, 0.22f)

        // 1. 渐变背景
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(darkerColor, baseColor, lighterColor),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. 柔光装饰圆
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 255, 255, 255)
        }
        canvas.drawCircle(width * 0.85f, height * 0.16f, 280f, orbPaint)
        canvas.drawCircle(width * 0.12f, height * 0.84f, 220f, orbPaint)

        // 3. 中央半透明玻璃卡片
        val cardRect = RectF(84f, 190f, width - 84f, height - 210f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardPaint)

        // 4. 分类胶囊标签
        val pillText = "${computed.anniversary.category.label} · ${computed.anniversary.mode.label}"
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillW = pillTextPaint.measureText(pillText) + 84f
        val pillRect = RectF((width - pillW) / 2f, 280f, (width + pillW) / 2f, 356f)
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(65, 255, 255, 255) }
        canvas.drawRoundRect(pillRect, 38f, 38f, pillBgPaint)
        canvas.drawText(pillText, width / 2f, 332f, pillTextPaint)

        // 5. 标题
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(computed.anniversary.title.take(14), width / 2f, 495f, titlePaint)

        // 6. 前缀 + 超大核心数字
        val prefixPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 255, 255, 255)
            textSize = 52f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(computed.prefixLabel, width / 2f, 625f, prefixPaint)

        val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (computed.primaryDisplayText.length > 8) 96f else 142f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(computed.primaryDisplayText, width / 2f, 785f, numberPaint)

        // 7. 副格式（年月日 / 纯天数）
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
            textSize = 42f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(computed.secondaryDisplayText, width / 2f, 870f, subPaint)

        // 8. 里程碑预告（若有）
        computed.milestoneHint?.let { hint ->
            val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(254, 240, 138)
                textSize = 38f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("✦ $hint ✦", width / 2f, 965f, hintPaint)
        }

        // 9. 日期与备注
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 255, 255, 255)
            textSize = 38f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("日期：${computed.dateDescription}", width / 2f, 1085f, datePaint)

        if (computed.anniversary.note.isNotBlank()) {
            canvas.drawText(computed.anniversary.note.take(22), width / 2f, 1148f, datePaint)
        }

        // 10. 底部品牌落款
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        val today = LocalDate.now()
        canvas.drawText("时光天气 · 记录于 ${today.year}.${today.monthValue}.${today.dayOfMonth}", width / 2f, height - 105f, footerPaint)

        return bitmap
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lightenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
