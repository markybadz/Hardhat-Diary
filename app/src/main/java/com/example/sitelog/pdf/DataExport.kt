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
        // Prefix formula-looking TEXT so spreadsheets don't execute it. Numbers (longitude -122.4, time -3) stay numeric.
        val safe = if (v is String && s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
    fun csv(header: List<String>, rows: List<List<Any?>>): String =
        (listOf(header) + rows).joinToString("\r\n") { r -> r.joinToString(",") { csvCell(it) } } + "\r\n"

    fun retentionDays(ctx: Context): Int = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getInt("retention_days", 3)
    fun setRetentionDays(ctx: Context, days: Int) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putInt("retention_days", days).apply()

    /**
     * Generated PDFs and CSV ZIPs are throw-away copies: delete ones older than [days]. Backup ZIPs are kept at least
     * 30 days because "Share backup" may be the only copy until the user stores it. Photos and the database are never touched.
     */
    fun pruneOldFiles(dir: File, days: Int = 3, now: Long = System.currentTimeMillis()): Int {
        var n = 0
        dir.listFiles()?.filter { it.isFile }?.forEach { f ->
            val keepDays = if (f.name.contains("_backup_")) maxOf(days, 30) else days
            if (now - f.lastModified() > keepDays * 86_400_000L && f.delete()) n++
        }
        return n
    }

    /** Restorable backup: manifest.json + data.json + photos (see BackupFormat). */
    suspend fun backup(ctx: Context, dao: SiteDao, pid: Long, appVersion: String): File {
        val project = dao.project(pid) ?: error("Project missing")
        val dir = File(ctx.filesDir, "reports").apply { mkdirs() }
        pruneOldFiles(dir, retentionDays(ctx))
        val safe = project.name.replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
        val out = File(dir, "${safe}_backup_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.zip")
        try {
            out.outputStream().use { BackupFormat.write(it, Backup.toJson(dao, pid), dao.allPhotos(pid).map { p -> File(p.path) }, appVersion, Backup.DB_SCHEMA, audio = dao.recordingsOnce(pid).map { r -> File(r.path) }) }
        } catch (t: Throwable) { out.delete(); throw t }
        return out
    }

    /** Spreadsheet export: CSV per register plus photos. Not restorable; use [backup] for that. */
    suspend fun export(ctx: Context, dao: SiteDao, pid: Long): File {
        val project = dao.project(pid) ?: error("Project missing")
        val dir = File(ctx.filesDir, "reports").apply { mkdirs() }
        val safe = project.name.replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
        pruneOldFiles(dir, retentionDays(ctx))
        val out = File(dir, "${safe}_backup_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.zip")
        val photos = dao.allPhotos(pid)
        val inspections = dao.inspectionsAsc(pid)
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray()); z.closeEntry() }
            put("project.csv", csv(listOf("name", "location", "client", "units"), listOf(listOf(project.name, project.location, project.client, project.units))))
            put("diary.csv", csv(listOf("date", "weather", "workers", "equipment", "work_done", "notes"), dao.diaryAsc(pid).map { listOf(it.date, it.weather, it.manpower, it.equipment, it.workDone, it.notes) }))
            put("issues.csv", csv(listOf("title", "status", "priority", "location", "due", "responsible", "description", "why_1", "why_2", "why_3", "why_4", "why_5", "root_cause", "corrective_action", "fishbone"),
                dao.issuesAsc(pid).map { listOf(it.title, if (it.open) "Open" else "Closed", it.priority, it.location, it.dueDate, it.responsible, it.description) + RootCause.decodeWhys(it.whys) + listOf(it.rootCause, it.correctiveAction,
                    RootCause.decodeFishbone(it.fishbone).filterValues { v -> v.isNotEmpty() }.entries.joinToString(" | ") { (k, v) -> "$k: ${v.joinToString("; ")}" }) }))
            for (k in listOf("RFI", "RISK", "CHANGE")) {
                put("${k.lowercase()}.csv", csv(listOf("ref", "title", "status", "owner", "due", "probability", "impact", "score", "time_days", "cost_note", "description", "response"),
                    dao.pmAll(pid).filter { it.kind == k }.map { listOf(PmKinds.ref(k, it.number), it.title, it.status, it.owner, it.dueDate, it.probability, it.impact, KpiCalc.riskScore(it.probability, it.impact), it.timeDays, it.costNote, it.description, it.response) }))
            }
            val roles = Raci.roles(project.raciRoles)
            if (roles.isNotEmpty()) put("raci.csv", csv(listOf("activity") + roles, dao.raciOnce(pid).map { listOf(it.activity) + Raci.cells(it.cells, roles.size) }))
            put("meeting_items.csv", csv(listOf("meeting_no", "date", "heading", "particulars", "responsible", "due", "done"),
                dao.meetingsOnce(pid).flatMap { m -> dao.meetingItemsOnce(m.id).map { listOf(m.number, m.date, it.title, it.particulars, it.responsible, it.dueDate, if (it.done) "yes" else "no") } }))
            put("milestones.csv", csv(listOf("name", "planned_date", "percent"), dao.milestonesOnce(pid).map { listOf(it.name, it.plannedDate, it.percent) }))
            val insRows = inspections.flatMap { i -> dao.itemsOnce(i.id).map { listOf(i.date, i.pack, i.inspector, it.text, it.result, it.note) } }
            put("inspections.csv", csv(listOf("date", "checklist", "inspector", "item", "result", "note"), insRows))
            put("photos.csv", csv(listOf("file", "attached_to", "taken_at", "time_zone", "lat", "lng", "accuracy_m", "sha256_original", "caption", "source"),
                photos.map { listOf("photos/" + File(it.path).name, "${it.ownerType} ${it.ownerId}", if (it.takenAt > 0) DateUtil.stamp(it.takenAt, it.tzId) else "", it.tzId, it.lat, it.lng, it.accuracyM, it.sha256, it.caption,
                    if (it.source == "gallery_manual") "gallery, date typed by hand" else it.source) }))
            for (p in photos) {
                val f = File(p.path)
                if (f.exists()) { z.putNextEntry(ZipEntry("photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
        }
        return out
    }
}
