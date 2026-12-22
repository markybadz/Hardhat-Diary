package com.example.sitelog.pdf

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.example.sitelog.data.RootCause

/** Draws a fishbone (cause and effect) diagram. Used for the PDF report and for the preview in the app. */
object FishboneDrawer {
    private val ink = Color.rgb(31, 41, 55)
    private val bone = Color.rgb(20, 83, 45)
    private val head = Color.rgb(185, 28, 28)

    /** Draws into the rectangle [x, y, x+w, y+h]. [unit] scales every size (1 = report size at 515 pt wide). */
    fun draw(c: Canvas, x: Float, y: Float, w: Float, h: Float, problem: String, causes: Map<String, List<String>>, unit: Float = 1f) {
        val u = unit
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bone; style = Paint.Style.STROKE; strokeWidth = 1.6f * u; strokeCap = Paint.Cap.ROUND }
        val thin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(156, 163, 175); style = Paint.Style.STROKE; strokeWidth = 0.7f * u }
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = bone; textSize = 8.5f * u; typeface = Typeface.DEFAULT_BOLD }
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 6.8f * u }
        val headW = w * 0.2f
        val spineY = y + h / 2f
        val spineEnd = x + w - headW
        c.drawLine(x + 4f * u, spineY, spineEnd, spineY, line)
        // arrow head into the problem box
        val ah = Path().apply { moveTo(spineEnd, spineY); lineTo(spineEnd - 7f * u, spineY - 4f * u); lineTo(spineEnd - 7f * u, spineY + 4f * u); close() }
        c.drawPath(ah, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bone; style = Paint.Style.FILL })
        // problem box
        val box = RectF(spineEnd, y + h * 0.28f, x + w, y + h * 0.72f)
        c.drawRoundRect(box, 5f * u, 5f * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(254, 242, 242); style = Paint.Style.FILL })
        c.drawRoundRect(box, 5f * u, 5f * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = head; style = Paint.Style.STROKE; strokeWidth = 1.2f * u })
        val ptp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = head; textSize = 8f * u; typeface = Typeface.DEFAULT_BOLD }
        val pw = (box.width() - 8f * u).toInt().coerceAtLeast(20)
        val pl = StaticLayout.Builder.obtain(problem.ifBlank { "Problem" }, 0, problem.ifBlank { "Problem" }.length, ptp, pw).setMaxLines(5).setEllipsize(TextUtils.TruncateAt.END).build()
        c.save(); c.translate(box.left + 4f * u, box.centerY() - pl.height / 2f); pl.draw(c); c.restore()

        val cats = RootCause.CATEGORIES
        val region = (spineEnd - x - 14f * u) / 3f
        for ((idx, cat) in cats.withIndex()) {
            val top = idx < 3
            val col = idx % 3
            val bx = x + 14f * u + col * region + region * 0.52f // where the bone leaves its label
            val joinX = bx + region * 0.28f
            val ly = if (top) y + 11f * u else y + h - 3f * u
            val startY = if (top) y + 14f * u else y + h - 14f * u
            c.drawLine(bx, startY, joinX, spineY, line)
            c.drawText(cat, bx - label.measureText(cat) / 2f, ly, label)
            val list = causes[cat].orEmpty()
            val shown = list.take(RootCause.MAX_CAUSES_SHOWN)
            val maxTextW = region * 0.5f
            for ((k, cause) in shown.withIndex()) {
                val t = (k + 1f) / (RootCause.MAX_CAUSES_SHOWN + 1f)
                val px = bx + (joinX - bx) * t
                val py = startY + (spineY - startY) * t
                c.drawLine(px - 10f * u, py, px, py, thin)
                val txt = TextUtils.ellipsize(cause, small, maxTextW, TextUtils.TruncateAt.END).toString()
                c.drawText(txt, px - 12f * u - small.measureText(txt), py + 2.4f * u, small)
            }
            if (list.size > shown.size) {
                val py = startY + (spineY - startY) * 0.96f
                c.drawText("+${list.size - shown.size} more", bx + (joinX - bx) * 0.9f - 28f * u, py + (if (top) 8f else -4f) * u, small)
            }
        }
    }

    /** White-background bitmap for the in-app preview. */
    fun bitmap(problem: String, causes: Map<String, List<String>>, widthPx: Int = 1100): Bitmap {
        val u = widthPx / 515f
        val h = (190f * u).toInt()
        val b = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.WHITE)
        draw(c, 6f * u, 4f * u, widthPx - 12f * u, h - 8f * u, problem, causes, u)
        return b
    }
}
