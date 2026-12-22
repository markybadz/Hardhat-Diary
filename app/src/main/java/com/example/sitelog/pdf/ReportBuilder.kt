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
    // A4 for metric projects, US Letter for imperial. 40pt margins keep everything inside the printable area of office printers.
    private var W = 595; private var H = 842; private val M = 40f
    private val doc = PdfDocument()
    private lateinit var page: PdfDocument.Page
    private lateinit var c: Canvas
    private var y = 0f
    private var pageNo = 0
    private lateinit var footer: String

    private val amber = Color.rgb(217, 119, 6)
    private val dark = Color.rgb(31, 41, 55)
    private val grey = Color.rgb(75, 85, 99) // dark enough to stay readable on a grayscale laser print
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
        c.drawText(footer, M, H - 28f, p)
        c.drawText("Page $pageNo", W - M - p.measureText("Page $pageNo"), H - 28f, p)
    }
    private fun ensure(h: Float) { if (y + h > H - 48f) newPage() }

    /** Height [text] will take, so a block can be kept together on one page. */
    private fun measure(s: String, paint: TextPaint, gap: Float = 4f): Float {
        if (s.isBlank()) return 0f
        val w = (W - 2 * M).toInt()
        return StaticLayout.Builder.obtain(s, 0, s.length, paint, w).setLineSpacing(2f, 1f).build().height + gap
    }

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
    private fun tile(x: Float, w: Float, value: String, label: String, warn: Boolean = false) {
        // Outlined, not filled: saves ink and prints cleanly in black and white.
        val bg = Paint().apply { color = if (warn) Color.rgb(185, 28, 28) else Color.rgb(120, 113, 108); style = Paint.Style.STROKE; strokeWidth = if (warn) 1.5f else 0.8f }
        c.drawRoundRect(RectF(x, y, x + w, y + 46f), 6f, 6f, bg)
        c.drawText(value, x + 8f, y + 24f, tp(18f, if (warn) Color.rgb(185, 28, 28) else dark, true))
        c.drawText(label, x + 8f, y + 38f, tp(8f, grey))
    }
    private fun bar(label: String, pct: Int, sub: String) {
        ensure(24f)
        c.drawText(label.take(48), M, y + 10f, tp(10f))
        c.drawText("$pct%  $sub", W - M - 150f, y + 10f, tp(9f, grey))
        val w = W - 2 * M
        c.drawRoundRect(RectF(M, y + 14f, M + w, y + 20f), 3f, 3f, Paint().apply { color = Color.rgb(229, 231, 235) })
        c.drawRoundRect(RectF(M, y + 14f, M + w * pct.coerceIn(0, 100) / 100f, y + 20f), 3f, 3f, Paint().apply { color = amber })
        y += 28f
    }
    /** One table row; every cell wraps to as many lines as it needs (up to 4) and the row grows to fit. */
    private fun row(cols: List<Pair<String, Float>>, paint: TextPaint) {
        val layouts = cols.map { (t, w) ->
            val txt = t.ifBlank { "-" }
            StaticLayout.Builder.obtain(txt, 0, txt.length, paint, (w - 6f).toInt().coerceAtLeast(10)).setMaxLines(4).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        }
        val h = layouts.maxOf { it.height }.toFloat() + 4f
        ensure(h)
        var x = M
        layouts.forEachIndexed { i, l -> c.save(); c.translate(x, y); l.draw(c); c.restore(); x += cols[i].second }
        y += h
    }
    private fun heading(s: String) {
        ensure(40f)
        y += 8f
        c.drawText(s, M, y + 14f, tp(14f, amber, true))
        y += 20f
        c.drawLine(M, y, W - M, y, Paint().apply { color = amber; strokeWidth = 1f })
        y += 8f
    }

    /** Pixel width photos are drawn at. Android's PdfDocument stores bitmaps uncompressed-ish, so big reports use smaller images. */
    private var photoPx = 520

    private fun photoGrid(photos: List<Photo>) {
        val cw = (W - 2 * M - 12f) / 2f
        val ch = cw * 0.75f
        var i = 0
        while (i < photos.size) {
            ensure(ch + 28f)
            for (col in 0..1) {
                val p = photos.getOrNull(i + col) ?: break
                val x = M + col * (cw + 12f)
                val bmp = decode(p.path, photoPx)
                if (bmp != null) {
                    val s = minOf(cw / bmp.width, ch / bmp.height)
                    val dw = bmp.width * s; val dh = bmp.height * s
                    c.drawBitmap(bmp, null, RectF(x, y, x + dw, y + dh), Paint(Paint.FILTER_BITMAP_FLAG))
                    bmp.recycle()
                }
                val cap = buildString {
                    append(DateUtil.stamp(p.takenAt, p.tzId))
                    if (p.lat != null && p.lng != null) append(String.format(Locale.US, "  %.5f, %.5f", p.lat, p.lng))
                    if (p.accuracyM != null) append(String.format(Locale.US, " +/-%.0fm", p.accuracyM))
                }
                c.drawText(cap, x, y + ch + 11f, tp(7f, grey))
                val sub = listOfNotNull(p.sha256.takeIf { it.isNotBlank() }?.let { "SHA-256 ${it.take(12)}" }, p.caption.takeIf { it.isNotBlank() }?.take(50)).joinToString("  ")
                if (sub.isNotBlank()) c.drawText(sub, x, y + ch + 21f, tp(7.5f, dark))
            }
            y += ch + 28f
            i += 2
        }
    }

    /** Decodes at reduced size, then scales to exactly [maxPx] wide so the PDF never embeds more pixels than it shows. */
    private fun decode(path: String, maxPx: Int): Bitmap? {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, b)
        if (b.outWidth <= 0) return null
        var s = 1
        while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= maxPx) s *= 2
        val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        val side = maxOf(raw.width, raw.height)
        if (side <= maxPx) return raw
        val k = maxPx.toFloat() / side
        val scaled = Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    suspend fun build(projectId: Long, weekly: Boolean = false): File =
        try { buildInternal(projectId, weekly) } finally { runCatching { doc.close() } } // always release the PDF, even on failure

    private suspend fun buildInternal(projectId: Long, weekly: Boolean): File {
        val project = dao.project(projectId) ?: error("Project missing")
        if (project.units == "Imperial") { W = 612; H = 792 }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = fmt.format(Date())
        val weekAgo = fmt.format(Date(System.currentTimeMillis() - 6 * 86_400_000L))
        val allEntries = dao.diaryAsc(projectId)
        val entries = if (weekly) allEntries.filter { it.date in weekAgo..today } else allEntries
        val issues = dao.issuesAsc(projectId)
        val pm = dao.pmAll(projectId)
        val milestones = dao.milestonesOnce(projectId)
        val inspections = dao.inspectionsAsc(projectId).filter { !weekly || it.date in weekAgo..today }
        val inspItems = inspections.associateWith { dao.itemsOnce(it.id) }
        val photoCount = dao.allPhotos(projectId).size
        photoPx = if (photoCount > 150) 300 else if (photoCount > 60) 380 else 520
        val kpi = KpiCalc.compute(issues, pm, milestones, dao.allItemsOnce(projectId), allEntries, today, weekAgo)
        footer = "${project.name} - ${if (weekly) "Weekly" else "Full"} site report"
        newPage()

        // White title block with a rule, no full-bleed colour (printers cannot print to the paper edge).
        c.drawText(if (weekly) "WEEKLY SITE REPORT" else "SITE REPORT", M, M + 22f, tp(24f, dark, true))
        c.drawText(project.name, M, M + 44f, tp(14f, amber, true))
        c.drawText(if (weekly) "$weekAgo to $today" else "Up to $today", M, M + 60f, tp(9.5f, grey))
        c.drawLine(M, M + 68f, W - M, M + 68f, Paint().apply { color = amber; strokeWidth = 2.5f })
        y = M + 84f
        listOfNotNull(project.location.takeIf { it.isNotBlank() }?.let { "Location: $it" }, project.client.takeIf { it.isNotBlank() }?.let { "Client: $it" }, "Units: ${project.units}")
            .forEach { text(it, tp(10.5f), 1f) }
        y += 8f

        val tw = (W - 2 * M - 3 * 8f) / 4f
        fun tiles(vararg t: Triple<String, String, Boolean>) { t.forEachIndexed { n, (v, l, w) -> tile(M + n * (tw + 8f), tw, v, l, w) }; y += 54f }
        tiles(Triple("${kpi.openIssues}", "Open issues", false), Triple("${kpi.overdueIssues}", "Overdue issues", kpi.overdueIssues > 0),
            Triple("${kpi.openRfis}", "Open RFIs", false), Triple("${kpi.overdueRfis}", "Overdue RFIs", kpi.overdueRfis > 0))
        tiles(Triple("${kpi.highRisks}", "High risks", kpi.highRisks > 0), Triple("${kpi.pendingChanges}", "Changes pending", false),
            Triple(kpi.progressPercent?.let { "$it%" } ?: "-", "Avg milestone progress", false), Triple(kpi.inspectionCompliance?.let { "$it%" } ?: "-", "Inspection compliance", false))

        if (milestones.isNotEmpty()) { heading("Progress"); milestones.forEach { bar(it.name, it.percent, if (it.plannedDate.isBlank()) "" else "due ${it.plannedDate}") } }

        // Block height of one entry (text plus its first row of photos), so it stays on one page.
        fun reserve(e: DiaryEntry, hasPhotos: Boolean): Float {
            val body = 6f + 18f + listOf("Work done" to e.workDone, "Equipment on site" to e.equipment, "Notes / delays / instructions" to e.notes)
                .filter { it.second.isNotBlank() }.sumOf { (measure(it.first, tp(9f, grey, true), 1f) + measure(it.second, tp(10.5f))).toDouble() }.toFloat()
            // Capped at one page so a very long entry still flows normally.
            return minOf(body + if (hasPhotos) ((W - 2 * M - 12f) / 2f) * 0.75f + 28f else 0f, H - 2 * 48f)
        }
        // Keep the section heading with its first entry.
        entries.firstOrNull()?.let { ensure(40f + reserve(it, dao.photosOnce("entry", it.id).isNotEmpty())) }
        heading(if (weekly) "Site diary (last 7 days)" else "Daily site diary")
        if (entries.isEmpty()) text("No diary entries in this period.", tp(10f, grey))
        for (e in entries) {
            val entryPhotos = dao.photosOnce("entry", e.id)
            ensure(reserve(e, entryPhotos.isNotEmpty()))
            y += 6f
            c.drawText(e.date, M, y + 11f, tp(12f, dark, true))
            val meta = listOfNotNull(e.weather.takeIf { it.isNotBlank() }?.let { "Weather: $it" }, "Workers: ${e.manpower}").joinToString("   ")
            c.drawText(meta, M + 90f, y + 11f, tp(9.5f, grey))
            y += 18f
            if (e.workDone.isNotBlank()) { text("Work done", tp(9f, grey, true), 1f); text(e.workDone, tp(10.5f)) }
            if (e.equipment.isNotBlank()) { text("Equipment on site", tp(9f, grey, true), 1f); text(e.equipment, tp(10.5f)) }
            if (e.notes.isNotBlank()) { text("Notes / delays / instructions", tp(9f, grey, true), 1f); text(e.notes, tp(10.5f)) }
            if (entryPhotos.isNotEmpty()) { y += 2f; photoGrid(entryPhotos) }
            y += 4f
        }

        if (inspections.isNotEmpty()) {
            heading("Inspections")
            for ((i, items) in inspItems) {
                ensure(40f)
                val comp = KpiCalc.compliance(items)
                c.drawText("${i.date}  ${i.pack}", M, y + 11f, tp(11f, dark, true))
                c.drawText("Inspector: ${i.inspector.ifBlank { "-" }}   Compliance: ${comp?.let { "$it%" } ?: "n/a"}", M + 280f, y + 11f, tp(9f, grey))
                y += 17f
                items.filter { it.result == "Non-compliant" }.forEach { text("Non-compliant: ${it.text}" + if (it.note.isNotBlank()) " (${it.note})" else "", tp(9.5f, Color.rgb(185, 28, 28)), 1f) }
                if (i.notes.isNotBlank()) text(i.notes, tp(9.5f), 1f)
                val ph = dao.photosOnce("inspection", i.id)
                if (ph.isNotEmpty()) photoGrid(ph)
                y += 4f
            }
        }

        heading("Issues and punch list")
        if (issues.isEmpty()) text("No issues recorded.", tp(10f, grey))
        for (i in issues) {
            ensure(44f)
            val late = i.open && KpiCalc.overdue(i.dueDate, today)
            val status = if (i.open) (if (late) "OVERDUE" else "OPEN") else "CLOSED"
            c.drawText("[$status] ${i.priority}", M, y + 11f, tp(9.5f, if (i.open) Color.rgb(185, 28, 28) else Color.rgb(21, 128, 61), true))
            c.drawText(i.title.take(70), M + 110f, y + 11f, tp(11f, dark, true))
            y += 16f
            val meta = listOfNotNull(i.location.takeIf { it.isNotBlank() }?.let { "Location: $it" }, i.responsible.takeIf { it.isNotBlank() }?.let { "Responsible: $it" }, i.dueDate.takeIf { it.isNotBlank() }?.let { "Due: $it" })
            if (meta.isNotEmpty()) text(meta.joinToString("   "), tp(9.5f, grey), 1f)
            if (i.description.isNotBlank()) text(i.description, tp(10f), 2f)
            val ph = dao.photosOnce("issue", i.id)
            if (ph.isNotEmpty()) photoGrid(ph)
            y += 6f
        }

        for (kind in listOf("RFI", "RISK", "CHANGE")) {
            val list = pm.filter { it.kind == kind }
            if (list.isEmpty()) continue
            heading(PmKinds.titles.getValue(kind))
            val hp = tp(8.5f, grey, true)
            if (kind == "RISK") row(listOf("Ref" to 50f, "Title" to 200f, "Score" to 60f, "Status" to 70f, "Owner" to 135f), hp)
            else row(listOf("Ref" to 55f, "Title" to 225f, "Status" to 75f, "Due" to 70f, "Owner" to 90f), hp)
            for (p in list) {
                val tpn = tp(9f)
                if (kind == "RISK") {
                    val sc = KpiCalc.riskScore(p.probability, p.impact)
                    row(listOf(PmKinds.ref(kind, p.number) to 50f, p.title to 200f, "$sc ${KpiCalc.riskLevel(sc)}" to 60f, p.status to 70f, p.owner to 135f), tpn)
                } else {
                    row(listOf(PmKinds.ref(kind, p.number) to 55f, p.title to 225f, p.status to 75f, p.dueDate to 70f, p.owner to 90f), tpn)
                }
                if (p.response.isNotBlank()) text((if (kind == "RISK") "Mitigation: " else if (kind == "RFI") "Response: " else "Decision: ") + p.response, tp(8.5f, grey), 1f)
                if (kind == "CHANGE" && (p.timeDays != 0 || p.costNote.isNotBlank())) text("Impact: ${p.timeDays} days, ${p.costNote.ifBlank { "cost not stated" }}", tp(8.5f, grey), 1f)
            }
        }

        ensure(100f)
        y += 12f
        text("Photo time stamps, GPS positions and SHA-256 values are recorded for reference. They do not by themselves prove when or where a photo was taken, and are not tamper-proof.", tp(8f, grey), 4f)
        y += 12f
        val line = Paint().apply { color = grey; strokeWidth = 0.7f }
        c.drawLine(M, y + 24f, M + 200f, y + 24f, line); c.drawLine(W - M - 200f, y + 24f, W - M, y + 24f, line)
        c.drawText("Prepared by", M, y + 36f, tp(8.5f, grey)); c.drawText("Reviewed by", W - M - 200f, y + 36f, tp(8.5f, grey))

        drawFooter(); doc.finishPage(page)
        val dir = File(ctx.filesDir, "reports").apply { mkdirs() }
        val safe = project.name.replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
        DataExport.pruneOldFiles(dir, DataExport.retentionDays(ctx))
        val out = File(dir, "${safe}_${if (weekly) "weekly" else "full"}_report_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.pdf")
        try { out.outputStream().use { doc.writeTo(it) } } catch (t: Throwable) { out.delete(); throw t }
        return out
    }
}
