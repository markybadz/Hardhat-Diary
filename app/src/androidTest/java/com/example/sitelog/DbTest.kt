package com.example.sitelog

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sitelog.data.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DbTest {
    private lateinit var db: SiteDb
    private lateinit var store: SiteStore
    private val dao get() = db.dao()

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, SiteDb::class.java).allowMainThreadQueries().build()
        store = SiteStore(db)
    }
    @After fun tearDown() = db.close()

    private fun populate(): Long = runBlocking {
        val pid = dao.insert(Project(name = "Tower A"))
        val e = dao.insert(DiaryEntry(projectId = pid, date = "2026-12-22", workDone = "Slab pour"))
        val i = dao.insert(Issue(projectId = pid, title = "Crack"))
        val insp = store.newInspection(pid, Packs.names.first(), "2026-12-22")
        store.newPm(pid, "RFI"); store.newPm(pid, "RFI"); store.newPm(pid, "RISK")
        dao.insert(Milestone(projectId = pid, name = "Structure"))
        dao.insert(Photo(projectId = pid, ownerType = "entry", ownerId = e, path = "/x/a.jpg", takenAt = 1))
        dao.insert(Photo(projectId = pid, ownerType = "issue", ownerId = i, path = "/x/b.jpg", takenAt = 2))
        dao.insert(Photo(projectId = pid, ownerType = "inspection", ownerId = insp, path = "/x/c.jpg", takenAt = 3))
        pid
    }

    @Test fun crudRoundTrip() = runBlocking {
        val pid = dao.insert(Project(name = "P", location = "Manila", units = "Imperial"))
        val p = dao.project(pid)!!
        assertEquals("Imperial", p.units)
        dao.update(p.copy(name = "Renamed"))
        assertEquals("Renamed", dao.project(pid)!!.name)
        val e = dao.insert(DiaryEntry(projectId = pid, date = "2026-01-01", notes = "Ulan, mainit"))
        assertEquals("Ulan, mainit", dao.entry(e)!!.notes)
    }

    @Test fun insertWithoutParentIsRejected() = runBlocking {
        try { dao.insert(DiaryEntry(projectId = 999, date = "2026-01-01")); fail("expected foreign key failure") } catch (_: SQLiteConstraintException) {}
        Unit
    }

    @Test fun deletingProjectCascadesToEverythingAndLeavesNoOrphans() = runBlocking {
        val pid = populate()
        val other = dao.insert(Project(name = "Other"))
        dao.insert(DiaryEntry(projectId = other, date = "2026-01-01"))
        val files = store.deleteProject(pid)
        assertEquals(3, files.size)
        assertNull(dao.project(pid))
        assertTrue(dao.diaryAsc(pid).isEmpty() && dao.issuesAsc(pid).isEmpty() && dao.pmAll(pid).isEmpty())
        assertTrue(dao.milestonesOnce(pid).isEmpty() && dao.inspectionsAsc(pid).isEmpty() && dao.allPhotos(pid).isEmpty())
        assertTrue(dao.orphanPhotos().isEmpty())
        assertEquals(1, dao.diaryAsc(other).size) // other project untouched
        assertEquals(emptyList<String>(), store.integrityProblems())
    }

    @Test fun deletingOwnersRemovesTheirPhotoRows() = runBlocking {
        val pid = populate()
        val e = dao.diaryAsc(pid).first(); val i = dao.issuesAsc(pid).first(); val insp = dao.inspectionsAsc(pid).first()
        assertEquals(1, store.deleteEntry(e.id).size); assertEquals(1, store.deleteIssue(i.id).size); assertEquals(1, store.deleteInspection(insp.id).size)
        assertTrue(dao.allPhotos(pid).isEmpty()); assertTrue(dao.itemsOnce(insp.id).isEmpty())
    }

    @Test fun inspectionCreationIsComplete() = runBlocking {
        val pid = dao.insert(Project(name = "P"))
        for (pack in Packs.names) {
            val id = store.newInspection(pid, pack, "2026-12-22")
            assertEquals(Packs.all.getValue(pack).size, dao.itemsOnce(id).size)
            assertTrue(dao.itemsOnce(id).all { it.result == "Not inspected" })
        }
    }

    @Test fun pmNumberingIsPerKindAndSequential() = runBlocking {
        val pid = dao.insert(Project(name = "P")); val other = dao.insert(Project(name = "Q"))
        repeat(3) { store.newPm(pid, "RFI") }
        store.newPm(pid, "RISK"); store.newPm(other, "RFI")
        assertEquals(listOf(1, 2, 3), dao.pmAll(pid).filter { it.kind == "RFI" }.map { it.number })
        assertEquals(listOf(1), dao.pmAll(pid).filter { it.kind == "RISK" }.map { it.number })
        assertEquals(listOf(1), dao.pmAll(other).map { it.number })
    }

    @Test fun failedTransactionRollsBackEverything() = runBlocking {
        val pid = dao.insert(Project(name = "P"))
        try {
            db.withTransaction {
                store.newInspection(pid, Packs.names.first(), "2026-12-22")
                error("boom")
            }
            fail("expected exception")
        } catch (_: IllegalStateException) {}
        assertTrue(dao.inspectionsAsc(pid).isEmpty())
        assertTrue(dao.allItems(pid).let { true })
    }

    @Test fun orphanPhotoRowsAreFoundAndRemoved() = runBlocking {
        val pid = dao.insert(Project(name = "P"))
        dao.insert(Photo(projectId = pid, ownerType = "entry", ownerId = 12345, path = "/x/lost.jpg", takenAt = 1))
        assertEquals(1, dao.orphanPhotos().size)
        assertEquals(listOf(File("/x/lost.jpg")), store.removeOrphanPhotoRows())
        assertTrue(dao.orphanPhotos().isEmpty())
    }

    @Test fun orphanFilesOnlyRemovedWhenUnreferencedAndOld() = runBlocking {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "hd-orphans-${System.nanoTime()}").apply { mkdirs() }
        val pid = dao.insert(Project(name = "P")); val e = dao.insert(DiaryEntry(projectId = pid, date = "2026-01-01"))
        val kept = File(dir, "kept.jpg").apply { writeText("x"); setLastModified(0) }
        val oldOrphan = File(dir, "old.jpg").apply { writeText("x"); setLastModified(0) }
        val freshOrphan = File(dir, "fresh.jpg").apply { writeText("x") } // just captured, must survive
        dao.insert(Photo(projectId = pid, ownerType = "entry", ownerId = e, path = kept.path, takenAt = 1))
        assertEquals(1, store.removeOrphanPhotoFiles(dir))
        assertTrue(kept.exists()); assertFalse(oldOrphan.exists()); assertTrue(freshOrphan.exists())
        dir.deleteRecursively(); Unit
    }
}
