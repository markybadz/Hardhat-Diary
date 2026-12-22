package com.example.sitelog.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.withTransaction
import com.example.sitelog.data.*
import com.example.sitelog.pdf.ReportBuilder
import com.example.sitelog.pdf.DataExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.*

class SiteViewModel(app: Application) : AndroidViewModel(app) {
    private val db: SiteDb = Room.databaseBuilder(app, SiteDb::class.java, "sitelog.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
    val store = SiteStore(db)
    val dao: SiteDao = db.dao()
    /** Serialises editor writes so an older save can never land after a newer one. */
    private val writeLock = kotlinx.coroutines.sync.Mutex()
    private fun deleteFiles(files: List<File>) { files.forEach { it.delete() } }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Housekeeping after crashes or interrupted camera sessions.
            deleteFiles(store.removeOrphanPhotoRows())
            store.removeAllOrphanFiles(app.filesDir)
        }
    }
    val projects = dao.projects()

    data class SpeechJob(val id: Long, val label: String)
    /** One transcription (or model download) at a time; it keeps running if the user changes screens. */
    var speechJob by mutableStateOf<SpeechJob?>(null)
        private set
    var speechMessage by mutableStateOf<String?>(null)
        private set

    fun addRecording(projectId: Long, title: String, file: File) = viewModelScope.launch {
        dao.insert(Recording(projectId = projectId, title = title, path = file.path, durationMs = Wav.durationMs(file)))
    }
    fun saveTranscript(id: Long, text: String) = viewModelScope.launch { writeLock.withLock { dao.setTranscript(id, text) } }
    fun deleteRecording(id: Long) = viewModelScope.launch {
        val r = dao.recording(id) ?: return@launch
        dao.deleteRecording(id); File(r.path).delete()
    }
    fun transcribe(id: Long, language: String) {
        if (speechJob != null) return
        speechJob = SpeechJob(id, "Starting..."); speechMessage = null
        viewModelScope.launch {
            try {
                val r = dao.recording(id) ?: return@launch
                val app = getApplication<Application>()
                val text = withContext(Dispatchers.Default) {
                    if (!Speech.ready(app)) withContext(Dispatchers.IO) { Speech.install(app) { p -> speechJob = SpeechJob(id, "Downloading the transcriber: ${(p * 100).toInt()}%") } }
                    speechJob = SpeechJob(id, "Transcribing...")
                    Speech.transcribe(app, File(r.path), language) { p -> speechJob = SpeechJob(id, "Transcribing: ${(p * 100).toInt()}%") }
                }
                if (text.isBlank()) speechMessage = "No speech was recognised in that recording." else writeLock.withLock { dao.setTranscript(id, text) }
            } catch (e: java.io.IOException) {
                speechMessage = "Could not get the transcriber: ${e.message ?: "check your connection"}. Nothing was changed."
            } catch (e: Exception) {
                speechMessage = "Transcription failed: ${e.message}. The recording is kept."
            } finally { speechJob = null }
        }
    }

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun addProject(name: String, location: String, client: String, units: String, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(Project(name = name.trim(), location = location.trim(), client = client.trim(), units = units)))
    }
    fun updateProject(p: Project) = viewModelScope.launch { dao.update(p) }
    fun deleteProject(id: Long) = viewModelScope.launch { withContext(Dispatchers.IO) { deleteFiles(store.deleteProject(id)) } }

    fun newPm(projectId: Long, kind: String, onDone: (Long) -> Unit) = viewModelScope.launch { onDone(store.newPm(projectId, kind)) }
    fun savePm(i: PmItem) = viewModelScope.launch { writeLock.withLock { dao.update(i) } }
    fun deletePm(id: Long) = viewModelScope.launch { dao.deletePm(id) }

    fun addMilestone(projectId: Long, name: String, date: String) = viewModelScope.launch { dao.insert(Milestone(projectId = projectId, name = name.trim(), plannedDate = date)) }
    fun saveMilestone(m: Milestone) = viewModelScope.launch { dao.update(m) }
    fun deleteMilestone(id: Long) = viewModelScope.launch { dao.deleteMilestone(id) }

    fun setRaciRoles(p: Project, roles: List<String>) = viewModelScope.launch {
        // Keep each row's letters under the same role name when columns are renamed, added or removed.
        val old = Raci.roles(p.raciRoles)
        db.withTransaction {
            dao.raciOnce(p.id).forEach { r ->
                val cells = Raci.cells(r.cells, old.size)
                dao.update(r.copy(cells = Raci.encode(roles.mapIndexed { i, name -> cells.getOrNull(old.indexOf(name)) ?: (if (old.size == roles.size) cells[i] else "") })))
            }
            dao.project(p.id)?.let { dao.update(it.copy(raciRoles = Raci.rolesCsv(roles))) }
        }
    }
    fun addRaci(projectId: Long, activity: String) = viewModelScope.launch {
        dao.insert(RaciRow(projectId = projectId, activity = activity.trim(), sort = (dao.raciOnce(projectId).maxOfOrNull { it.sort } ?: -1) + 1))
    }
    fun saveRaci(r: RaciRow) = viewModelScope.launch { writeLock.withLock { dao.update(r) } }
    fun deleteRaci(id: Long) = viewModelScope.launch { dao.deleteRaci(id) }
    fun loadRaciExample(projectId: Long) = viewModelScope.launch {
        db.withTransaction {
            val p = dao.project(projectId) ?: return@withTransaction
            if (dao.raciOnce(projectId).isNotEmpty()) return@withTransaction
            dao.update(p.copy(raciRoles = Raci.rolesCsv(Raci.starterRoles)))
            Raci.starterRows.forEachIndexed { i, (a, c) -> dao.insert(RaciRow(projectId = projectId, activity = a, cells = c, sort = i)) }
        }
    }

    fun newMeeting(projectId: Long, onDone: (Long) -> Unit) = viewModelScope.launch { onDone(store.newMeeting(projectId, today())) }
    fun saveMeeting(m: Meeting) = viewModelScope.launch { writeLock.withLock { dao.update(m) } }
    fun deleteMeeting(id: Long) = viewModelScope.launch { withContext(Dispatchers.IO) { deleteFiles(store.deleteMeeting(id)) } }
    fun addMeetingItem(meetingId: Long, sub: Boolean, onDone: (Long) -> Unit) = viewModelScope.launch {
        val sort = (dao.meetingItemsOnce(meetingId).maxOfOrNull { it.sort } ?: -1) + 1
        onDone(dao.insert(MeetingItem(meetingId = meetingId, sort = sort, sub = sub)))
    }
    fun saveMeetingItem(i: MeetingItem) = viewModelScope.launch { writeLock.withLock { dao.meetingItem(i.id)?.let { dao.update(i.copy(sort = it.sort)) } } }
    fun moveMeetingItem(meetingId: Long, id: Long, by: Int) = viewModelScope.launch {
        db.withTransaction {
            val list = dao.meetingItemsOnce(meetingId).toMutableList()
            val from = list.indexOfFirst { it.id == id }
            val to = from + by
            if (from < 0 || to !in list.indices) return@withTransaction
            list.add(to, list.removeAt(from))
            list.forEachIndexed { n, i -> if (i.sort != n) dao.update(i.copy(sort = n)) }
        }
    }
    fun deleteMeetingItem(id: Long) = viewModelScope.launch { withContext(Dispatchers.IO) { deleteFiles(store.deleteMeetingItem(id)) } }
    fun buildMinutes(meetingId: Long, onDone: (Result<File>) -> Unit) = viewModelScope.launch {
        onDone(runCatching { withContext(Dispatchers.IO) { com.example.sitelog.pdf.MinutesPdf.build(getApplication(), dao, meetingId) } })
    }

    fun newInspection(projectId: Long, pack: String, onDone: (Long) -> Unit) = viewModelScope.launch { onDone(store.newInspection(projectId, pack, today())) }
    fun saveInspection(i: Inspection) = viewModelScope.launch { writeLock.withLock { dao.update(i) } }
    fun saveItem(i: InspectionItem) = viewModelScope.launch { writeLock.withLock { dao.updateItem(i) } }
    fun deleteInspection(id: Long) = viewModelScope.launch { withContext(Dispatchers.IO) { deleteFiles(store.deleteInspection(id)) } }
    /** Turns a non-compliant checklist item into an issue on the punch list. */
    fun raiseIssue(projectId: Long, item: InspectionItem, pack: String) = viewModelScope.launch {
        val title = item.text.take(80)
        // Tapping twice, or raising the same failed item again, must not create duplicates.
        if (dao.openIssueCount(projectId, title) == 0) dao.insert(Issue(projectId = projectId, title = title, description = item.note.ifBlank { "Raised from $pack inspection" }, priority = "High"))
    }

    fun appVersion(): String = getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0).versionName ?: ""

    /** Builds a restorable backup ZIP and, if [dest] is given, copies it to that user-chosen location. */
    fun createBackup(projectId: Long, dest: android.net.Uri?, onDone: (Result<File>) -> Unit) = viewModelScope.launch {
        onDone(runCatching {
            withContext(Dispatchers.IO) {
                val f = DataExport.backup(getApplication(), dao, projectId, appVersion())
                if (dest != null) getApplication<Application>().contentResolver.openOutputStream(dest)?.use { o -> f.inputStream().use { it.copyTo(o) } } ?: error("Could not write to the chosen location")
                f
            }
        })
    }

    /** Validates a backup file without changing any data. */
    fun inspectBackup(uri: android.net.Uri, onDone: (Result<Pair<File, BackupFormat.Validated>>) -> Unit) = viewModelScope.launch {
        onDone(runCatching { withContext(Dispatchers.IO) { Backup.inspect(getApplication(), uri) } })
    }

    fun restoreBackup(zip: File, v: BackupFormat.Validated, onDone: (Result<Long>) -> Unit) = viewModelScope.launch {
        onDone(runCatching { withContext(Dispatchers.IO) { try { Backup.restore(getApplication(), store, zip, v) } finally { zip.delete() } } })
    }

    data class StorageInfo(val photos: Long, val originals: Long, val reports: Long, val duplicatePhotos: Int)

    fun storageInfo(projectId: Long, onDone: (StorageInfo) -> Unit) = viewModelScope.launch {
        val app = getApplication<Application>()
        val info = withContext(Dispatchers.IO) {
            fun size(d: String) = File(app.filesDir, d).walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val hashes = dao.hashesOf(projectId)
            StorageInfo(size("photos"), size("photos_orig"), size("reports"), hashes.size - hashes.toSet().size)
        }
        onDone(info)
    }
    fun retentionDays(): Int = DataExport.retentionDays(getApplication())
    fun setRetentionDays(d: Int) = DataExport.setRetentionDays(getApplication(), d)
    /** Deletes generated PDFs/CSV exports (not backups, photos or the database). */
    fun clearGeneratedReports(onDone: (Int) -> Unit) = viewModelScope.launch {
        onDone(withContext(Dispatchers.IO) { File(getApplication<Application>().filesDir, "reports").listFiles()?.filter { it.isFile && !it.name.contains("_backup_") }?.count { it.delete() } ?: 0 })
    }

    fun exportData(projectId: Long, onDone: (Result<File>) -> Unit) = viewModelScope.launch {
        onDone(runCatching { withContext(Dispatchers.IO) { DataExport.export(getApplication(), dao, projectId) } })
    }

    fun newEntry(projectId: Long, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(DiaryEntry(projectId = projectId, date = today())))
    }
    fun daysAgo(n: Int): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - n * 86_400_000L))
    fun saveEntry(e: DiaryEntry) = viewModelScope.launch { writeLock.withLock { dao.update(e) } }
    fun deleteEntry(id: Long) = viewModelScope.launch { withContext(Dispatchers.IO) { deleteFiles(store.deleteEntry(id)) } }

    fun newIssue(projectId: Long, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(Issue(projectId = projectId, title = "")))
    }
    fun saveIssue(i: Issue) = viewModelScope.launch { writeLock.withLock { dao.update(i) } }
    fun deleteIssue(id: Long) = viewModelScope.launch { withContext(Dispatchers.IO) { deleteFiles(store.deleteIssue(id)) } }

    /**
     * [original] is the untouched camera file. We record time, zone, GPS (+accuracy), SHA-256 of the original, then
     * make the stamped 2000 px copy used by reports. If stamping fails the original is kept and used as-is.
     */
    fun addPhoto(projectId: Long, ownerType: String, ownerId: Long, original: File) = viewModelScope.launch {
        if (!original.exists() || original.length() == 0L) { original.delete(); return@launch }
        val now = System.currentTimeMillis()
        val tz = PhotoTools.currentTzId()
        val loc = PhotoTools.currentLocation(getApplication())
        val row = withContext(Dispatchers.IO) {
            PhotoTools.writeGpsExif(original, loc, now)
            val hash = BackupFormat.sha256(original)
            val stamped = PhotoTools.stampedFileFor(getApplication(), original)
            val ok = runCatching { PhotoTools.createStamped(original, stamped, PhotoTools.stampText(now, tz, loc)) }.isSuccess
            if (!ok) stamped.delete()
            Photo(projectId = projectId, ownerType = ownerType, ownerId = ownerId, path = if (ok) stamped.path else original.path, takenAt = now,
                lat = loc?.latitude, lng = loc?.longitude, tzId = tz, accuracyM = loc?.takeIf { it.hasAccuracy() }?.accuracy?.toDouble(), sha256 = hash, origPath = original.path)
        }
        dao.insert(row)
    }
    /** Imports pictures chosen in the system photo picker. [onDone] gets the number that could not be read. */
    fun importPhotos(projectId: Long, ownerType: String, ownerId: Long, uris: List<android.net.Uri>, onDone: (Int) -> Unit) = viewModelScope.launch {
        var failed = 0
        for (uri in uris) {
            val row = withContext(Dispatchers.IO) { PhotoTools.importGallery(getApplication(), uri, projectId, ownerType, ownerId) }
            if (row == null) failed++ else dao.insert(row)
        }
        onDone(failed)
    }
    fun savePhotoDetails(p: Photo, caption: String, typedDate: String) = viewModelScope.launch {
        val captioned = p.copy(caption = caption)
        dao.update(if (typedDate.isBlank()) captioned else withContext(Dispatchers.IO) { PhotoTools.setTypedDate(captioned, typedDate) })
    }
    fun deletePhoto(p: Photo) = viewModelScope.launch {
        withContext(Dispatchers.IO) { deleteFiles(p.files()) }; dao.deletePhoto(p.id)
    }

    /** weekly = only diary entries and photos from the last 7 days; the registers always show current status. */
    fun buildReport(projectId: Long, weekly: Boolean, onDone: (Result<File>) -> Unit) = viewModelScope.launch {
        val r = runCatching { withContext(Dispatchers.IO) { ReportBuilder(getApplication(), dao).build(projectId, weekly) } }
        onDone(r)
    }
}
