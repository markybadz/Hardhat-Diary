package com.example.sitelog

import com.example.sitelog.data.BackupException
import com.example.sitelog.data.BackupFormat
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class BackupFormatTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun data(photoFile: String = "a.jpg") = JSONObject()
        .put("project", JSONObject().put("name", "Tower A").put("units", "Metric"))
        .put("diary", JSONArray().put(JSONObject().put("id", 1).put("date", "2026-12-22")))
        .put("issues", JSONArray()).put("pm", JSONArray()).put("milestones", JSONArray()).put("inspections", JSONArray())
        .put("photos", JSONArray().put(JSONObject().put("ownerType", "entry").put("ownerId", 1).put("file", photoFile).put("lat", -33.86).put("lng", 151.2)))

    private fun makeBackup(d: JSONObject = data(), photoBytes: ByteArray = "JPEGDATA".toByteArray(), schema: Int = 3): File {
        val photo = tmp.newFile("a.jpg").apply { writeBytes(photoBytes) }
        val out = tmp.newFile("b${System.nanoTime()}.zip")
        out.outputStream().use { BackupFormat.write(it, d, listOf(photo), "0.4", schema) }
        return out
    }

    /** Rewrites a zip with a modification: [edit] gets name+bytes and returns new bytes, or null to drop the entry. */
    private fun tamper(src: File, extra: Map<String, ByteArray> = emptyMap(), edit: (String, ByteArray) -> ByteArray?): File {
        val out = tmp.newFile("t${System.nanoTime()}.zip")
        ZipFile(src).use { z -> ZipOutputStream(out.outputStream()).use { o ->
            z.entries().asSequence().forEach { e ->
                val b = edit(e.name, z.getInputStream(e).readBytes()) ?: return@forEach
                o.putNextEntry(ZipEntry(e.name)); o.write(b); o.closeEntry()
            }
            extra.forEach { (n, b) -> o.putNextEntry(ZipEntry(n)); o.write(b); o.closeEntry() }
        } }
        return out
    }

    private fun assertRejected(file: File, contains: String, supported: Int = 3) {
        try { BackupFormat.validate(file, supported); fail("expected rejection containing '$contains'") }
        catch (e: BackupException) { assertTrue("message was: ${e.message}", e.message!!.contains(contains, ignoreCase = true)) }
    }

    @Test fun validBackupPassesAndKeepsNegativeCoordinates() {
        val v = BackupFormat.validate(makeBackup(), 3)
        assertEquals("Tower A", v.manifest.projectName)
        assertEquals(1, v.manifest.counts["photos"]); assertEquals(1, v.manifest.counts["diary"])
        assertEquals(-33.86, v.data.getJSONArray("photos").getJSONObject(0).getDouble("lat"), 0.0)
        assertEquals(2, v.manifest.files.size) // data.json + one photo
    }

    @Test fun modifiedPhotoIsDetectedByChecksum() = assertRejected(tamper(makeBackup()) { n, b -> if (n.startsWith("photos/")) "JPEGDATX".toByteArray() else b }, "checksum")
    @Test fun modifiedDataIsDetected() = assertRejected(tamper(makeBackup()) { n, b -> if (n == "data.json") b.copyOf(b.size - 1) + " ".toByteArray() else b }, "")
    @Test fun missingPhotoMeansIncompleteBackup() = assertRejected(tamper(makeBackup()) { n, b -> if (n.startsWith("photos/")) null else b }, "missing")
    @Test fun missingManifestIsRejected() = assertRejected(tamper(makeBackup()) { n, b -> if (n == "manifest.json") null else b }, "manifest.json is missing")
    @Test fun extraUnlistedFileIsRejected() = assertRejected(tamper(makeBackup(), mapOf("photos/evil.jpg" to "x".toByteArray())) { _, b -> b }, "not in the manifest")
    @Test fun garbageIsNotAZip() = assertRejected(tmp.newFile("junk.zip").apply { writeText("hello") }, "not a valid zip")
    @Test fun truncatedZipIsRejected() { val f = makeBackup(); val t = tmp.newFile("cut.zip"); t.writeBytes(f.readBytes().copyOf(f.length().toInt() / 2)); assertRejected(t, "") }
    @Test fun wrongFormatIsRejected() = assertRejected(tamper(makeBackup()) { n, b -> if (n == "manifest.json") String(b).replace("hardhat-diary-backup", "other").toByteArray() else b }, "not a Hardhat Diary backup")
    @Test fun backupFromNewerAppIsRejected() = assertRejected(makeBackup(schema = 9), "newer app version")
    @Test fun pathTraversalIsRejected() {
        val bad = tamper(makeBackup()) { n, b -> if (n == "manifest.json") String(b).replace("photos/a.jpg", "photos/../../x.jpg").toByteArray() else b }
        assertRejected(bad, "unsafe")
    }
    @Test fun photoRecordPointingAtMissingFileIsRejected() = assertRejected(makeBackup(d = data(photoFile = "nope.jpg")), "missing file")
    @Test fun recordCountMismatchIsRejected() = assertRejected(tamper(makeBackup()) { n, b -> if (n == "manifest.json") String(b).replace("\"diary\": 1", "\"diary\": 5").toByteArray() else b }, "")

    @Test fun sha256KnownVector() = assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", BackupFormat.sha256("abc".toByteArray()))
}
