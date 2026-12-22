package com.example.sitelog

import com.example.sitelog.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ToolsTest {
    @Test fun raciStarterExampleHasExactlyOneAccountablePerRow() {
        val rows = Raci.starterRows.mapIndexed { i, (a, c) -> RaciRow(id = i + 1L, projectId = 1, activity = a, cells = c) }
        assertEquals(emptyList<String>(), Raci.problems(Raci.starterRoles, rows))
    }

    @Test fun raciFlagsMissingOrDoubleAccountable() {
        val rows = listOf(RaciRow(projectId = 1, activity = "Pour", cells = "A,A"), RaciRow(projectId = 1, activity = "Cure", cells = "R,"))
        assertTrue(Raci.problems(listOf("X", "Y"), rows).size >= 2)
    }

    @Test fun raciCellsCycleAndRolesAreCleaned() {
        assertEquals("R", Raci.next("")); assertEquals("", Raci.next("I"))
        assertEquals(listOf("Owner", "Foreman"), Raci.roles(Raci.rolesCsv(listOf(" Owner ", "", "Foreman"))))
        assertEquals(listOf("R", "", ""), Raci.cells("R", 3))
    }

    @Test fun whysAndFishboneRoundTrip() {
        assertEquals("", RootCause.encodeWhys(listOf("", " ")))
        assertEquals(listOf("a, b", "c \"d\"", "", "", ""), RootCause.decodeWhys(RootCause.encodeWhys(listOf("a, b", "c \"d\""))))
        val m = mapOf("People" to RootCause.causesFromText("new crew\n\n no briefing "))
        assertEquals(listOf("new crew", "no briefing"), RootCause.decodeFishbone(RootCause.encodeFishbone(m))["People"])
        assertEquals("", RootCause.encodeFishbone(emptyMap()))
        assertEquals(List(5) { "" }, RootCause.decodeWhys("not json"))
    }

    @Test fun importedPhotoNeverClaimsADateItDoesNotHave() {
        val t = PhotoStamp.imported(0L, null, null, false, "Asia/Manila")
        assertTrue(t.contains("date not recorded")); assertFalse(t.contains("1970"))
        val typed = PhotoStamp.parseTypedDate("2026-12-10", "Asia/Manila")
        assertTrue(PhotoStamp.imported(typed, null, null, true, "Asia/Manila").contains("date entered by hand: 2026-12-10"))
        assertEquals(0L, PhotoStamp.parseExifDate("0000:00:00 00:00:00", "Asia/Manila"))
        assertEquals(0L, PhotoStamp.parseExifDate(null, "Asia/Manila"))
        assertTrue(PhotoStamp.imported(PhotoStamp.parseExifDate("2026:12:10 23:30:00", "Asia/Manila"), 14.5, 121.0, false, "Asia/Manila").contains("taken 2026-12-10 23:30"))
    }

    @Test fun backupCountsStillMatchOldBackupsWithoutRaci() {
        assertFalse(BackupFormat.counts(JSONObject()).containsKey("raci"))
        assertEquals(1, BackupFormat.counts(JSONObject().put("raci", JSONArray().put(JSONObject())))["raci"])
    }
}
