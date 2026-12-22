package com.example.sitelog.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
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
    private val db: SiteDb = Room.databaseBuilder(app, SiteDb::class.java, "sitelog.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    val store = SiteStore(db)
    val dao: SiteDao = db.dao()
    /** Serialises editor writes so an older save can never land after a newer one. */
    private val writeLock = kotlinx.coroutines.sync.Mutex()
    private fun deleteFiles(files: List<File>) { files.forEach { it.delete() } }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Housekeeping after crashes or interrupted camera sessions.
            deleteFiles(store.removeOrphanPhotoRows())
            store.removeOrphanPhotoFiles(File(app.filesDir, "photos"))
        }
    }
    val projects = dao.projects()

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

    fun newInspection(projectId: Long, pack: String, onDone: (Long) -> Unit) = viewModelScope.launch { onDone(store.newInspection(projectId, pack, today())) }
    fun saveInspection(i: Inspection) = viewModelScope.launch { writeLock.withLock { dao.update(i) } }
    fun saveItem(i: InspectionItem) = viewModelScope.launch { writeLock.withLock { dao.updateItem(i) } }
    fun deleteInspection(id: Long) = viewModelScope.launch { withContext(Dispatchers.IO) { deleteFiles(store.deleteInspection(id)) } }
    /** Turns a non-compliant checklist item into an issue on the punch list. */
    fun raiseIssue(projectId: Long, item: InspectionItem, pack: String) = viewModelScope.launch {
        dao.insert(Issue(projectId = projectId, title = item.text.take(80), description = item.note.ifBlank { "Raised from $pack inspection" }, priority = "High"))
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

    /** Stamps the captured file, reads GPS, stores a Photo row. */
    fun addPhoto(projectId: Long, ownerType: String, ownerId: Long, file: File) = viewModelScope.launch {
        if (!file.exists() || file.length() == 0L) return@launch
        val now = System.currentTimeMillis()
        val loc = PhotoTools.currentLocation(getApplication())
        withContext(Dispatchers.IO) { PhotoTools.stampInPlace(file, PhotoTools.stampText(now, loc)) }
        dao.insert(Photo(projectId = projectId, ownerType = ownerType, ownerId = ownerId, path = file.path, takenAt = now, lat = loc?.latitude, lng = loc?.longitude))
    }
    fun saveCaption(p: Photo, caption: String) = viewModelScope.launch { dao.update(p.copy(caption = caption)) }
    fun deletePhoto(p: Photo) = viewModelScope.launch {
        withContext(Dispatchers.IO) { File(p.path).delete() }; dao.deletePhoto(p.id)
    }

    /** weekly = only diary entries and photos from the last 7 days; the registers always show current status. */
    fun buildReport(projectId: Long, weekly: Boolean, onDone: (Result<File>) -> Unit) = viewModelScope.launch {
        val r = runCatching { withContext(Dispatchers.IO) { ReportBuilder(getApplication(), dao).build(projectId, weekly) } }
        onDone(r)
    }
}
