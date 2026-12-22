package com.example.sitelog.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

object PhotoTools {
    const val MAX_SIDE = 2000

    /** Where the camera writes the untouched original. */
    fun newOriginalFile(ctx: Context): File = File(File(ctx.filesDir, "photos_orig").apply { mkdirs() }, "IMG_${System.currentTimeMillis()}.jpg")
    fun stampedFileFor(ctx: Context, original: File): File = File(File(ctx.filesDir, "photos").apply { mkdirs() }, original.name)

    fun stampText(takenAt: Long, tzId: String, loc: Location?): String {
        val g = if (loc != null) String.format(Locale.US, "%.5f, %.5f", loc.latitude, loc.longitude) + (if (loc.hasAccuracy()) String.format(Locale.US, " (+/-%.0f m)", loc.accuracy) else "") else "GPS n/a"
        return "${DateUtil.stamp(takenAt, tzId)}  |  $g"
    }

    /** Largest power-of-two sample size that keeps the longest side at or above [target]. */
    fun sampleSize(w: Int, h: Int, target: Int): Int { var s = 1; while (maxOf(w, h) / (s * 2) >= target) s *= 2; return s }

    /**
     * Reads [original] (never modified), rotates by EXIF, scales to at most [MAX_SIDE] px, burns the stamp bar
     * and writes a JPEG to [dest]. Decodes at reduced size so a 50 MP photo never needs a full-size bitmap.
     * Date, GPS and camera EXIF tags are copied to the new file.
     */
    fun createStamped(original: File, dest: File, text: String) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(original.path, bounds)
        require(bounds.outWidth > 0) { "Not a readable image" }
        val raw = BitmapFactory.decodeFile(original.path, BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_SIDE) }) ?: error("Could not decode photo")
        val deg = when (ExifInterface(original.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
        }
        val m = Matrix().apply { postRotate(deg); val sc = MAX_SIDE.toFloat() / maxOf(raw.width, raw.height); if (sc < 1f) postScale(sc, sc) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (rotated !== raw) raw.recycle()
        val bmp = if (rotated.isMutable) rotated else rotated.copy(Bitmap.Config.ARGB_8888, true).also { rotated.recycle() }
        try {
            val c = Canvas(bmp)
            val size = bmp.width / 38f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size }
            c.drawRect(0f, bmp.height - size * 2f, bmp.width.toFloat(), bmp.height.toFloat(), Paint().apply { color = Color.argb(160, 0, 0, 0) })
            c.drawText(text, size * 0.6f, bmp.height - size * 0.6f, paint)
            val tmp = File(dest.parentFile, dest.name + ".tmp")
            tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            copyExif(original, tmp)
            if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }
        } finally { bmp.recycle() }
    }

    private val EXIF_TAGS = listOf(
        ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE,
    )

    private fun copyExif(from: File, to: File) {
        runCatching {
            val src = ExifInterface(from.path); val dst = ExifInterface(to.path)
            EXIF_TAGS.forEach { t -> src.getAttribute(t)?.let { dst.setAttribute(t, it) } }
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString()) // pixels were already rotated
            dst.saveAttributes()
        }
    }

    /** Writes the GPS fix into the ORIGINAL's EXIF if the camera did not (original bytes change, so hash after this). */
    fun writeGpsExif(file: File, loc: Location?, takenAt: Long) {
        runCatching {
            val e = ExifInterface(file.path)
            if (loc != null && e.getAttribute(ExifInterface.TAG_GPS_LATITUDE) == null) e.setGpsInfo(loc)
            if (e.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) == null) e.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(java.util.Date(takenAt)))
            e.saveAttributes()
        }
    }

    fun currentTzId(): String = TimeZone.getDefault().id

    /**
     * Copies a picked gallery image into app storage and stamps it honestly: date and GPS come only from the file's own
     * EXIF data (Android's photo picker may remove location). Returns null if the file cannot be read as an image.
     */
    fun importGallery(ctx: Context, uri: android.net.Uri, projectId: Long, ownerType: String, ownerId: Long): Photo? {
        val orig = File(File(ctx.filesDir, "photos_orig").apply { mkdirs() }, "IMP_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")
        var stamped: File? = null
        return runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { i -> orig.outputStream().use { i.copyTo(it) } }
            val exif = ExifInterface(orig.path)
            val tz = currentTzId()
            val taken = PhotoStamp.parseExifDate(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL), tz)
            val ll = exif.latLong
            val hash = BackupFormat.sha256(orig)
            val dest = stampedFileFor(ctx, orig).also { stamped = it }
            createStamped(orig, dest, PhotoStamp.imported(taken, ll?.get(0), ll?.get(1), false, tz))
            Photo(projectId = projectId, ownerType = ownerType, ownerId = ownerId, path = dest.path, takenAt = taken,
                lat = ll?.get(0), lng = ll?.get(1), tzId = tz, sha256 = hash, origPath = orig.path, source = "gallery")
        }.getOrElse { orig.delete(); stamped?.delete(); null }
    }

    /** Re-stamps an imported photo with a date the user typed. Returns the photo unchanged if it cannot be done. */
    fun setTypedDate(p: Photo, date: String): Photo {
        val tz = p.tzId.ifBlank { currentTzId() }
        val taken = PhotoStamp.parseTypedDate(date, tz)
        val orig = File(p.origPath)
        if (p.source == "camera" || taken == 0L || !orig.exists()) return p
        val ok = runCatching { createStamped(orig, File(p.path), PhotoStamp.imported(taken, p.lat, p.lng, true, tz)) }.isSuccess
        return if (ok) p.copy(takenAt = taken, tzId = tz, source = "gallery_manual") else p
    }

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(ctx: Context): Location? {
        val granted = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == 0 ||
            ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) == 0
        if (!granted) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = lm.getProviders(true)
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 120_000) return last
        if (Build.VERSION.SDK_INT >= 30) {
            val p = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { it in providers }
            if (p != null) {
                val fresh = withTimeoutOrNull(4000) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val cs = android.os.CancellationSignal()
                        cont.invokeOnCancellation { cs.cancel() }
                        lm.getCurrentLocation(p, cs, ContextCompat.getMainExecutor(ctx)) { if (cont.isActive) cont.resume(it) }
                    }
                }
                if (fresh != null) return fresh
            }
        }
        return last
    }
}
