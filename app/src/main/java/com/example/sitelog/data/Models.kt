package com.example.sitelog.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class Project(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String = "",
    val client: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "diary", indices = [Index("projectId")])
data class DiaryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val date: String, // yyyy-MM-dd
    val weather: String = "",
    val manpower: Int = 0,
    val workDone: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "issues", indices = [Index("projectId")])
data class Issue(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val title: String,
    val description: String = "",
    val location: String = "",
    val priority: String = "Medium", // Low / Medium / High
    val open: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

/** ownerType is "entry" or "issue". */
@Entity(tableName = "photos", indices = [Index("projectId"), Index("ownerType", "ownerId")])
data class Photo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val ownerType: String,
    val ownerId: Long,
    val path: String,
    val caption: String = "",
    val takenAt: Long,
    val lat: Double? = null,
    val lng: Double? = null,
)

@Dao
interface SiteDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC") fun projects(): Flow<List<Project>>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun project(id: Long): Project?
    @Insert suspend fun insert(p: Project): Long
    @Update suspend fun update(p: Project)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun deleteProject(id: Long)

    @Query("SELECT * FROM diary WHERE projectId = :pid ORDER BY date DESC, id DESC") fun diary(pid: Long): Flow<List<DiaryEntry>>
    @Query("SELECT * FROM diary WHERE projectId = :pid ORDER BY date ASC, id ASC") suspend fun diaryAsc(pid: Long): List<DiaryEntry>
    @Query("SELECT * FROM diary WHERE id = :id") suspend fun entry(id: Long): DiaryEntry?
    @Insert suspend fun insert(e: DiaryEntry): Long
    @Update suspend fun update(e: DiaryEntry)
    @Query("DELETE FROM diary WHERE id = :id") suspend fun deleteEntry(id: Long)

    @Query("SELECT * FROM issues WHERE projectId = :pid ORDER BY open DESC, createdAt DESC") fun issues(pid: Long): Flow<List<Issue>>
    @Query("SELECT * FROM issues WHERE projectId = :pid ORDER BY createdAt ASC") suspend fun issuesAsc(pid: Long): List<Issue>
    @Query("SELECT * FROM issues WHERE id = :id") suspend fun issue(id: Long): Issue?
    @Insert suspend fun insert(i: Issue): Long
    @Update suspend fun update(i: Issue)
    @Query("DELETE FROM issues WHERE id = :id") suspend fun deleteIssue(id: Long)

    @Query("SELECT * FROM photos WHERE ownerType = :type AND ownerId = :id ORDER BY takenAt ASC") fun photos(type: String, id: Long): Flow<List<Photo>>
    @Query("SELECT * FROM photos WHERE ownerType = :type AND ownerId = :id ORDER BY takenAt ASC") suspend fun photosOnce(type: String, id: Long): List<Photo>
    @Query("SELECT * FROM photos WHERE projectId = :pid") suspend fun photosOfProject(pid: Long): List<Photo>
    @Query("SELECT ownerId, COUNT(*) AS n FROM photos WHERE projectId = :pid AND ownerType = 'entry' GROUP BY ownerId") fun entryPhotoCounts(pid: Long): Flow<List<PhotoCount>>
    @Insert suspend fun insert(p: Photo): Long
    @Update suspend fun update(p: Photo)
    @Query("DELETE FROM photos WHERE id = :id") suspend fun deletePhoto(id: Long)
    @Query("DELETE FROM photos WHERE ownerType = :type AND ownerId = :id") suspend fun deletePhotosOf(type: String, id: Long)
}

data class PhotoCount(val ownerId: Long, val n: Int)

@Database(entities = [Project::class, DiaryEntry::class, Issue::class, Photo::class], version = 1, exportSchema = false)
abstract class SiteDb : RoomDatabase() {
    abstract fun dao(): SiteDao
}
