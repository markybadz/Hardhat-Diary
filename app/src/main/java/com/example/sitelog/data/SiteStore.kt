package com.example.sitelog.data

import androidx.room.withTransaction
import java.io.File

/** Multi-table operations that must be all-or-nothing. Each runs in one Room transaction. */
class SiteStore(val db: SiteDb) {
    val dao = db.dao()

    /** Deletes a project; foreign-key cascades remove every child row. Returns photo files to delete afterwards. */
    suspend fun deleteProject(id: Long): List<File> = db.withTransaction {
        val files = dao.photoPathsOf(id).map { File(it) } + dao.recordingsOnce(id).map { File(it.path) }
        dao.deleteProject(id)
        files
    }

    suspend fun deleteEntry(id: Long): List<File> = db.withTransaction {
        val files = dao.photosOnce("entry", id).flatMap { it.files() }
        dao.deletePhotosOf("entry", id); dao.deleteEntry(id); files
    }

    suspend fun deleteIssue(id: Long): List<File> = db.withTransaction {
        val files = dao.photosOnce("issue", id).flatMap { it.files() }
        dao.deletePhotosOf("issue", id); dao.deleteIssue(id); files
    }

    suspend fun deleteInspection(id: Long): List<File> = db.withTransaction {
        val files = dao.photosOnce("inspection", id).flatMap { it.files() }
        dao.deletePhotosOf("inspection", id); dao.deleteInspection(id) // items cascade
        files
    }

    suspend fun deleteMeetingItem(id: Long): List<File> = db.withTransaction {
        val files = dao.photosOnce("mom", id).flatMap { it.files() }
        dao.deletePhotosOf("mom", id); dao.deleteMeetingItem(id); files
    }

    suspend fun deleteMeeting(id: Long): List<File> = db.withTransaction {
        val files = dao.meetingItemsOnce(id).flatMap { deleteMeetingItem(it.id) }
        dao.deleteMeeting(id); files
    }

    /**
     * A new set of minutes. If the project already has one, its committee, venue, attendees and unfinished action items are
     * carried over and the meeting number goes up by one; otherwise a standard construction agenda is filled in.
     */
    suspend fun newMeeting(projectId: Long, date: String): Long = db.withTransaction {
        val last = dao.meetingsOnce(projectId).lastOrNull()
        val id = dao.insert(Minutes.next(projectId, date, last))
        val items = if (last == null) Minutes.agenda(id) else Minutes.carryOver(id, dao.meetingItemsOnce(last.id))
        items.forEach { dao.insert(it) }
        id
    }

    suspend fun newInspection(projectId: Long, pack: String, date: String): Long = db.withTransaction {
        val id = dao.insert(Inspection(projectId = projectId, pack = pack, date = date))
        dao.insertItems(Packs.all.getValue(pack).mapIndexed { n, t -> InspectionItem(inspectionId = id, sort = n, text = t) })
        id
    }

    /** Number = highest existing number for this project and kind + 1, read and inserted in one transaction. */
    suspend fun newPm(projectId: Long, kind: String): Long = db.withTransaction {
        dao.insert(PmItem(projectId = projectId, kind = kind, number = dao.nextPmNumber(projectId, kind), status = PmKinds.statuses(kind).first()))
    }

    /** Removes photo rows whose owner no longer exists. Returns their files. */
    suspend fun removeOrphanPhotoRows(): List<File> = db.withTransaction {
        val orphans = dao.orphanPhotos()
        orphans.forEach { dao.deletePhoto(it.id) }
        orphans.flatMap { it.files() }
    }

    /**
     * Deletes image files in [photoDir] that no row references, if older than [minAgeMs]
     * (so a photo that was just captured and is still being stamped is never touched).
     */
    suspend fun removeOrphanPhotoFiles(photoDir: File, minAgeMs: Long = 24 * 3600_000L, now: Long = System.currentTimeMillis()): Int {
        val referenced = (dao.allPhotoPaths() + dao.allRecordingPaths()).map { File(it).absolutePath }.toSet()
        var n = 0
        photoDir.listFiles()?.forEach { f ->
            if (f.isFile && f.absolutePath !in referenced && now - f.lastModified() > minAgeMs && f.delete()) n++
        }
        return n
    }

    /** Removes unreferenced old files from both photo folders (stamped copies and originals). */
    suspend fun removeAllOrphanFiles(filesDir: File): Int = removeOrphanPhotoFiles(File(filesDir, "photos")) + removeOrphanPhotoFiles(File(filesDir, "photos_orig")) + removeOrphanPhotoFiles(File(filesDir, "audio"))

    /** Referential check used by tests and the diagnostics screen: returns human-readable problems, empty if consistent. */
    fun integrityProblems(): List<String> {
        val out = mutableListOf<String>()
        db.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use { c -> while (c.moveToNext()) out += "Foreign key violation in ${c.getString(0)} row ${c.getLong(1)}" }
        db.openHelper.readableDatabase.query("PRAGMA integrity_check").use { c -> if (c.moveToFirst() && c.getString(0) != "ok") out += "SQLite integrity_check: ${c.getString(0)}" }
        return out
    }
}

/** Every file that belongs to this photo: the stamped copy and, if kept, the camera original. */
fun Photo.files(): List<File> = listOfNotNull(File(path), origPath.takeIf { it.isNotBlank() }?.let { File(it) }).distinct()
