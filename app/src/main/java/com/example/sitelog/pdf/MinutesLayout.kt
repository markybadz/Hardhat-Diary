package com.example.sitelog.pdf

import com.example.sitelog.data.Meeting
import com.example.sitelog.data.MeetingItem
import com.example.sitelog.data.Minutes

/**
 * Minutes of meeting on US Letter: title block, attendees by company, a ruled table (Item, Particulars, Responsible,
 * Due Date) whose header repeats on every page, adjournment line, sign-offs, and "file name / Page N" footer.
 * All drawing goes through [Surface], so the same layout runs on the phone (PdfDocument) and in the desktop preview test.
 */
class MinutesLayout(private val s: Surface) {
    interface Surface {
        fun newPage()
        fun width(text: String, size: Float, bold: Boolean): Float
        /** [y] is the text baseline. */
        fun text(text: String, x: Float, y: Float, size: Float, bold: Boolean)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float)
        /** Height divided by width, or null if the picture cannot be read. */
        fun aspect(path: String): Float?
        fun image(path: String, x: Float, y: Float, w: Float, h: Float)
    }

    data class Photo(val path: String, val caption: String)

    companion object { const val W = 612f; const val H = 792f }
    private val left = 40f
    private val right = W - 40f
    private val bottom = H - 52f
    private val top = 42f
    private val colItem = left + 30f
    private val colResp = right - 130f
    private val colDue = right - 62f
    private val pad = 4f

    private var y = top
    private var page = 0
    private var tableTop = -1f
    private var fileName = ""

    fun wrap(text: String, size: Float, bold: Boolean, max: Float): List<String> {
        val out = mutableListOf<String>()
        for (para in text.split('\n')) {
            var line = ""
            for (word in para.split(' ').filter { it.isNotEmpty() }) {
                var w = word
                val candidate = if (line.isEmpty()) w else "$line $w"
                if (s.width(candidate, size, bold) <= max) { line = candidate; continue }
                if (line.isNotEmpty()) out += line
                // A single word wider than the column is cut into pieces.
                while (s.width(w, size, bold) > max && w.length > 1) {
                    var n = w.length - 1
                    while (n > 1 && s.width(w.take(n), size, bold) > max) n--
                    out += w.take(n); w = w.drop(n)
                }
                line = w
            }
            out += line
        }
        return out
    }

    private fun centred(text: String, baseline: Float, size: Float, bold: Boolean, x1: Float = left, x2: Float = right) =
        s.text(text, (x1 + x2 - s.width(text, size, bold)) / 2f, baseline, size, bold)

    private fun startPage() {
        s.newPage(); page++; y = top
        s.text(fileName, left, H - 28f, 8f, false)
        val p = "Page $page"
        s.text(p, right - s.width(p, 8f, false), H - 28f, 8f, false)
    }

    private fun tableHeader() {
        tableTop = y
        s.line(left, y, right, y)
        val b = y + 11f
        centred("Item", b, 9f, true, left, colItem); centred("Particulars", b, 9f, true, colItem, colResp)
        centred("Responsible", b, 9f, true, colResp, colDue); centred("Due Date", b, 9f, true, colDue, right)
        y += 15f
        s.line(left, y, right, y)
    }

    private fun closeTable() {
        if (tableTop < 0) return
        for (x in listOf(left, colItem, colResp, colDue, right)) s.line(x, tableTop, x, y)
        s.line(left, y, right, y)
        tableTop = -1f
    }

    /** Makes sure [h] points are free; inside the table this closes it and repeats the header on the next page. */
    private fun need(h: Float) {
        if (y + h <= bottom) return
        val inTable = tableTop >= 0
        closeTable(); startPage()
        if (inTable) tableHeader()
    }

    fun render(m: Meeting, projectName: String, items: List<MeetingItem>, photos: Map<Long, List<Photo>>, fileName: String): Int {
        this.fileName = fileName
        startPage()
        titleBlock(m, projectName)
        attendeeBlock(m)
        table(items, photos)
        closing(m)
        return page
    }

    private fun titleBlock(m: Meeting, projectName: String) {
        if (m.committee.isNotBlank()) wrap(m.committee.uppercase(), 13f, false, right - left).forEach { centred(it, y + 12f, 13f, false); y += 16f }
        val head = listOf(m.title.uppercase(), if (m.number.isBlank()) "" else "NO. ${m.number}").filter { it.isNotBlank() }.joinToString(" ")
        wrap(head, 12f, false, right - left).forEach { centred(it, y + 12f, 12f, false); y += 15f }
        y += 10f
        val labelW = 110f
        val time = listOf(m.startTime, m.endTime).filter { it.isNotBlank() }.joinToString(" to ")
        listOf("Project Name" to projectName, "Subject" to m.subject, "Date" to m.date, "Time" to time, "Venue" to m.venue, "Reference Materials" to m.materials)
            .filter { it.second.isNotBlank() }.forEach { (label, value) ->
                val bold = label == "Project Name"
                val lines = wrap(value, 9f, bold, right - left - labelW)
                need(12f * lines.size)
                s.text(label, left, y + 9f, 9f, false)
                lines.forEach { s.text(it, left + labelW, y + 9f, 9f, bold); y += 12f }
            }
        y += 8f
    }

    private fun attendeeBlock(m: Meeting) {
        val groups = Minutes.attendees(m.attendees)
        if (groups.isEmpty()) return
        val cw = (right - left) / 4f
        for (row in groups.chunked(4)) {
            val cells = row.map { g -> g.names.flatMap { wrap(it, 8.5f, false, cw - 2 * pad) } }
            val heads = row.map { wrap(it.company, 8.5f, false, cw - 2 * pad) }
            val hh = heads.maxOf { it.size } * 11f + 3f
            var from = 0
            val total = cells.maxOf { it.size }
            // A very long list continues on the next page under the same company headings.
            do {
                need(hh + 22f)
                val fit = minOf(total - from, ((bottom - y - hh - 4f) / 11f).toInt())
                val top = y
                s.line(left, y, left + cw * row.size, y)
                heads.forEachIndexed { c, h -> h.forEachIndexed { i, t -> centred(t, y + 9f + i * 11f, 8.5f, false, left + cw * c, left + cw * (c + 1)) } }
                y += hh
                s.line(left, y, left + cw * row.size, y)
                for (i in from until from + fit) {
                    cells.forEachIndexed { c, list -> list.getOrNull(i)?.let { s.text(it, left + cw * c + pad, y + 9f, 8.5f, false) } }
                    y += 11f
                }
                y += 3f
                s.line(left, y, left + cw * row.size, y)
                for (c in 0..row.size) s.line(left + cw * c, top, left + cw * c, y)
                from += fit
            } while (from < total)
        }
        y += 4f
    }

    private fun table(items: List<MeetingItem>, photos: Map<Long, List<Photo>>) {
        need(60f)
        tableHeader()
        val numbers = Minutes.numbers(items)
        val textW = colResp - colItem - 2 * pad
        items.forEachIndexed { n, it ->
            val title = wrap(if (it.sub) "\u25AB ${it.title}" else it.title, if (it.sub) 10f else 9.5f, !it.sub, textW)
            val resp = wrap(it.responsible, 8.5f, false, colDue - colResp - 2 * pad)
            val due = wrap(if (it.done) "Done" else it.dueDate, 8.5f, false, right - colDue - 2 * pad)
            // Keep the heading with at least a few lines below it, and the responsible/due text on the same page.
            need(maxOf(title.size + 2, resp.size, due.size) * 12f + 6f)
            val start = y
            val startedOn = page
            s.text(numbers[n], left + pad, y + 11f, 9.5f, true)
            if (it.responsible.isNotBlank()) resp.forEachIndexed { i, t -> centred(t, start + 11f + i * 11f, 8.5f, false, colResp, colDue) }
            if (it.done || it.dueDate.isNotBlank()) due.forEachIndexed { i, t -> centred(t, start + 11f + i * 11f, 8.5f, false, colDue, right) }
            if (it.title.isNotBlank()) title.forEach { t -> s.text(t, colItem + pad, y + 11f, if (it.sub) 10f else 9.5f, !it.sub); y += 13f }
            if (!it.sub) {
                // A wrapped responsible or due text stays above the rule.
                y = maxOf(y, start + maxOf(resp.size, due.size) * 11f + 2f)
                s.line(left, y + 2f, right, y + 2f)
            }
            y += 4f
            for (raw in it.particulars.lines()) {
                if (raw.isBlank()) { y += 6f; continue }
                val bullet = raw.trimStart().startsWith("- ") || raw.trimStart().startsWith("\u2022")
                val body = if (bullet) raw.trimStart().drop(1).trim() else raw.trim()
                val indent = if (bullet) 10f else 0f
                wrap(body, 9f, false, textW - indent).forEachIndexed { i, t ->
                    need(12f)
                    if (bullet && i == 0) s.text("\u2022", colItem + pad + 2f, y + 9f, 9f, false)
                    s.text(t, colItem + pad + indent, y + 9f, 9f, false)
                    y += 12f
                }
            }
            photoRows(photos[it.id].orEmpty(), textW)
            // A short row must still be tall enough for a wrapped responsible or due text.
            if (page == startedOn) y = maxOf(y, start + maxOf(resp.size, due.size) * 11f + 4f)
            y += 6f
        }
        closeTable()
    }

    /** Two pictures side by side inside the Particulars column. */
    private fun photoRows(list: List<Photo>, textW: Float) {
        val gap = 6f
        val w = (textW - gap) / 2f
        for (pair in list.chunked(2)) {
            val heights = pair.map { p -> s.aspect(p.path)?.let { minOf(w * it, w * 1.1f) } ?: 14f }
            val caps = pair.map { wrap(it.caption, 7.5f, false, w) }
            val h = pair.indices.maxOf { heights[it] + caps[it].filter { c -> c.isNotBlank() }.size * 9f }
            need(h + 6f)
            y += 3f
            pair.forEachIndexed { i, p ->
                val x = colItem + pad + i * (w + gap)
                val a = s.aspect(p.path)
                if (a == null) s.text("(picture missing)", x, y + 10f, 8f, false)
                else {
                    // Fit inside the cell without stretching.
                    val dw = minOf(w, heights[i] / a)
                    s.image(p.path, x + (w - dw) / 2f, y, dw, dw * a)
                }
                caps[i].filter { it.isNotBlank() }.forEachIndexed { n, t -> s.text(t, x, y + heights[i] + 8f + n * 9f, 7.5f, false) }
            }
            y += h + 3f
        }
    }

    private fun closing(m: Meeting) {
        need(40f)
        y += 14f
        val end = if (m.endTime.isBlank()) "." else " at ${m.endTime}."
        s.text("Having no more matters to discuss, the meeting was adjourned$end", left, y + 10f, 10f, false)
        y += 30f
        fun names(t: String) = t.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        fun signatures(labelled: List<Pair<String, String>>) {
            val cw = (right - left) / 3f
            for (row in labelled.chunked(3)) {
                need(56f)
                row.forEachIndexed { c, (label, name) ->
                    val x = left + cw * c
                    if (label.isNotEmpty()) s.text(label, x, y + 10f, 9f, false)
                    s.line(x, y + 40f, x + cw - 20f, y + 40f)
                    s.text(name, x, y + 51f, 9f, false)
                }
                y += 62f
            }
        }
        val prepared = names(m.preparedBy).ifEmpty { listOf("") }
        val reviewed = names(m.reviewedBy).ifEmpty { listOf("") }
        signatures(prepared.mapIndexed { i, n -> (if (i == 0) "Prepared by:" else "") to n } + reviewed.mapIndexed { i, n -> (if (i == 0) "Reviewed by:" else "") to n })
        val approved = names(m.approvedBy)
        need(80f)
        s.text("Minutes Read and Approved by:", left, y + 10f, 9f, false)
        y += 16f
        signatures(approved.ifEmpty { listOf("") }.map { "" to it })
    }
}
