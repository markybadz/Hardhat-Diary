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
    @ColumnInfo(defaultValue = "'Metric'") val units: String = "Metric", // Metric or Imperial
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
    @ColumnInfo(defaultValue = "''") val dueDate: String = "",
    @ColumnInfo(defaultValue = "''") val responsible: String = "",
)

/**
 * One table for the three project-management registers.
 * kind: RFI, RISK or CHANGE. For RISK, probability and impact are 1..5 (score = p * i).
 * response holds the RFI answer, the risk mitigation, or the change decision note.
 */
@Entity(tableName = "pm_items", indices = [Index("projectId", "kind")])
data class PmItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val kind: String,
    val number: Int,
    val title: String = "",
    val description: String = "",
    val status: String,
    val owner: String = "",
    val dueDate: String = "",
    val probability: Int = 0,
    val impact: Int = 0,
    val response: String = "",
    val timeDays: Int = 0,
    val costNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "milestones", indices = [Index("projectId")])
data class Milestone(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val plannedDate: String = "",
    val percent: Int = 0,
)

@Entity(tableName = "inspections", indices = [Index("projectId")])
data class Inspection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val pack: String,
    val date: String,
    val inspector: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** result: Compliant, Non-compliant, N/A, Not inspected. */
@Entity(tableName = "inspection_items", indices = [Index("inspectionId")])
data class InspectionItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val inspectionId: Long,
    val sort: Int,
    val text: String,
    val result: String = "Not inspected",
    val note: String = "",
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

/** A voice recording (16 kHz mono WAV in app storage) and its on-device transcript. status: Recorded, Transcribing, Done, Failed. */
@Entity(tableName = "recordings", indices = [Index("projectId")])
data class Recording(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val title: String = "",
    val path: String,
    val durationMs: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val transcript: String = "",
    val language: String = "",
    val status: String = "Recorded",
    val model: String = "",
)

@Dao
interface SiteDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC") fun projects(): Flow<List<Project>>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun project(id: Long): Project?
    @Query("SELECT * FROM projects WHERE id = :id") fun projectFlow(id: Long): Flow<Project?>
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
    @Query("SELECT * FROM pm_items WHERE projectId = :pid AND kind = :kind ORDER BY number DESC") fun pm(pid: Long, kind: String): Flow<List<PmItem>>
    @Query("SELECT * FROM pm_items WHERE projectId = :pid ORDER BY kind, number") suspend fun pmAll(pid: Long): List<PmItem>
    @Query("SELECT * FROM pm_items WHERE projectId = :pid") fun pmFlow(pid: Long): Flow<List<PmItem>>
    @Query("SELECT * FROM pm_items WHERE id = :id") suspend fun pmItem(id: Long): PmItem?
    @Query("SELECT COALESCE(MAX(number), 0) + 1 FROM pm_items WHERE projectId = :pid AND kind = :kind") suspend fun nextPmNumber(pid: Long, kind: String): Int
    @Insert suspend fun insert(i: PmItem): Long
    @Update suspend fun update(i: PmItem)
    @Query("DELETE FROM pm_items WHERE id = :id") suspend fun deletePm(id: Long)

    @Query("SELECT * FROM milestones WHERE projectId = :pid ORDER BY plannedDate, id") fun milestones(pid: Long): Flow<List<Milestone>>
    @Query("SELECT * FROM milestones WHERE projectId = :pid ORDER BY plannedDate, id") suspend fun milestonesOnce(pid: Long): List<Milestone>
    @Insert suspend fun insert(m: Milestone): Long
    @Update suspend fun update(m: Milestone)
    @Query("DELETE FROM milestones WHERE id = :id") suspend fun deleteMilestone(id: Long)

    @Query("SELECT * FROM inspections WHERE projectId = :pid ORDER BY date DESC, id DESC") fun inspections(pid: Long): Flow<List<Inspection>>
    @Query("SELECT * FROM inspections WHERE projectId = :pid ORDER BY date ASC, id ASC") suspend fun inspectionsAsc(pid: Long): List<Inspection>
    @Query("SELECT * FROM inspections WHERE id = :id") suspend fun inspection(id: Long): Inspection?
    @Insert suspend fun insert(i: Inspection): Long
    @Update suspend fun update(i: Inspection)
    @Query("DELETE FROM inspections WHERE id = :id") suspend fun deleteInspection(id: Long)
    @Insert suspend fun insertItems(items: List<InspectionItem>)
    @Update suspend fun updateItem(i: InspectionItem)
    @Query("SELECT * FROM inspection_items WHERE inspectionId = :id ORDER BY sort") fun items(id: Long): Flow<List<InspectionItem>>
    @Query("SELECT * FROM inspection_items WHERE inspectionId = :id ORDER BY sort") suspend fun itemsOnce(id: Long): List<InspectionItem>
    @Query("SELECT ii.* FROM inspection_items ii JOIN inspections i ON i.id = ii.inspectionId WHERE i.projectId = :pid") fun allItems(pid: Long): Flow<List<InspectionItem>>
    @Query("SELECT ii.* FROM inspection_items ii JOIN inspections i ON i.id = ii.inspectionId WHERE i.projectId = :pid") suspend fun allItemsOnce(pid: Long): List<InspectionItem>
    @Query("DELETE FROM inspection_items WHERE inspectionId = :id") suspend fun deleteItemsOf(id: Long)

    @Query("SELECT * FROM recordings WHERE projectId = :pid ORDER BY createdAt DESC") fun recordings(pid: Long): Flow<List<Recording>>
    @Query("SELECT * FROM recordings WHERE projectId = :pid ORDER BY createdAt ASC") suspend fun recordingsOnce(pid: Long): List<Recording>
    @Query("SELECT * FROM recordings WHERE id = :id") suspend fun recording(id: Long): Recording?
    @Insert suspend fun insert(r: Recording): Long
    @Update suspend fun update(r: Recording)
    @Query("DELETE FROM recordings WHERE id = :id") suspend fun deleteRecording(id: Long)
    @Query("UPDATE recordings SET status = 'Failed' WHERE status = 'Transcribing'") suspend fun failStuckTranscriptions()

    // Bulk deletes used inside one transaction when a project is removed.
    @Query("DELETE FROM diary WHERE projectId = :pid") suspend fun deleteDiaryOf(pid: Long)
    @Query("DELETE FROM issues WHERE projectId = :pid") suspend fun deleteIssuesOf(pid: Long)
    @Query("DELETE FROM pm_items WHERE projectId = :pid") suspend fun deletePmOf(pid: Long)
    @Query("DELETE FROM milestones WHERE projectId = :pid") suspend fun deleteMilestonesOf(pid: Long)
    @Query("DELETE FROM inspection_items WHERE inspectionId IN (SELECT id FROM inspections WHERE projectId = :pid)") suspend fun deleteInspectionItemsOfProject(pid: Long)
    @Query("DELETE FROM inspections WHERE projectId = :pid") suspend fun deleteInspectionsOf(pid: Long)
    @Query("DELETE FROM photos WHERE projectId = :pid") suspend fun deletePhotosOfProject(pid: Long)
    @Query("DELETE FROM recordings WHERE projectId = :pid") suspend fun deleteRecordingsOf(pid: Long)

    @Query("SELECT * FROM photos WHERE projectId = :pid ORDER BY takenAt") suspend fun allPhotos(pid: Long): List<Photo>
    @Insert suspend fun insert(p: Photo): Long
    @Update suspend fun update(p: Photo)
    @Query("DELETE FROM photos WHERE id = :id") suspend fun deletePhoto(id: Long)
    @Query("DELETE FROM photos WHERE ownerType = :type AND ownerId = :id") suspend fun deletePhotosOf(type: String, id: Long)
}

data class PhotoCount(val ownerId: Long, val n: Int)

@Database(entities = [Project::class, DiaryEntry::class, Issue::class, Photo::class, PmItem::class, Milestone::class, Inspection::class, InspectionItem::class, Recording::class], version = 3, exportSchema = true)
abstract class SiteDb : RoomDatabase() {
    abstract fun dao(): SiteDao
}
