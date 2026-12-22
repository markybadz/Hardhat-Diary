package com.example.sitelog.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.sitelog.data.*
import com.example.sitelog.pdf.ReportBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class SiteViewModel(app: Application) : AndroidViewModel(app) {
    val dao: SiteDao = Room.databaseBuilder(app, SiteDb::class.java, "sitelog.db").build().dao()
    val projects = dao.projects()

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun addProject(name: String, location: String, client: String, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(Project(name = name.trim(), location = location.trim(), client = client.trim())))
    }
    fun deleteProject(id: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.photosOfProject(id).forEach { File(it.path).delete() } }
        dao.deleteProject(id)
        dao.diaryAsc(id).forEach { dao.deleteEntry(it.id) }
        dao.issuesAsc(id).forEach { dao.deleteIssue(it.id) }
    }

    fun newEntry(projectId: Long, onDone: (Long) -> Unit) = viewModelScope.launch {
        onDone(dao.insert(DiaryEntry(projectId = projectId, date = today())))
    }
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

    fun buildReport(projectId: Long, onDone: (Result<File>) -> Unit) = viewModelScope.launch {
        val r = runCatching { withContext(Dispatchers.IO) { ReportBuilder(getApplication(), dao).build(projectId) } }
        onDone(r)
    }
}
