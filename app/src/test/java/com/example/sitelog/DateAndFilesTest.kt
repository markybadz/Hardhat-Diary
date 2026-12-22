package com.example.sitelog

import com.example.sitelog.data.DateUtil
import com.example.sitelog.data.PhotoTools
import com.example.sitelog.pdf.DataExport
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone

class DateAndFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    // 2026-12-21 17:30 UTC is already 2026-12-22 01:30 in Manila (UTC+8) and still 2026-12-21 09:30 in Los Angeles.
    private val instant = 1_797_874_200_000L

    @Test fun sameInstantGivesTheLocalDateOfEachZone() {
        assertEquals("2026-12-21", DateUtil.localDate(instant, "UTC"))
        assertEquals("2026-12-22", DateUtil.localDate(instant, "Asia/Manila"))
        assertEquals("2026-12-21", DateUtil.localDate(instant, "America/Los_Angeles"))
        assertEquals("2026-12-22", DateUtil.localDate(instant, "Pacific/Auckland"))
    }

    @Test fun stampShowsTheOffsetOfTheZoneThePhotoWasTakenIn() {
        assertEquals("2026-12-22 01:30 +08:00", DateUtil.stamp(instant, "Asia/Manila"))
        assertEquals("2026-12-21 09:30 -08:00", DateUtil.stamp(instant, "America/Los_Angeles"))
        assertEquals("2026-12-21 17:30 Z", DateUtil.stamp(instant, "UTC"))
    }

    @Test fun datePickerRoundTripIsTimezoneIndependent() {
        val saved = TimeZone.getDefault()
        try {
            for (id in listOf("Asia/Manila", "UTC", "America/Los_Angeles", "Pacific/Kiritimati")) {
                TimeZone.setDefault(TimeZone.getTimeZone(id))
                val ms = DateUtil.pickerMillis("2026-12-22")!!
                assertEquals(id, "2026-12-22", DateUtil.fromPickerMillis(ms))
            }
        } finally { TimeZone.setDefault(saved) }
        assertNull(DateUtil.pickerMillis("2026-13-45")); assertNull(DateUtil.pickerMillis(""))
    }

    @Test fun localDateUsesThePhonesZoneByDefault() {
        val saved = TimeZone.getDefault()
        try { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Manila")); assertEquals("2026-12-22", DateUtil.localDate(instant)) } finally { TimeZone.setDefault(saved) }
    }

    @Test fun bitmapSampleSizeKeepsLongestSideAtOrAboveTarget() {
        assertEquals(1, PhotoTools.sampleSize(1600, 1200, 2000))
        assertEquals(2, PhotoTools.sampleSize(4000, 3000, 2000))
        assertEquals(4, PhotoTools.sampleSize(8160, 6120, 2000))   // 50 MP phone photo decodes at ~2040 px, not full size
        assertEquals(8, PhotoTools.sampleSize(16000, 12000, 2000))
    }

    @Test fun pruneDeletesOldGeneratedFilesButKeepsRecentBackups() {
        val now = 1_000L * 86_400_000L
        fun f(name: String, ageDays: Int) = tmp.newFile(name).apply { setLastModified(now - ageDays * 86_400_000L) }
        val oldPdf = f("a_full_report.pdf", 5); val newPdf = f("b_full_report.pdf", 1)
        val oldCsv = f("c_data.zip", 10); val backupTenDays = f("P_backup_20260101.zip", 10); val backupForty = f("Q_backup_20260101.zip", 40)
        assertEquals(3, DataExport.pruneOldFiles(tmp.root, 3, now))
        assertFalse(oldPdf.exists()); assertFalse(oldCsv.exists()); assertFalse(backupForty.exists())
        assertTrue(newPdf.exists()); assertTrue(backupTenDays.exists())
    }
}
