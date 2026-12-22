package com.example.sitelog.pdf

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.sitelog.data.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/** Builds a multi-page A4 PDF site report from diary entries, photos and the issue list. */
class ReportBuilder(private val ctx: Context, private val dao: SiteDao) {
    private val W = 595; private val H = 842; private val M = 40f
    private val doc = PdfDocument()
    private lateinit var page: PdfDocument.Page
    private lateinit var c: Canvas
    private var y = 0f
    private var pageNo = 0
    private lateinit var footer: String

    private val amber = Color.rgb(217, 119, 6)
    private val dark = Color.rgb(31, 41, 55)
    private val grey = Color.rgb(107, 114, 128)
    private fun tp(size: Float, color: Int = dark, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; textSize = size; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun newPage() {
        if (pageNo > 0) { drawFooter(); doc.finishPage(page) }
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        c = page.canvas
        y = M
    }
    private fun drawFooter() {
        val p = tp(8f, grey)
        c.drawText(footer, M, H - 20f, p)
        c.drawText("Page $pageNo", W - M - p.measureText("Page $pageNo"), H - 20f, p)
    }
    private fun ensure(h: Float) { if (y + h > H - 40f) newPage() }

    private fun text(s: String, paint: TextPaint, gap: Float = 4f) {
        if (s.isBlank()) return
        val w = (W - 2 * M).toInt()
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, w).setLineSpacing(2f, 1f).build()
        // Paginate long text line by line.
        var line = 0
        while (line < layout.lineCount) {
            val lh = layout.getLineBottom(line) - layout.getLineTop(line)
            ensure(lh.toFloat())
            val start = layout.getLineStart(line)
            val end = layout.getLineEnd(line)
            c.drawText(s.substring(start, end).trimEnd('\n'), M, y + (layout.getLineBaseline(line) - layout.getLineTop(line)), paint)
            y += lh
            line++
        }
        y += gap
    }
    private fun heading(s: String) {
        ensure(40f)
        y += 8f
        c.drawText(s, M, y + 14f, tp(14f, amber, true))
        y += 20f
        c.drawLine(M, y, W - M, y, Paint().apply { color = amber; strokeWidth = 1f })
        y += 8f
    }

    private fun photoGrid(photos: List<Photo>) {
        val cw = (W - 2 * M - 12f) / 2f
        val ch = cw * 0.75f
        var i = 0
        while (i < photos.size) {
            ensure(ch + 28f)
            for (col in 0..1) {
                val p = photos.getOrNull(i + col) ?: break
                val x = M + col * (cw + 12f)
                val bmp = decode(p.path, cw.toInt() * 3)
                if (bmp != null) {
                    val s = minOf(cw / bmp.width, ch / bmp.height)
                    val dw = bmp.width * s; val dh = bmp.height * s
                    c.drawBitmap(bmp, null, RectF(x, y, x + dw, y + dh), Paint(Paint.FILTER_BITMAP_FLAG))
                    bmp.recycle()
                }
                val cap = buildString {
                    append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(p.takenAt)))
                    if (p.lat != null && p.lng != null) append(String.format(Locale.US, "  %.5f, %.5f", p.lat, p.lng))
                }
                c.drawText(cap, x, y + ch + 11f, tp(7.5f, grey))
                if (p.caption.isNotBlank()) c.drawText(p.caption.take(60), x, y + ch + 21f, tp(8.5f))
            }
            y += ch + 28f
            i += 2
        }
    }

    private fun decode(path: String, maxPx: Int): Bitmap? {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, b)
        if (b.outWidth <= 0) return null
        var s = 1
        while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= maxPx) s *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    suspend fun build(projectId: Long): File {
        val project = dao.project(projectId) ?: error("Project missing")
        val entries = dao.diaryAsc(projectId)
        val issues = dao.issuesAsc(projectId)
        footer = "${project.name} - Site report"
        newPage()

        c.drawRect(0f, 0f, W.toFloat(), 90f, Paint().apply { color = amber })
        c.drawText("SITE REPORT", M, 42f, tp(24f, Color.WHITE, true))
        c.drawText(project.name, M, 68f, tp(14f, Color.WHITE))
        y = 110f
        if (project.location.isNotBlank()) text("Location: ${project.location}", tp(11f))
        if (project.client.isNotBlank()) text("Client: ${project.client}", tp(11f))
        text("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())}", tp(10f, grey))
        val openIssues = issues.count { it.open }
        text("${entries.size} diary entries  |  ${issues.size} issues ($openIssues open)", tp(11f, dark, true), 8f)

        heading("Daily site diary")
        if (entries.isEmpty()) text("No diary entries recorded.", tp(10f, grey))
        for (e in entries) {
            ensure(60f)
            y += 6f
            c.drawText(e.date, M, y + 11f, tp(12f, dark, true))
            val meta = listOfNotNull(e.weather.takeIf { it.isNotBlank() }?.let { "Weather: $it" }, "Manpower: ${e.manpower}").joinToString("   ")
            c.drawText(meta, M + 90f, y + 11f, tp(9.5f, grey))
            y += 18f
            if (e.workDone.isNotBlank()) { text("Work done", tp(9f, grey, true), 1f); text(e.workDone, tp(10.5f)) }
            if (e.notes.isNotBlank()) { text("Notes / delays / instructions", tp(9f, grey, true), 1f); text(e.notes, tp(10.5f)) }
            val ph = dao.photosOnce("entry", e.id)
            if (ph.isNotEmpty()) { y += 2f; photoGrid(ph) }
            y += 4f
        }

        heading("Issues and punch list")
        if (issues.isEmpty()) text("No issues recorded.", tp(10f, grey))
        for (i in issues) {
            ensure(44f)
            val status = if (i.open) "OPEN" else "CLOSED"
            c.drawText("[$status] ${i.priority}", M, y + 11f, tp(9.5f, if (i.open) Color.rgb(185, 28, 28) else Color.rgb(21, 128, 61), true))
            c.drawText(i.title.take(70), M + 110f, y + 11f, tp(11f, dark, true))
            y += 16f
            if (i.location.isNotBlank()) text("Location: ${i.location}", tp(9.5f, grey), 1f)
            if (i.description.isNotBlank()) text(i.description, tp(10f), 2f)
            val ph = dao.photosOnce("issue", i.id)
            if (ph.isNotEmpty()) photoGrid(ph)
            y += 6f
        }

        drawFooter(); doc.finishPage(page)
        val dir = File(ctx.filesDir, "reports").apply { mkdirs() }
        val safe = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val out = File(dir, "${safe}_report_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.pdf")
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }
}
