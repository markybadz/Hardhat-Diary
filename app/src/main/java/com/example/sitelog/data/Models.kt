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
    /** RACI column headings, comma separated (at most 6). Empty until the user opens the RACI tab. */
    @ColumnInfo(defaultValue = "''") val raciRoles: String = "",
)

@Entity(tableName = "diary", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId")])
data class DiaryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val date: String, // yyyy-MM-dd
    val weather: String = "",
    val manpower: Int = 0,
    val workDone: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "''") val equipment: String = "",
)

@Entity(tableName = "issues", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId")])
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
    /** 5 Whys as a JSON array of up to 5 strings (see [RootCause]). */
    @ColumnInfo(defaultValue = "''") val whys: String = "",
    @ColumnInfo(defaultValue = "''") val rootCause: String = "",
    @ColumnInfo(defaultValue = "''") val correctiveAction: String = "",
    /** Fishbone causes as a JSON object: category -> list of causes (see [RootCause]). */
    @ColumnInfo(defaultValue = "''") val fishbone: String = "",
)

/**
 * One table for the three project-management registers.
 * kind: RFI, RISK or CHANGE. For RISK, probability and impact are 1..5 (score = p * i).
 * response holds the RFI answer, the risk mitigation, or the change decision note.
 */
@Entity(tableName = "pm_items", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId", "kind")])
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

@Entity(tableName = "milestones", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId")])
data class Milestone(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val plannedDate: String = "",
    val percent: Int = 0,
)

@Entity(tableName = "inspections", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId")])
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
@Entity(tableName = "inspection_items", foreignKeys = [ForeignKey(entity = Inspection::class, parentColumns = ["id"], childColumns = ["inspectionId"], onDelete = ForeignKey.CASCADE)], indices = [Index("inspectionId")])
data class InspectionItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val inspectionId: Long,
    val sort: Int,
    val text: String,
    val result: String = "Not inspected",
    val note: String = "",
)

/** ownerType is "entry" or "issue". */
@Entity(tableName = "photos", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId"), Index("ownerType", "ownerId")])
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
    /** Time zone the phone was set to when the photo was taken, e.g. Asia/Manila. */
    @ColumnInfo(defaultValue = "''") val tzId: String = "",
    /** Horizontal accuracy of the GPS fix in metres, if the phone reported one. */
    val accuracyM: Double? = null,
    /** SHA-256 of the original camera file (kept in [origPath]). Reference only, not proof of authenticity. */
    @ColumnInfo(defaultValue = "''") val sha256: String = "",
    /** Untouched camera original with its own EXIF. Empty for photos taken before 0.4. */
    @ColumnInfo(defaultValue = "''") val origPath: String = "",
    /** "camera" (stamped by the app when taken), "gallery" (imported, date and GPS only if the file carried them) or "gallery_manual" (date typed in by the user). takenAt = 0 means no date. */
    @ColumnInfo(defaultValue = "'camera'") val source: String = "camera",
)

/** One activity row of a project's RACI matrix. [cells] is "R,A,,I" aligned with the project's roles. */
@Entity(tableName = "raci_rows", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId")])
data class RaciRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val activity: String,
    @ColumnInfo(defaultValue = "''") val cells: String = "",
    @ColumnInfo(defaultValue = "0") val sort: Int = 0,
)

@Dao
interface SiteDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC") fun projects(): Flow<List<Project>>
    @Query("SELECT * FROM projects") suspend fun projectsOnce(): List<Project>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun project(id: Long): Project?
    @Query("SELECT * FROM projects WHERE id = :id") fun projectFlow(id: Long): Flow<Project?>
    @Insert suspend fun insert(p: Project): Long
    @Update suspend fun update(p: Project)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun deleteProject(id: Long)

    @Insert suspend fun insert(r: Recording): Long
    @Update suspend fun update(r: Recording)
    @Query("SELECT * FROM recordings WHERE projectId = :pid ORDER BY createdAt DESC") fun recordings(pid: Long): Flow<List<Recording>>
    @Query("SELECT * FROM recordings WHERE projectId = :pid ORDER BY createdAt ASC") suspend fun recordingsOnce(pid: Long): List<Recording>
    @Query("SELECT * FROM recordings WHERE id = :id") suspend fun recording(id: Long): Recording?
    @Query("SELECT path FROM recordings") suspend fun allRecordingPaths(): List<String>
    @Query("UPDATE recordings SET transcript = :text WHERE id = :id") suspend fun setTranscript(id: Long, text: String)
    @Query("DELETE FROM recordings WHERE id = :id") suspend fun deleteRecording(id: Long)

    @Query("SELECT * FROM diary WHERE projectId = :pid ORDER BY date DESC, id DESC") fun diary(pid: Long): Flow<List<DiaryEntry>>
    @Query("SELECT * FROM diary WHERE projectId = :pid ORDER BY date ASC, id ASC") suspend fun diaryAsc(pid: Long): List<DiaryEntry>
    @Query("SELECT * FROM diary WHERE id = :id") suspend fun entry(id: Long): DiaryEntry?
    @Insert suspend fun insert(e: DiaryEntry): Long
    @Update suspend fun update(e: DiaryEntry)
    @Query("DELETE FROM diary WHERE id = :id") suspend fun deleteEntry(id: Long)

    @Query("SELECT * FROM issues WHERE projectId = :pid ORDER BY open DESC, createdAt DESC") fun issues(pid: Long): Flow<List<Issue>>
    @Query("SELECT * FROM issues WHERE projectId = :pid ORDER BY createdAt ASC") suspend fun issuesAsc(pid: Long): List<Issue>
    @Query("SELECT COUNT(*) FROM issues WHERE projectId = :pid AND title = :title AND open = 1") suspend fun openIssueCount(pid: Long, title: String): Int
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

    @Query("SELECT * FROM photos WHERE projectId = :pid ORDER BY takenAt") suspend fun allPhotos(pid: Long): List<Photo>
    @Insert suspend fun insert(p: Photo): Long
    @Update suspend fun update(p: Photo)
    @Query("SELECT path FROM photos UNION SELECT origPath FROM photos WHERE origPath != ''") suspend fun allPhotoPaths(): List<String>
    @Query("SELECT sha256 FROM photos WHERE projectId = :pid AND sha256 != ''") suspend fun hashesOf(pid: Long): List<String>
    @Query("SELECT path FROM photos WHERE projectId = :pid UNION SELECT origPath FROM photos WHERE projectId = :pid AND origPath != ''") suspend fun photoPathsOf(pid: Long): List<String>
    /** Photos whose owner row (diary entry, issue or inspection) no longer exists. */
    @Query("""SELECT * FROM photos WHERE (ownerType = 'entry' AND ownerId NOT IN (SELECT id FROM diary))
        OR (ownerType = 'issue' AND ownerId NOT IN (SELECT id FROM issues))
        OR (ownerType = 'inspection' AND ownerId NOT IN (SELECT id FROM inspections))
        OR (ownerType = 'mom' AND ownerId NOT IN (SELECT id FROM meeting_items))
        OR ownerType NOT IN ('entry','issue','inspection','mom')""") suspend fun orphanPhotos(): List<Photo>
    @Query("DELETE FROM photos WHERE id = :id") suspend fun deletePhoto(id: Long)
    @Query("DELETE FROM photos WHERE ownerType = :type AND ownerId = :id") suspend fun deletePhotosOf(type: String, id: Long)

    @Query("SELECT * FROM raci_rows WHERE projectId = :pid ORDER BY sort, id") fun raciRows(pid: Long): Flow<List<RaciRow>>
    @Query("SELECT * FROM raci_rows WHERE projectId = :pid ORDER BY sort, id") suspend fun raciOnce(pid: Long): List<RaciRow>
    @Insert suspend fun insert(r: RaciRow): Long
    @Update suspend fun update(r: RaciRow)
    @Query("DELETE FROM raci_rows WHERE id = :id") suspend fun deleteRaci(id: Long)

    @Query("SELECT * FROM meetings WHERE projectId = :pid ORDER BY date DESC, id DESC") fun meetings(pid: Long): Flow<List<Meeting>>
    @Query("SELECT * FROM meetings WHERE projectId = :pid ORDER BY date, id") suspend fun meetingsOnce(pid: Long): List<Meeting>
    @Query("SELECT * FROM meetings WHERE id = :id") suspend fun meeting(id: Long): Meeting?
    @Insert suspend fun insert(m: Meeting): Long
    @Update suspend fun update(m: Meeting)
    @Query("DELETE FROM meetings WHERE id = :id") suspend fun deleteMeeting(id: Long)
    @Query("SELECT * FROM meeting_items WHERE meetingId = :id ORDER BY sort, id") fun meetingItems(id: Long): Flow<List<MeetingItem>>
    @Query("SELECT * FROM meeting_items WHERE meetingId = :id ORDER BY sort, id") suspend fun meetingItemsOnce(id: Long): List<MeetingItem>
    @Query("SELECT i.* FROM meeting_items i JOIN meetings m ON m.id = i.meetingId WHERE m.projectId = :pid ORDER BY m.date, m.id, i.sort, i.id") fun projectMeetingItems(pid: Long): Flow<List<MeetingItem>>
    @Query("SELECT * FROM meeting_items WHERE id = :id") suspend fun meetingItem(id: Long): MeetingItem?
    @Insert suspend fun insert(i: MeetingItem): Long
    @Update suspend fun update(i: MeetingItem)
    @Query("DELETE FROM meeting_items WHERE id = :id") suspend fun deleteMeetingItem(id: Long)
}

/** One set of minutes. [attendees] has one line per company: "Company: Name*, Name" (* = present in the room). */
@Entity(tableName = "meetings", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)], indices = [Index("projectId")])
data class Meeting(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val committee: String = "",
    val title: String = "",
    val number: String = "",
    val subject: String = "",
    val date: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val venue: String = "",
    val materials: String = "",
    val attendees: String = "",
    val preparedBy: String = "",
    val reviewedBy: String = "",
    val approvedBy: String = "",
)

/** One agenda row. A row with a responsible person or due date is an action item and shows on the tracker until [done]. */
@Entity(tableName = "meeting_items", foreignKeys = [ForeignKey(entity = Meeting::class, parentColumns = ["id"], childColumns = ["meetingId"], onDelete = ForeignKey.CASCADE)], indices = [Index("meetingId")])
data class MeetingItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meetingId: Long,
    val sort: Int = 0,
    /** false = numbered agenda heading, true = sub-item under the heading above. */
    val sub: Boolean = false,
    val title: String = "",
    val particulars: String = "",
    val responsible: String = "",
    val dueDate: String = "",
    val done: Boolean = false,
)

data class PhotoCount(val ownerId: Long, val n: Int)

/** One voice recording (a WAV file at [path]) and its transcript. */
@Entity(tableName = "recordings", indices = [Index("projectId")], foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)])
data class Recording(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val title: String,
    val path: String,
    val durationMs: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val transcript: String = "",
)

@Database(entities = [Project::class, DiaryEntry::class, Issue::class, Photo::class, PmItem::class, Milestone::class, Inspection::class, InspectionItem::class, RaciRow::class, Meeting::class, MeetingItem::class, Recording::class], version = 7, exportSchema = true)
abstract class SiteDb : RoomDatabase() {
    abstract fun dao(): SiteDao
}
