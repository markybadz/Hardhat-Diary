package com.example.sitelog.pdf

import android.content.Context
import com.example.sitelog.data.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Backup/export: one ZIP with CSV files for every register plus the project's photo files. */
object DataExport {
    fun csvCell(v: Any?): String {
        val s = v?.toString() ?: ""
        // Prefix formula-looking TEXT so spreadsheets don't execute it. Numbers (e.g. longitude -122.4) are left alone.
        val safe = if (v is String && s.isNotEmpty() && s[0] in "=+-@") "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
    fun csv(header: List<String>, rows: List<List<Any?>>): String =
        (listOf(header) + rows).joinToString("\r\n") { r -> r.joinToString(",") { csvCell(it) } } + "\r\n"

    /** Generated reports and ZIPs are throw-away copies: delete ones older than 3 days. */
    fun pruneOldFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - 3 * 86_400_000L
        dir.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    suspend fun export(ctx: Context, dao: SiteDao, pid: Long): File {
        val project = dao.project(pid) ?: error("Project missing")
        val dir = File(ctx.filesDir, "reports").apply { mkdirs() }
        val safe = project.name.replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
        pruneOldFiles(dir)
        val out = File(dir, "${safe}_backup_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.zip")
        val photos = dao.allPhotos(pid)
        val inspections = dao.inspectionsAsc(pid)
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray()); z.closeEntry() }
            put("backup.json", Backup.toJson(dao, pid).toString())
            put("project.csv", csv(listOf("name", "location", "client", "units"), listOf(listOf(project.name, project.location, project.client, project.units))))
            put("diary.csv", csv(listOf("date", "weather", "workers", "work_done", "notes"), dao.diaryAsc(pid).map { listOf(it.date, it.weather, it.manpower, it.workDone, it.notes) }))
            put("issues.csv", csv(listOf("title", "status", "priority", "location", "due", "responsible", "description"),
                dao.issuesAsc(pid).map { listOf(it.title, if (it.open) "Open" else "Closed", it.priority, it.location, it.dueDate, it.responsible, it.description) }))
            for (k in listOf("RFI", "RISK", "CHANGE")) {
                put("${k.lowercase()}.csv", csv(listOf("ref", "title", "status", "owner", "due", "probability", "impact", "score", "time_days", "cost_note", "description", "response"),
                    dao.pmAll(pid).filter { it.kind == k }.map { listOf(PmKinds.ref(k, it.number), it.title, it.status, it.owner, it.dueDate, it.probability, it.impact, KpiCalc.riskScore(it.probability, it.impact), it.timeDays, it.costNote, it.description, it.response) }))
            }
            put("milestones.csv", csv(listOf("name", "planned_date", "percent"), dao.milestonesOnce(pid).map { listOf(it.name, it.plannedDate, it.percent) }))
            val insRows = inspections.flatMap { i -> dao.itemsOnce(i.id).map { listOf(i.date, i.pack, i.inspector, it.text, it.result, it.note) } }
            put("inspections.csv", csv(listOf("date", "checklist", "inspector", "item", "result", "note"), insRows))
            put("photos.csv", csv(listOf("file", "attached_to", "taken_at", "lat", "lng", "caption"),
                photos.map { listOf("photos/" + File(it.path).name, "${it.ownerType} ${it.ownerId}", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(it.takenAt)), it.lat, it.lng, it.caption) }))
            for (r in dao.recordingsOnce(pid)) {
                val f = File(r.path)
                if (f.exists()) { z.putNextEntry(ZipEntry("audio/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
            put("recordings.csv", csv(listOf("title", "created", "duration_s", "language", "status", "transcript"),
                dao.recordingsOnce(pid).map { listOf(it.title, SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(it.createdAt)), it.durationMs / 1000, it.language, it.status, it.transcript) }))
            for (p in photos) {
                val f = File(p.path)
                if (f.exists()) { z.putNextEntry(ZipEntry("photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
        }
        return out
    }
}
