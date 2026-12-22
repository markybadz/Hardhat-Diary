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
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume

object PhotoTools {
    fun newPhotoFile(ctx: Context): File {
        val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
        return File(dir, "IMG_${System.currentTimeMillis()}.jpg")
    }

    fun stampText(takenAt: Long, loc: Location?): String {
        val t = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(takenAt))
        val g = if (loc != null) String.format(Locale.US, "%.5f, %.5f", loc.latitude, loc.longitude) else "GPS n/a"
        return "$t  |  $g"
    }

    /** Rotates per EXIF, downsizes to <= 2000px, burns a date/GPS bar on the bottom, overwrites file. */
    fun stampInPlace(file: File, text: String) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3000) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        val deg = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val m = Matrix().apply {
            postRotate(deg)
            val s = 2000f / maxOf(raw.width, raw.height)
            if (s < 1f) postScale(s, s)
        }
        val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(bmp)
        val size = bmp.width / 38f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size }
        val bar = Paint().apply { color = Color.argb(160, 0, 0, 0) }
        c.drawRect(0f, bmp.height - size * 2f, bmp.width.toFloat(), bmp.height.toFloat(), bar)
        c.drawText(text, size * 0.6f, bmp.height - size * 0.6f, paint)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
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
