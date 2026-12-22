package com.example.sitelog

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sitelog.data.*
import com.example.sitelog.pdf.DataExport
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Needs a device or emulator: ./gradlew connectedDebugAndroidTest */
@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    private lateinit var ctx: Context
    private lateinit var db: SiteDb
    private lateinit var store: SiteStore

    @Before fun setUp() {
        ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, SiteDb::class.java).build(); store = SiteStore(db)
    }
    @After fun tearDown() = db.close()

    private suspend fun seed(): Long {
        val dao = db.dao()
        val pid = dao.insert(Project(name = "Torre ng Maynila", location = "Manila", units = "Imperial"))
        val e = dao.insert(DiaryEntry(projectId = pid, date = "2026-12-22", workDone = "Ibinuhos ang slab"))
        val insp = store.newInspection(pid, Packs.names.first(), "2026-12-22")
        store.newPm(pid, "RFI")
        val f = File(ctx.filesDir, "photos").apply { mkdirs() }.let { File(it, "seed_${System.nanoTime()}.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) } }
        dao.insert(Photo(projectId = pid, ownerType = "entry", ownerId = e, path = f.path, takenAt = 5, lat = -12.5, lng = 121.0))
        dao.insert(Photo(projectId = pid, ownerType = "inspection", ownerId = insp, path = f.path, takenAt = 6))
        dao.insert(Issue(projectId = pid, title = "Honeycomb", whys = "[\"poor vibration\"]", rootCause = "No checklist", correctiveAction = "Add one", fishbone = "{\"People\":[\"new crew\"]}"))
        dao.update(dao.project(pid)!!.copy(raciRoles = "Owner,Foreman"))
        dao.insert(RaciRow(projectId = pid, activity = "Pour", cells = "A,R"))
        val meet = store.newMeeting(pid, "2026-12-22")
        dao.insert(Photo(projectId = pid, ownerType = "mom", ownerId = dao.meetingItemsOnce(meet).first().id, path = f.path, takenAt = 7))
        val wav = File(ctx.filesDir, "audio").apply { mkdirs() }.let { File(it, "seed_${System.nanoTime()}.wav").apply { writeBytes(byteArrayOf(9, 8, 7)) } }
        dao.insert(Recording(projectId = pid, title = "Toolbox talk", path = wav.path, durationMs = 1200, transcript = "Magsuot ng helmet"))
        return pid
    }

    @Test fun roundTripRestoresIntoANewProjectWithPhotosLinked() = runBlocking {
        val pid = seed()
        val zip = DataExport.backup(ctx, db.dao(), pid, "test")
        val v = BackupFormat.validate(zip, Backup.DB_SCHEMA)
        val newId = Backup.restore(ctx, store, zip, v)
        assertNotEquals(pid, newId)
        val dao = db.dao()
        assertEquals("Torre ng Maynila (restored)", dao.project(newId)!!.name)
        assertEquals("Ibinuhos ang slab", dao.diaryAsc(newId).single().workDone)
        val photos = dao.allPhotos(newId)
        assertEquals(3, photos.size)
        assertEquals(8, dao.meetingItemsOnce(dao.meetingsOnce(newId).single().id).size)
        assertTrue(photos.all { File(it.path).exists() })
        assertEquals(-12.5, photos.first { it.ownerType == "entry" }.lat!!, 0.0)
        assertEquals("No checklist", dao.issuesAsc(newId).single().rootCause)
        assertEquals("Owner,Foreman", dao.project(newId)!!.raciRoles)
        assertEquals("A,R", dao.raciOnce(newId).single().cells)
        val rec = dao.recordingsOnce(newId).single()
        assertEquals("Magsuot ng helmet", rec.transcript)
        assertArrayEquals(byteArrayOf(9, 8, 7), File(rec.path).readBytes())
        assertEquals(emptyList<String>(), store.integrityProblems())
    }

    @Test fun corruptBackupNeverTouchesExistingData() = runBlocking {
        val pid = seed()
        val zip = DataExport.backup(ctx, db.dao(), pid, "test")
        val bytes = zip.readBytes(); bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte()
        val bad = File(ctx.cacheDir, "bad.zip").apply { writeBytes(bytes) }
        try { BackupFormat.validate(bad, Backup.DB_SCHEMA); fail("expected rejection") } catch (_: BackupException) {}
        assertEquals(1, db.dao().diaryAsc(pid).size)
        assertEquals(1, store.dao.projectsOnce().size)
    }
}
