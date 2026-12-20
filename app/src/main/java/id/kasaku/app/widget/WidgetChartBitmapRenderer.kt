package id.kasaku.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

object WidgetChartBitmapRenderer {

    private const val COLOR_SURFACE = 0xFF1E1D28.toInt()
    private const val COLOR_BORDER = 0xFF3F3D52.toInt()
    private const val COLOR_INK = 0xFFFAF6EE.toInt()
    private const val COLOR_MUTED = 0xFFA6A3B8.toInt()
    private const val COLOR_SHADOW = 0xFF08070B.toInt()
    private const val COLOR_YELLOW = 0xFFFFD23F.toInt()
    private const val COLOR_TEAL = 0xFF3CD4C5.toInt()
    private const val COLOR_CORAL = 0xFFFF7AA8.toInt()
    private const val COLOR_PERIWINKLE = 0xFF91A1EC.toInt()

    fun renderDailyBarChartBitmap(
        bars: List<WidgetDailyBar>,
        widthPx: Int = 720,
        heightPx: Int = 240,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (bars.isEmpty()) return bitmap

        val padH = 16f
        val padTop = 14f
        val labelSpace = 38f
        val baseLineY = heightPx - labelSpace
        val chartH = (baseLineY - padTop).coerceAtLeast(24f)
        val maxVal = bars.maxOf { it.amount.coerceAtLeast(0L) }.coerceAtLeast(1L)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_SHADOW
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x333F3D52
            strokeWidth = 2f
        }

        // Subtle horizontal guidelines
        canvas.drawLine(padH, padTop + chartH * 0.25f, widthPx - padH, padTop + chartH * 0.25f, gridPaint)
        canvas.drawLine(padH, padTop + chartH * 0.6f, widthPx - padH, padTop + chartH * 0.6f, gridPaint)

        val slotW = (widthPx - padH * 2f) / bars.size.toFloat()
        val barW = slotW * 0.56f
        val shadowOff = 4f
        val radius = 10f

        bars.forEachIndexed { idx, bar ->
            val cx = padH + slotW * (idx + 0.5f)
            val left = cx - barW / 2f
            val right = cx + barW / 2f

            val frac = (bar.amount.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
            val minH = 12f
            val h = if (bar.amount > 0L) (chartH * frac).coerceAtLeast(minH) else minH
            val top = (baseLineY - h).coerceAtLeast(padTop)

            fillPaint.color = when {
                bar.amount > 0L && bar.amount == maxVal -> COLOR_CORAL
                bar.isToday -> COLOR_YELLOW
                else -> COLOR_TEAL
            }

            val shadowRect = RectF(left + shadowOff, top + shadowOff, right + shadowOff, baseLineY + shadowOff)
            canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)

            val barRect = RectF(left, top, right, baseLineY)
            canvas.drawRoundRect(barRect, radius, radius, fillPaint)
            canvas.drawRoundRect(barRect, radius, radius, borderPaint)

            labelPaint.color = if (bar.isToday) COLOR_YELLOW else COLOR_MUTED
            canvas.drawText(bar.dayLabel, cx, heightPx - 8f, labelPaint)
        }

        canvas.drawLine(padH, baseLineY, widthPx - padH, baseLineY, borderPaint)
        return bitmap
    }

    fun renderMiniSparklineBitmap(
        bars: List<WidgetDailyBar>,
        widthPx: Int = 220,
        heightPx: Int = 64,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (bars.isEmpty()) return bitmap

        val maxVal = bars.maxOf { it.amount.coerceAtLeast(0L) }.coerceAtLeast(1L)
        val slotW = widthPx.toFloat() / bars.size.toFloat()
        val barW = slotW * 0.62f
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val palette = listOf(COLOR_TEAL, COLOR_PERIWINKLE, COLOR_YELLOW, COLOR_CORAL)

        bars.forEachIndexed { idx, bar ->
            val cx = slotW * (idx + 0.5f)
            val left = cx - barW / 2f
            val right = cx + barW / 2f
            val frac = (bar.amount.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
            val h = if (bar.amount > 0L) ((heightPx - 8f) * frac).coerceAtLeast(10f) else 8f
            val top = (heightPx - 4f - h).coerceAtLeast(2f)
            fillPaint.color = if (bar.isToday) COLOR_YELLOW else palette[idx % palette.size]
            val rect = RectF(left, top, right, heightPx - 4f)
            canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
            canvas.drawRoundRect(rect, 5f, 5f, borderPaint)
        }
        return bitmap
    }

    fun renderPieDonutBitmap(
        slices: List<WidgetPieSlice>,
        centerTotalText: String,
        sizePx: Int = 300,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val shadowOff = 6f
        val maxR = sizePx / 2f - shadowOff - 8f
        val innerR = maxR * 0.54f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_SHADOW
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
        }

        canvas.drawCircle(cx + shadowOff, cy + shadowOff, maxR, shadowPaint)
        val oval = RectF(cx - maxR, cy - maxR, cx + maxR, cy + maxR)

        if (slices.isEmpty()) {
            fillPaint.color = 0xFF282636.toInt()
            canvas.drawCircle(cx, cy, maxR, fillPaint)
            canvas.drawCircle(cx, cy, maxR, borderPaint)
        } else {
            val total = slices.sumOf { it.amount }.coerceAtLeast(1L)
            var cursor = -90f
            slices.forEachIndexed { idx, slice ->
                val sweep = if (idx == slices.lastIndex) {
                    (270f - cursor).coerceAtLeast(1f)
                } else {
                    ((slice.amount.toFloat() / total.toFloat()) * 360f).coerceAtLeast(2f)
                }
                fillPaint.color = slice.colorInt
                canvas.drawArc(oval, cursor, sweep, true, fillPaint)
                canvas.drawArc(oval, cursor, sweep, true, borderPaint)
                cursor += sweep
            }
        }

        fillPaint.color = COLOR_SURFACE
        canvas.drawCircle(cx, cy, innerR, fillPaint)
        canvas.drawCircle(cx, cy, innerR, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = if (centerTotalText.length > 9) 24f else 28f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(centerTotalText, cx, baseline, textPaint)

        return bitmap
    }
}
