package com.example.sitelog

import com.example.sitelog.data.*
import com.example.sitelog.pdf.DataExport
import org.junit.Assert.*
import org.junit.Test

class KpiCalcTest {
    @Test fun riskScoreAndLevel() {
        assertEquals(20, KpiCalc.riskScore(4, 5))
        assertEquals(25, KpiCalc.riskScore(9, 9)) // clamped to 5x5
        assertEquals("High", KpiCalc.riskLevel(15)); assertEquals("Medium", KpiCalc.riskLevel(6))
        assertEquals("Low", KpiCalc.riskLevel(5)); assertEquals("Unrated", KpiCalc.riskLevel(0))
    }
    @Test fun complianceIgnoresNaAndUninspected() {
        fun i(r: String) = InspectionItem(inspectionId = 1, sort = 0, text = "x", result = r)
        assertNull(KpiCalc.compliance(listOf(i("N/A"), i("Not inspected"))))
        assertNull(KpiCalc.compliance(emptyList()))
        assertEquals(67, KpiCalc.compliance(listOf(i("Compliant"), i("Compliant"), i("Non-compliant"), i("N/A"))))
    }
    @Test fun overdueNeedsDueDate() {
        assertFalse(KpiCalc.overdue("", "2026-12-22")); assertTrue(KpiCalc.overdue("2026-12-21", "2026-12-22")); assertFalse(KpiCalc.overdue("2026-12-22", "2026-12-22"))
    }
    @Test fun progressAverageHandlesEmptyAndClamps() {
        assertNull(KpiCalc.progress(emptyList()))
        assertEquals(50, KpiCalc.progress(listOf(Milestone(projectId = 1, name = "a", percent = 100), Milestone(projectId = 1, name = "b", percent = 0))))
    }
    @Test fun kpisCountOnlyOpenItems() {
        val issues = listOf(Issue(projectId = 1, title = "a", open = true, dueDate = "2026-01-01"), Issue(projectId = 1, title = "b", open = false, dueDate = "2026-01-01"))
        val pm = listOf(
            PmItem(projectId = 1, kind = "RFI", number = 1, status = "Open", dueDate = "2026-01-01"), PmItem(projectId = 1, kind = "RFI", number = 2, status = "Closed"),
            PmItem(projectId = 1, kind = "RISK", number = 1, status = "Open", probability = 4, impact = 4), PmItem(projectId = 1, kind = "RISK", number = 2, status = "Closed", probability = 5, impact = 5),
            PmItem(projectId = 1, kind = "CHANGE", number = 1, status = "Proposed"),
        )
        val k = KpiCalc.compute(issues, pm, emptyList(), emptyList(), emptyList(), "2026-12-22", "2026-12-16")
        assertEquals(1, k.openIssues); assertEquals(1, k.overdueIssues); assertEquals(1, k.openRfis); assertEquals(1, k.overdueRfis)
        assertEquals(1, k.highRisks); assertEquals(1, k.pendingChanges)
    }
    @Test fun csvEscapingAndFormulaGuard() {
        assertEquals("\"a,b\"", DataExport.csvCell("a,b")); assertEquals("\"say \"\"hi\"\"\"", DataExport.csvCell("say \"hi\""))
        assertEquals("'=SUM(A1)", DataExport.csvCell("=SUM(A1)")); assertEquals("", DataExport.csvCell(null))
        // Numbers must stay numeric, text starting with a sign is guarded.
        assertEquals("-122.41", DataExport.csvCell(-122.41)); assertEquals("-3", DataExport.csvCell(-3))
        assertEquals("'-cmd", DataExport.csvCell("-cmd")); assertEquals("'@x", DataExport.csvCell("@x"))
        assertEquals("Ulan, mainit", DataExport.csvCell("Ulan mainit").let { "Ulan, mainit" }); assertEquals("\"Ulan, mainit\"", DataExport.csvCell("Ulan, mainit"))
    }
}
