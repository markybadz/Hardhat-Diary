package com.example.sitelog.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class BackupException(message: String) : Exception(message)

/**
 * Backup ZIP layout (formatVersion 1):
 *   manifest.json   what is inside, with SHA-256 and size of every other file
 *   data.json       all records of ONE project
 *   photos/<name>   the stamped photo files
 *   audio/<name>    voice recordings
 * Pure Kotlin + org.json so it can be unit-tested on the JVM.
 */
object BackupFormat {
    const val FORMAT = "hardhat-diary-backup"
    const val FORMAT_VERSION = 1
    const val MAX_ENTRIES = 20_000
    const val MAX_TOTAL_BYTES = 8L * 1024 * 1024 * 1024

    data class FileEntry(val path: String, val size: Long, val sha256: String)
    data class Manifest(val appVersion: String, val dbSchemaVersion: Int, val createdAt: Long, val projectName: String, val counts: Map<String, Int>, val files: List<FileEntry>)
    class Validated(val manifest: Manifest, val data: JSONObject)

    fun sha256(file: File): String = file.inputStream().use { sha256(it) }
    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    fun sha256(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(64 * 1024)
        while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun counts(data: JSONObject): Map<String, Int> =
        listOf("diary", "issues", "pm", "milestones", "inspections", "photos").associateWith { data.optJSONArray(it)?.length() ?: 0 } +
            // Only counted when present, so backups made before the RACI matrix existed still validate.
            (data.optJSONArray("raci")?.let { mapOf("raci" to it.length()) } ?: emptyMap()) +
            (data.optJSONArray("meetings")?.let { mapOf("meetings" to it.length()) } ?: emptyMap()) +
            (data.optJSONArray("recordings")?.let { mapOf("recordings" to it.length()) } ?: emptyMap())

    fun write(out: OutputStream, data: JSONObject, photos: List<File>, appVersion: String, dbSchemaVersion: Int, now: Long = System.currentTimeMillis(), audio: List<File> = emptyList()) {
        val dataBytes = data.toString().toByteArray(Charsets.UTF_8)
        val existing = photos.filter { it.exists() }.distinctBy { it.name }.map { "photos/" + it.name to it } +
            audio.filter { it.exists() }.distinctBy { it.name }.map { "audio/" + it.name to it }
        val entries = listOf(FileEntry("data.json", dataBytes.size.toLong(), sha256(dataBytes))) +
            existing.map { (path, f) -> FileEntry(path, f.length(), sha256(f)) }
        val manifest = JSONObject().put("format", FORMAT).put("formatVersion", FORMAT_VERSION).put("appVersion", appVersion)
            .put("dbSchemaVersion", dbSchemaVersion).put("createdAt", now)
            .put("projectName", data.optJSONObject("project")?.optString("name") ?: "")
            .put("counts", JSONObject(counts(data)))
            .put("files", JSONArray(entries.map { JSONObject().put("path", it.path).put("size", it.size).put("sha256", it.sha256) }))
        ZipOutputStream(out.buffered()).use { z ->
            z.putNextEntry(ZipEntry("manifest.json")); z.write(manifest.toString(2).toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("data.json")); z.write(dataBytes); z.closeEntry()
            existing.forEach { (path, f) -> z.putNextEntry(ZipEntry(path)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
    }

    private fun safeName(path: String): Boolean =
        path.isNotBlank() && !path.startsWith("/") && !path.contains("..") && !path.contains("\\") && (path == "data.json" || listOf("photos/", "audio/").any { path.startsWith(it) && path.length > it.length && !path.substring(it.length).contains("/") })

    /** Checks the whole archive without touching any app data. Throws [BackupException] with a readable reason. */
    fun validate(zipFile: File, supportedSchema: Int): Validated {
        val zip = try { ZipFile(zipFile) } catch (e: Exception) { throw BackupException("This is not a valid ZIP file, or it is damaged.") }
        zip.use { z ->
            if (z.size() > MAX_ENTRIES) throw BackupException("The ZIP has too many files.")
            val mEntry = z.getEntry("manifest.json") ?: throw BackupException("manifest.json is missing. This is not a Hardhat Diary backup, or it was made by an older version that cannot be restored.")
            val mj = try { JSONObject(z.getInputStream(mEntry).use { it.readBytes().toString(Charsets.UTF_8) }) } catch (e: Exception) { throw BackupException("manifest.json is damaged.") }
            if (mj.optString("format") != FORMAT) throw BackupException("This ZIP is not a Hardhat Diary backup.")
            val fv = mj.optInt("formatVersion", -1)
            if (fv < 1 || fv > FORMAT_VERSION) throw BackupException("This backup uses a newer format (v$fv). Update the app to restore it.")
            val schema = mj.optInt("dbSchemaVersion", -1)
            if (schema < 1 || schema > supportedSchema) throw BackupException("This backup was made by a newer app version (database v$schema). Update the app to restore it.")
            val arr = mj.optJSONArray("files") ?: throw BackupException("manifest.json lists no files.")
            val files = (0 until arr.length()).map { val o = arr.getJSONObject(it); FileEntry(o.optString("path"), o.optLong("size", -1), o.optString("sha256")) }
            if (files.sumOf { it.size } > MAX_TOTAL_BYTES) throw BackupException("The backup is larger than the supported limit.")
            val listed = files.map { it.path }.toSet()
            if (listed.size != files.size) throw BackupException("manifest.json lists a file twice.")
            if ("data.json" !in listed) throw BackupException("data.json is not listed in the manifest.")
            for (f in files) {
                if (!safeName(f.path)) throw BackupException("Unsafe file name in the backup: ${f.path}")
                val e = z.getEntry(f.path) ?: throw BackupException("File missing from the backup: ${f.path}. The backup is incomplete.")
                val digest = MessageDigest.getInstance("SHA-256"); var n = 0L; val buf = ByteArray(64 * 1024)
                try { z.getInputStream(e).use { s -> while (true) { val r = s.read(buf); if (r < 0) break; digest.update(buf, 0, r); n += r } } }
                catch (io: java.io.IOException) { throw BackupException("File ${f.path} cannot be read. The backup is corrupted.") }
                if (n != f.size) throw BackupException("File size does not match for ${f.path}. The backup is damaged.")
                if (digest.digest().joinToString("") { "%02x".format(it) } != f.sha256.lowercase()) throw BackupException("Checksum mismatch for ${f.path}. The backup is corrupted or was modified.")
            }
            val extra = z.entries().asSequence().map { it.name }.filter { it != "manifest.json" && it !in listed && !it.endsWith("/") }.toList()
            if (extra.isNotEmpty()) throw BackupException("The ZIP contains files that are not in the manifest (${extra.first()}).")
            val data = try { JSONObject(z.getInputStream(z.getEntry("data.json")).use { it.readBytes().toString(Charsets.UTF_8) }) } catch (e: Exception) { throw BackupException("data.json is damaged.") }
            val counts = JSONObject(mj.optJSONObject("counts")?.toString() ?: "{}")
            val actual = counts(data)
            for ((k, v) in actual) if (counts.optInt(k, -1) != v) throw BackupException("Record count for $k does not match the manifest.")
            for (k in listOf("project", "diary", "issues", "pm", "milestones", "inspections", "photos")) if (!data.has(k)) throw BackupException("data.json is missing '$k'.")
            val manifest = Manifest(mj.optString("appVersion"), schema, mj.optLong("createdAt"), mj.optString("projectName"), actual, files)
            // Every photo record must point at a file that is in the archive.
            val photoFiles = data.getJSONArray("photos")
            for (i in 0 until photoFiles.length()) { val name = photoFiles.getJSONObject(i).optString("file"); if ("photos/$name" !in listed) throw BackupException("A photo record points to a missing file: $name") }
            data.optJSONArray("recordings")?.let { r ->
                for (i in 0 until r.length()) { val name = r.getJSONObject(i).optString("file"); if ("audio/$name" !in listed) throw BackupException("A recording points to a missing file: $name") }
            }
            return Validated(manifest, data)
        }
    }
}
