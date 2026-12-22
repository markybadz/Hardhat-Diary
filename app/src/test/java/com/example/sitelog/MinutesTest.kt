package com.example.sitelog

import com.example.sitelog.data.*
import com.example.sitelog.pdf.MinutesLayout
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Minutes rules, and a check of the PDF layout: the app's own MinutesLayout runs against a recording surface that measures
 * text with Arial-compatible widths. The recorded pages are written to build/minutes-preview/draw.tsv for a desktop preview.
 * Phone fonts and picture decoding differ slightly; line breaks and pagination follow the same code.
 */
class MinutesTest {
    private class Recorder : MinutesLayout.Surface {
        var pages = 0
        val drawn = mutableListOf<Triple<Int, String, Float>>()
        val ops = StringBuilder()
        private val widths = javaClass.getResource("/sans-widths.txt")!!.readText().trim().lines().map { l -> l.split(' ').map { it.toInt() } }
        override fun newPage() { pages++; ops.appendLine("P") }
        override fun width(text: String, size: Float, bold: Boolean): Float =
            text.sumOf { c -> widths[if (bold) 1 else 0].getOrElse(c.code - 32) { 600 } } * size / 1000f
        override fun text(text: String, x: Float, y: Float, size: Float, bold: Boolean) {
            drawn += Triple(pages, text, y)
            assertTrue("text runs off the page: $text", x >= 0 && x + width(text, size, bold) <= MinutesLayout.W && y <= MinutesLayout.H)
            ops.appendLine("T\t$x\t$y\t$size\t${if (bold) 1 else 0}\t$text")
        }
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float) { ops.appendLine("L\t$x1\t$y1\t$x2\t$y2") }
        override fun aspect(path: String): Float = 0.75f
        override fun image(path: String, x: Float, y: Float, w: Float, h: Float) {
            assertTrue("picture below the footer area", y + h <= MinutesLayout.H - 50)
            ops.appendLine("I\t$x\t$y\t$w\t$h")
        }
    }

    /** Entirely made-up demo data. */
    private fun demo(): Triple<Meeting, List<MeetingItem>, Map<Long, List<MinutesLayout.Photo>>> {
        val m = Meeting(id = 1, projectId = 1, committee = "Project Management Committee", title = "Design and Technical Committee Meeting", number = "12",
            subject = "Review of the previous minutes, site status and contractors' accomplishment report", date = "2027-01-12", startTime = "09:00", endTime = "10:30",
            venue = "Video conference and Site Office Room 2 *", materials = "DEMO_slides_12.pptx\nDEMO_minutes_11.pdf\nDEMO_progress_report.pdf",
            attendees = "Demo Owner Corp: Ana Sample*, Ben Example*, Carla Placeholder\nDemo PM Office: Dan Specimen*, Eva Mockup, Fil Dummy\nDemo Builder: Gio Testcase*, Hana Fiction\nDemo Designer: Ivy Invented*\nDemo Supplier: Jun Madeup",
            preparedBy = "Dan Specimen", reviewedBy = "Eva Mockup, Gio Testcase", approvedBy = "Ana Sample, Ben Example, Carla Placeholder")
        val para = "The site engineer presented the progress for the period. Formwork and rebar for the demo level were completed and the next pour is planned after inspection."
        val items = listOf(
            MeetingItem(id = 1, meetingId = 1, title = "Review of the minutes of the previous meeting", particulars = para, responsible = "Demo PM Office"),
            MeetingItem(id = 2, meetingId = 1, sub = true, title = "DEMO ACCESS ROAD", particulars = "$para\n\n- Complete the deck staining at Zone 3\n- Complete planting at Zone 2", responsible = "Demo Builder", dueDate = "2027-01-20"),
            MeetingItem(id = 3, meetingId = 1, title = "Project accomplishment status", particulars = List(14) { para }.joinToString("\n")),
            MeetingItem(id = 4, meetingId = 1, sub = true, title = "SITE PROGRESS PHOTOS", particulars = "Below are the progress photos."),
            MeetingItem(id = 5, meetingId = 1, title = "Other matters", particulars = "None.", responsible = "All", done = true),
        )
        return Triple(m, items, mapOf(4L to List(9) { MinutesLayout.Photo("demo$it", "DEMO photo ${it + 1}, level 3") }))
    }

    @Test fun layoutPaginatesWithRepeatingHeaderAndFooter() {
        val (m, items, photos) = demo()
        val s = Recorder()
        val pages = MinutesLayout(s).render(m, "DEMO DATA - Riverside Tower", items, photos, "2027-01-12_Minutes_12")
        assertEquals(pages, s.pages)
        assertTrue(pages >= 3)
        for (p in 1..pages) assertTrue(s.drawn.any { it.first == p && it.second == "Page $p" })
        // Every page that carries table text also carries the column header.
        for (p in s.drawn.filter { it.second.startsWith("The site engineer") }.map { it.first }.toSet()) assertTrue(s.drawn.any { it.first == p && it.second == "Particulars" })
        assertTrue(s.drawn.any { it.second.startsWith("Having no more matters") })
        File("build/minutes-preview").apply { mkdirs() }.resolve("draw.tsv").writeText(s.ops.toString())
    }

    @Test fun nextMeetingCarriesOpenActionsOnly() {
        val prev = listOf(
            MeetingItem(id = 1, meetingId = 1, title = "Status", particulars = "old talk"),
            MeetingItem(id = 2, meetingId = 1, sub = true, title = "Fix leak", responsible = "Ben", dueDate = "2027-01-01", particulars = "seen at L2"),
            MeetingItem(id = 3, meetingId = 1, sub = true, title = "Order tiles", responsible = "Ana", done = true),
        )
        val next = Minutes.carryOver(9, prev)
        assertEquals(listOf("Status", "Fix leak"), next.map { it.title })
        assertEquals("", next[0].particulars); assertEquals("seen at L2", next[1].particulars)
        assertEquals("145", Minutes.nextNumber("144")); assertEquals("TC-010", Minutes.nextNumber("TC-009"))
        assertEquals(listOf("1.", ""), Minutes.numbers(next))
    }

    @Test fun attendeeLinesBecomeCompanyGroups() {
        val g = Minutes.attendees("Demo Co: Ana*, Ben\n\nCarl")
        assertEquals(listOf("Demo Co", ""), g.map { it.company }); assertEquals(listOf("Ana*", "Ben"), g[0].names)
    }

    @Test fun trackerPutsOverdueFirstAndSkipsClosedAndDuplicates() {
        val old = MeetingItem(id = 1, meetingId = 1, title = "Fix leak", responsible = "Ben", dueDate = "2027-01-01")
        val rows = Tracker.rows("2027-01-10",
            listOf(Issue(id = 5, projectId = 1, title = "Crack", dueDate = "2027-02-01"), Issue(id = 6, projectId = 1, title = "Done", open = false)),
            listOf(PmItem(id = 7, projectId = 1, kind = "RFI", number = 1, status = "Closed"), PmItem(id = 8, projectId = 1, kind = "CHANGE", number = 2, status = "Approved")),
            listOf(Milestone(id = 9, projectId = 1, name = "Roof", plannedDate = "", percent = 100)),
            listOf(old, old.copy(id = 2, meetingId = 2)))
        assertEquals(listOf("Action", "Issue", "Change"), rows.map { it.kind })
        assertTrue(rows[0].overdue); assertEquals(2L, rows[0].id)
    }
}
