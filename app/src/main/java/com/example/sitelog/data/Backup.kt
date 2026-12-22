package com.example.sitelog.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

/** Full-fidelity project backup (backup.json inside the export ZIP) and restore as a new project. */
object Backup {
    const val FORMAT = "hardhat-diary-backup"
    const val VERSION = 1

    suspend fun toJson(dao: SiteDao, pid: Long): JSONObject {
        val project = dao.project(pid) ?: error("Project missing")
        val inspections = dao.inspectionsAsc(pid)
        return JSONObject().put("format", FORMAT).put("version", VERSION)
            .put("project", JSONObject().put("name", project.name).put("location", project.location).put("client", project.client).put("units", project.units))
            .put("diary", JSONArray(dao.diaryAsc(pid).map { JSONObject().put("id", it.id).put("date", it.date).put("weather", it.weather).put("manpower", it.manpower).put("workDone", it.workDone).put("notes", it.notes).put("createdAt", it.createdAt) }))
            .put("issues", JSONArray(dao.issuesAsc(pid).map { JSONObject().put("id", it.id).put("title", it.title).put("description", it.description).put("location", it.location).put("priority", it.priority).put("open", it.open).put("createdAt", it.createdAt).put("dueDate", it.dueDate).put("responsible", it.responsible) }))
            .put("pm", JSONArray(dao.pmAll(pid).map { JSONObject().put("kind", it.kind).put("number", it.number).put("title", it.title).put("description", it.description).put("status", it.status).put("owner", it.owner).put("dueDate", it.dueDate).put("probability", it.probability).put("impact", it.impact).put("response", it.response).put("timeDays", it.timeDays).put("costNote", it.costNote).put("createdAt", it.createdAt) }))
            .put("milestones", JSONArray(dao.milestonesOnce(pid).map { JSONObject().put("name", it.name).put("plannedDate", it.plannedDate).put("percent", it.percent) }))
            .put("inspections", JSONArray(inspections.map { i ->
                JSONObject().put("id", i.id).put("pack", i.pack).put("date", i.date).put("inspector", i.inspector).put("notes", i.notes).put("createdAt", i.createdAt)
                    .put("items", JSONArray(dao.itemsOnce(i.id).map { JSONObject().put("sort", it.sort).put("text", it.text).put("result", it.result).put("note", it.note) }))
            }))
            .put("photos", JSONArray(dao.allPhotos(pid).map {
                JSONObject().put("ownerType", it.ownerType).put("ownerId", it.ownerId).put("file", File(it.path).name).put("caption", it.caption).put("takenAt", it.takenAt)
                    .put("lat", it.lat ?: JSONObject.NULL).put("lng", it.lng ?: JSONObject.NULL)
            }))
            .put("recordings", JSONArray(dao.recordingsOnce(pid).map {
                JSONObject().put("title", it.title).put("file", File(it.path).name).put("durationMs", it.durationMs).put("createdAt", it.createdAt).put("transcript", it.transcript).put("language", it.language).put("status", if (it.status == "Transcribing") "Recorded" else it.status).put("model", it.model)
            }))
    }

    private fun JSONObject.str(k: String) = optString(k, "")
    private fun JSONObject.dbl(k: String): Double? = if (isNull(k) || !has(k)) null else getDouble(k)
    private fun <T> JSONArray.map2(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

    /** Restores into a NEW project named "<name> (restored)". Returns its id. Existing data is never touched. */
    suspend fun restore(ctx: Context, db: SiteDb, uri: Uri): Long {
        val photoDir = File(ctx.filesDir, "photos").apply { mkdirs() }
        val audioDir = File(ctx.filesDir, "audio").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val extracted = mutableMapOf<String, File>() // original file name -> new file
        var json: String? = null
        val written = mutableListOf<File>()
        try {
            ctx.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (e.isDirectory) continue
                        val base = File(e.name).name // never trust paths inside the zip
                        when {
                            e.name == "backup.json" -> json = z.readBytes().toString(Charsets.UTF_8)
                            e.name.startsWith("photos/") && base.isNotBlank() -> { val f = File(photoDir, "R${stamp}_$base"); f.outputStream().use { z.copyTo(it) }; extracted["p:$base"] = f; written += f }
                            e.name.startsWith("audio/") && base.isNotBlank() -> { val f = File(audioDir, "R${stamp}_$base"); f.outputStream().use { z.copyTo(it) }; extracted["a:$base"] = f; written += f }
                        }
                    }
                }
            } ?: error("Could not open the file")
            val root = JSONObject(json ?: error("This ZIP has no backup.json. Only ZIPs exported by Hardhat Diary 0.4 or later can be restored."))
            require(root.optString("format") == FORMAT) { "Not a Hardhat Diary backup" }
            require(root.optInt("version") <= VERSION) { "Backup was made by a newer app version" }
            val dao = db.dao()
            return db.withTransaction {
                val pj = root.getJSONObject("project")
                val pid = dao.insert(Project(name = pj.str("name") + " (restored)", location = pj.str("location"), client = pj.str("client"), units = pj.optString("units", "Metric")))
                val entryIds = mutableMapOf<Long, Long>(); val issueIds = mutableMapOf<Long, Long>(); val inspIds = mutableMapOf<Long, Long>()
                root.getJSONArray("diary").map2 { o -> entryIds[o.getLong("id")] = dao.insert(DiaryEntry(projectId = pid, date = o.str("date"), weather = o.str("weather"), manpower = o.optInt("manpower"), workDone = o.str("workDone"), notes = o.str("notes"), createdAt = o.optLong("createdAt"))) }
                root.getJSONArray("issues").map2 { o -> issueIds[o.getLong("id")] = dao.insert(Issue(projectId = pid, title = o.str("title"), description = o.str("description"), location = o.str("location"), priority = o.optString("priority", "Medium"), open = o.optBoolean("open", true), createdAt = o.optLong("createdAt"), dueDate = o.str("dueDate"), responsible = o.str("responsible"))) }
                root.getJSONArray("pm").map2 { o -> dao.insert(PmItem(projectId = pid, kind = o.str("kind"), number = o.optInt("number"), title = o.str("title"), description = o.str("description"), status = o.str("status"), owner = o.str("owner"), dueDate = o.str("dueDate"), probability = o.optInt("probability"), impact = o.optInt("impact"), response = o.str("response"), timeDays = o.optInt("timeDays"), costNote = o.str("costNote"), createdAt = o.optLong("createdAt"))) }
                root.getJSONArray("milestones").map2 { o -> dao.insert(Milestone(projectId = pid, name = o.str("name"), plannedDate = o.str("plannedDate"), percent = o.optInt("percent"))) }
                root.getJSONArray("inspections").map2 { o ->
                    val iid = dao.insert(Inspection(projectId = pid, pack = o.str("pack"), date = o.str("date"), inspector = o.str("inspector"), notes = o.str("notes"), createdAt = o.optLong("createdAt")))
                    inspIds[o.getLong("id")] = iid
                    dao.insertItems(o.getJSONArray("items").map2 { it2 -> InspectionItem(inspectionId = iid, sort = it2.optInt("sort"), text = it2.str("text"), result = it2.optString("result", "Not inspected"), note = it2.str("note")) })
                }
                root.getJSONArray("photos").map2 { o ->
                    val f = extracted["p:" + o.str("file")] ?: return@map2
                    val newOwner = when (o.str("ownerType")) { "entry" -> entryIds[o.getLong("ownerId")]; "issue" -> issueIds[o.getLong("ownerId")]; "inspection" -> inspIds[o.getLong("ownerId")]; else -> null } ?: return@map2
                    dao.insert(Photo(projectId = pid, ownerType = o.str("ownerType"), ownerId = newOwner, path = f.path, caption = o.str("caption"), takenAt = o.optLong("takenAt"), lat = o.dbl("lat"), lng = o.dbl("lng")))
                }
                root.optJSONArray("recordings")?.map2 { o ->
                    val f = extracted["a:" + o.str("file")] ?: return@map2
                    dao.insert(Recording(projectId = pid, title = o.str("title"), path = f.path, durationMs = o.optLong("durationMs"), createdAt = o.optLong("createdAt"), transcript = o.str("transcript"), language = o.str("language"), status = o.optString("status", "Recorded"), model = o.str("model")))
                }
                pid
            }
        } catch (t: Throwable) {
            written.forEach { it.delete() } // do not leave half-restored files behind
            throw t
        }
    }
}
