package com.example.sitelog.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Reads a project into JSON, and restores a validated backup as a NEW project. Existing data is never modified by a restore. */
object Backup {
    const val DB_SCHEMA = 7

    suspend fun toJson(dao: SiteDao, pid: Long): JSONObject {
        val project = dao.project(pid) ?: error("Project missing")
        return JSONObject()
            .put("project", JSONObject().put("name", project.name).put("location", project.location).put("client", project.client).put("units", project.units).put("raciRoles", project.raciRoles))
            .put("diary", JSONArray(dao.diaryAsc(pid).map { JSONObject().put("id", it.id).put("date", it.date).put("weather", it.weather).put("manpower", it.manpower).put("workDone", it.workDone).put("notes", it.notes).put("createdAt", it.createdAt).put("equipment", it.equipment) }))
            .put("issues", JSONArray(dao.issuesAsc(pid).map { JSONObject().put("id", it.id).put("title", it.title).put("description", it.description).put("location", it.location).put("priority", it.priority).put("open", it.open).put("createdAt", it.createdAt).put("dueDate", it.dueDate).put("responsible", it.responsible).put("whys", it.whys).put("rootCause", it.rootCause).put("correctiveAction", it.correctiveAction).put("fishbone", it.fishbone) }))
            .put("pm", JSONArray(dao.pmAll(pid).map { JSONObject().put("kind", it.kind).put("number", it.number).put("title", it.title).put("description", it.description).put("status", it.status).put("owner", it.owner).put("dueDate", it.dueDate).put("probability", it.probability).put("impact", it.impact).put("response", it.response).put("timeDays", it.timeDays).put("costNote", it.costNote).put("createdAt", it.createdAt) }))
            .put("milestones", JSONArray(dao.milestonesOnce(pid).map { JSONObject().put("name", it.name).put("plannedDate", it.plannedDate).put("percent", it.percent) }))
            .put("inspections", JSONArray(dao.inspectionsAsc(pid).map { i ->
                JSONObject().put("id", i.id).put("pack", i.pack).put("date", i.date).put("inspector", i.inspector).put("notes", i.notes).put("createdAt", i.createdAt)
                    .put("items", JSONArray(dao.itemsOnce(i.id).map { JSONObject().put("sort", it.sort).put("text", it.text).put("result", it.result).put("note", it.note) }))
            }))
            .put("photos", JSONArray(dao.allPhotos(pid).map {
                JSONObject().put("ownerType", it.ownerType).put("ownerId", it.ownerId).put("file", File(it.path).name).put("caption", it.caption).put("takenAt", it.takenAt)
                    .put("lat", it.lat ?: JSONObject.NULL).put("lng", it.lng ?: JSONObject.NULL)
                    .put("tzId", it.tzId).put("accuracyM", it.accuracyM ?: JSONObject.NULL).put("sha256", it.sha256).put("source", it.source)
            }))
            .put("meetings", JSONArray(dao.meetingsOnce(pid).map { m ->
                JSONObject().put("committee", m.committee).put("title", m.title).put("number", m.number).put("subject", m.subject).put("date", m.date)
                    .put("startTime", m.startTime).put("endTime", m.endTime).put("venue", m.venue).put("materials", m.materials).put("attendees", m.attendees)
                    .put("preparedBy", m.preparedBy).put("reviewedBy", m.reviewedBy).put("approvedBy", m.approvedBy)
                    .put("items", JSONArray(dao.meetingItemsOnce(m.id).map { i -> JSONObject().put("id", i.id).put("sort", i.sort).put("sub", i.sub).put("title", i.title)
                        .put("particulars", i.particulars).put("responsible", i.responsible).put("dueDate", i.dueDate).put("done", i.done) }))
            }))
            // A recording whose file has gone missing is left out, so the backup as a whole stays restorable.
            .put("recordings", JSONArray(dao.recordingsOnce(pid).filter { File(it.path).exists() }.map {
                JSONObject().put("title", it.title).put("file", File(it.path).name).put("durationMs", it.durationMs).put("createdAt", it.createdAt).put("transcript", it.transcript)
            }))
            .put("raci", JSONArray(dao.raciOnce(pid).map { JSONObject().put("activity", it.activity).put("cells", it.cells).put("sort", it.sort) }))
    }

    private fun JSONObject.str(k: String) = optString(k, "")
    private fun JSONObject.dbl(k: String): Double? = if (!has(k) || isNull(k)) null else getDouble(k)
    private inline fun <T> JSONArray.each(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

    /** Summary used by the confirmation dialog. Validates the archive but changes nothing. */
    fun inspect(ctx: Context, uri: Uri): Pair<File, BackupFormat.Validated> {
        val tmp = File(ctx.cacheDir, "restore_${System.currentTimeMillis()}.zip")
        try {
            ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } } ?: throw BackupException("Could not open the selected file.")
            return tmp to BackupFormat.validate(tmp, DB_SCHEMA)
        } catch (t: Throwable) { tmp.delete(); throw t }
    }

    /**
     * Extracts photos, then inserts everything in ONE database transaction. If anything fails the transaction rolls back and
     * the extracted files are deleted; the existing database and photos are untouched either way.
     */
    suspend fun restore(ctx: Context, store: SiteStore, zip: File, v: BackupFormat.Validated): Long {
        val photoDir = File(ctx.filesDir, "photos").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val extracted = mutableMapOf<String, File>()
        val audioDir = File(ctx.filesDir, "audio").apply { mkdirs() }
        val extractedAudio = mutableMapOf<String, File>()
        try {
            java.util.zip.ZipFile(zip).use { z ->
                for (f in v.manifest.files.filter { it.path != "data.json" }) {
                    val audio = f.path.startsWith("audio/")
                    val name = f.path.substringAfter('/')
                    val dest = File(if (audio) audioDir else photoDir, "R${stamp}_$name")
                    z.getInputStream(z.getEntry(f.path)).use { i -> dest.outputStream().use { i.copyTo(it) } }
                    if (BackupFormat.sha256(dest) != f.sha256.lowercase()) throw BackupException("Checksum mismatch while extracting $name")
                    (if (audio) extractedAudio else extracted)[name] = dest
                }
            }
            val root = v.data
            val dao = store.dao
            return store.db.withTransaction {
                val pj = root.getJSONObject("project")
                val pid = dao.insert(Project(name = pj.str("name") + " (restored)", location = pj.str("location"), client = pj.str("client"), units = pj.optString("units", "Metric"), raciRoles = pj.str("raciRoles")))
                val entryIds = mutableMapOf<Long, Long>(); val issueIds = mutableMapOf<Long, Long>(); val inspIds = mutableMapOf<Long, Long>()
                root.getJSONArray("diary").each { o -> entryIds[o.getLong("id")] = dao.insert(DiaryEntry(projectId = pid, date = o.str("date"), weather = o.str("weather"), manpower = o.optInt("manpower"), workDone = o.str("workDone"), notes = o.str("notes"), createdAt = o.optLong("createdAt"), equipment = o.str("equipment"))) }
                root.getJSONArray("issues").each { o -> issueIds[o.getLong("id")] = dao.insert(Issue(projectId = pid, title = o.str("title"), description = o.str("description"), location = o.str("location"), priority = o.optString("priority", "Medium"), open = o.optBoolean("open", true), createdAt = o.optLong("createdAt"), dueDate = o.str("dueDate"), responsible = o.str("responsible"), whys = o.str("whys"), rootCause = o.str("rootCause"), correctiveAction = o.str("correctiveAction"), fishbone = o.str("fishbone"))) }
                root.getJSONArray("pm").each { o -> dao.insert(PmItem(projectId = pid, kind = o.str("kind"), number = o.optInt("number"), title = o.str("title"), description = o.str("description"), status = o.str("status"), owner = o.str("owner"), dueDate = o.str("dueDate"), probability = o.optInt("probability"), impact = o.optInt("impact"), response = o.str("response"), timeDays = o.optInt("timeDays"), costNote = o.str("costNote"), createdAt = o.optLong("createdAt"))) }
                root.getJSONArray("milestones").each { o -> dao.insert(Milestone(projectId = pid, name = o.str("name"), plannedDate = o.str("plannedDate"), percent = o.optInt("percent"))) }
                root.getJSONArray("inspections").each { o ->
                    val iid = dao.insert(Inspection(projectId = pid, pack = o.str("pack"), date = o.str("date"), inspector = o.str("inspector"), notes = o.str("notes"), createdAt = o.optLong("createdAt")))
                    inspIds[o.getLong("id")] = iid
                    dao.insertItems(o.getJSONArray("items").each { x -> InspectionItem(inspectionId = iid, sort = x.optInt("sort"), text = x.str("text"), result = x.optString("result", "Not inspected"), note = x.str("note")) })
                }
                // Absent in backups made before version 0.5.0.
                val momIds = mutableMapOf<Long, Long>()
                root.optJSONArray("meetings")?.each { o ->
                    val mid = dao.insert(Meeting(projectId = pid, committee = o.str("committee"), title = o.str("title"), number = o.str("number"), subject = o.str("subject"), date = o.str("date"),
                        startTime = o.str("startTime"), endTime = o.str("endTime"), venue = o.str("venue"), materials = o.str("materials"), attendees = o.str("attendees"),
                        preparedBy = o.str("preparedBy"), reviewedBy = o.str("reviewedBy"), approvedBy = o.str("approvedBy")))
                    o.getJSONArray("items").each { x -> momIds[x.getLong("id")] = dao.insert(MeetingItem(meetingId = mid, sort = x.optInt("sort"), sub = x.optBoolean("sub"), title = x.str("title"),
                        particulars = x.str("particulars"), responsible = x.str("responsible"), dueDate = x.str("dueDate"), done = x.optBoolean("done"))) }
                }
                root.getJSONArray("photos").each { o ->
                    val file = extracted[o.str("file")] ?: throw BackupException("Photo file missing: ${o.str("file")}")
                    val owner = when (o.str("ownerType")) { "entry" -> entryIds[o.getLong("ownerId")]; "issue" -> issueIds[o.getLong("ownerId")]; "inspection" -> inspIds[o.getLong("ownerId")]; "mom" -> momIds[o.getLong("ownerId")]; else -> null }
                        ?: throw BackupException("A photo points to a record that is not in the backup")
                    dao.insert(Photo(projectId = pid, ownerType = o.str("ownerType"), ownerId = owner, path = file.path, caption = o.str("caption"), takenAt = o.optLong("takenAt"), lat = o.dbl("lat"), lng = o.dbl("lng"), tzId = o.str("tzId"), accuracyM = o.dbl("accuracyM"), sha256 = o.str("sha256"), source = o.optString("source", "camera")))
                }
                // Absent in backups made before version 0.4.3.
                root.optJSONArray("raci")?.each { o -> dao.insert(RaciRow(projectId = pid, activity = o.str("activity"), cells = o.str("cells"), sort = o.optInt("sort"))) }
                root.optJSONArray("recordings")?.each { o ->
                    val file = extractedAudio[o.str("file")] ?: throw BackupException("Recording file missing: ${o.str("file")}")
                    dao.insert(Recording(projectId = pid, title = o.str("title"), path = file.path, durationMs = o.optLong("durationMs"), createdAt = o.optLong("createdAt"), transcript = o.str("transcript")))
                }
                pid
            }
        } catch (t: Throwable) {
            (extracted.values + extractedAudio.values).forEach { it.delete() }
            throw t
        }
    }
}
