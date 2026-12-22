package com.example.sitelog.pdf

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.example.sitelog.data.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/** Android side of [MinutesLayout]: draws into a PdfDocument. */
object MinutesPdf {
    private class AndroidSurface(val doc: PdfDocument) : MinutesLayout.Surface {
        private var page: PdfDocument.Page? = null
        private var count = 0
        private val canvas get() = page!!.canvas
        private val line = Paint().apply { color = Color.BLACK; strokeWidth = 0.7f }
        private fun paint(size: Float, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = size; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        override fun newPage() {
            finish()
            page = doc.startPage(PdfDocument.PageInfo.Builder(MinutesLayout.W.toInt(), MinutesLayout.H.toInt(), ++count).create())
        }
        fun finish() { page?.let { doc.finishPage(it) }; page = null }
        override fun width(text: String, size: Float, bold: Boolean) = paint(size, bold).measureText(text)
        override fun text(text: String, x: Float, y: Float, size: Float, bold: Boolean) = canvas.drawText(text, x, y, paint(size, bold))
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float) = canvas.drawLine(x1, y1, x2, y2, line)
        override fun aspect(path: String): Float? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            return if (o.outWidth > 0) o.outHeight.toFloat() / o.outWidth else null
        }
        override fun image(path: String, x: Float, y: Float, w: Float, h: Float) {
            // About 200 dpi at printed size keeps the file small and the picture sharp.
            val want = (w * 2.8f).toInt()
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= want) sample *= 2
            val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
            val scaled = if (raw.width > want) Bitmap.createScaledBitmap(raw, want, (raw.height * want / raw.width).coerceAtLeast(1), true) else raw
            canvas.drawBitmap(scaled, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            if (scaled !== raw) raw.recycle()
            scaled.recycle()
        }
    }

    suspend fun build(ctx: Context, dao: SiteDao, meetingId: Long): File {
        val m = dao.meeting(meetingId) ?: error("Minutes missing")
        val project = dao.project(m.projectId) ?: error("Project missing")
        val items = dao.meetingItemsOnce(meetingId)
        val photos = items.associate { i -> i.id to dao.photosOnce("mom", i.id).map { MinutesLayout.Photo(it.path, it.caption) } }
        val safe = "${project.name}_Minutes_${m.number}_${m.date}".replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
        val dir = File(ctx.filesDir, "reports").apply { mkdirs() }
        DataExport.pruneOldFiles(dir, DataExport.retentionDays(ctx))
        val out = File(dir, "${safe}_${SimpleDateFormat("HHmmss", Locale.US).format(Date())}.pdf")
        val doc = PdfDocument()
        try {
            val surface = AndroidSurface(doc)
            MinutesLayout(surface).render(m, project.name, items, photos, "${m.date}_Minutes_${m.number}")
            surface.finish()
            out.outputStream().use { doc.writeTo(it) }
        } catch (t: Throwable) { out.delete(); throw t } finally { runCatching { doc.close() } }
        return out
    }
}
