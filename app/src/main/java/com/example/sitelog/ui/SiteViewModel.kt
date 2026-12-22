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
import java.text.SimpleDateFormat
import java.util.*

class SiteViewModel(app: Application) : AndroidViewModel(app) {
    val dao: SiteDao = Room.databaseBuilder(app, SiteDb::class.java, "sitelog.db").addMigrations(MIGRATION_1_2).build().dao()
    val projects = dao.projects()

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun addProject(name: String, location: String, client: String, units: String, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(Project(name = name.trim(), location = location.trim(), client = client.trim(), units = units)))
    }
    fun updateProject(p: Project) = viewModelScope.launch { dao.update(p) }
    fun deleteProject(id: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.photosOfProject(id).forEach { File(it.path).delete() } }
        dao.deleteProject(id)
        dao.diaryAsc(id).forEach { dao.deleteEntry(it.id) }
        dao.issuesAsc(id).forEach { dao.deleteIssue(it.id) }
        dao.pmAll(id).forEach { dao.deletePm(it.id) }
        dao.milestonesOnce(id).forEach { dao.deleteMilestone(it.id) }
        dao.inspectionsAsc(id).forEach { dao.deleteItemsOf(it.id); dao.deleteInspection(it.id) }
    }

    fun newPm(projectId: Long, kind: String, onDone: (Long) -> Unit) = viewModelScope.launch {
        val status = PmKinds.statuses(kind).first()
        onDone(dao.insert(PmItem(projectId = projectId, kind = kind, number = dao.nextPmNumber(projectId, kind), status = status)))
    }
    fun savePm(i: PmItem) = viewModelScope.launch { dao.update(i) }
    fun deletePm(id: Long) = viewModelScope.launch { dao.deletePm(id) }

    fun addMilestone(projectId: Long, name: String, date: String) = viewModelScope.launch { dao.insert(Milestone(projectId = projectId, name = name.trim(), plannedDate = date)) }
    fun saveMilestone(m: Milestone) = viewModelScope.launch { dao.update(m) }
    fun deleteMilestone(id: Long) = viewModelScope.launch { dao.deleteMilestone(id) }

    fun newInspection(projectId: Long, pack: String, onDone: (Long) -> Unit) = viewModelScope.launch {
        val id = dao.insert(Inspection(projectId = projectId, pack = pack, date = today()))
        dao.insertItems(Packs.all.getValue(pack).mapIndexed { n, t -> InspectionItem(inspectionId = id, sort = n, text = t) })
        onDone(id)
    }
    fun saveInspection(i: Inspection) = viewModelScope.launch { dao.update(i) }
    fun saveItem(i: InspectionItem) = viewModelScope.launch { dao.updateItem(i) }
    fun deleteInspection(id: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.photosOnce("inspection", id).forEach { File(it.path).delete() } }
        dao.deletePhotosOf("inspection", id); dao.deleteItemsOf(id); dao.deleteInspection(id)
    }
    /** Turns a non-compliant checklist item into an issue on the punch list. */
    fun raiseIssue(projectId: Long, item: InspectionItem, pack: String) = viewModelScope.launch {
        dao.insert(Issue(projectId = projectId, title = item.text.take(80), description = item.note.ifBlank { "Raised from $pack inspection" }, priority = "High"))
    }

    fun exportData(projectId: Long, onDone: (Result<File>) -> Unit) = viewModelScope.launch {
        onDone(runCatching { withContext(Dispatchers.IO) { DataExport.export(getApplication(), dao, projectId) } })
    }

    fun newEntry(projectId: Long, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(DiaryEntry(projectId = projectId, date = today())))
    }
    fun daysAgo(n: Int): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - n * 86_400_000L))
    fun saveEntry(e: DiaryEntry) = viewModelScope.launch { dao.update(e) }
    fun deleteEntry(id: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.photosOnce("entry", id).forEach { File(it.path).delete() } }
        dao.deletePhotosOf("entry", id); dao.deleteEntry(id)
    }

    fun newIssue(projectId: Long, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(Issue(projectId = projectId, title = "")))
    }
    fun saveIssue(i: Issue) = viewModelScope.launch { dao.update(i) }
    fun deleteIssue(id: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.photosOnce("issue", id).forEach { File(it.path).delete() } }
        dao.deletePhotosOf("issue", id); dao.deleteIssue(id)
    }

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
