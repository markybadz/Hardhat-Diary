package com.example.sitelog

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sitelog.data.*
import com.example.sitelog.pdf.MinutesPdf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The minutes PDF, with a photo, built by Android's own PdfDocument and read back with PdfRenderer. */
@RunWith(AndroidJUnit4::class)
class PdfDeviceTest {
    @Test fun minutesWithPhotoProduceAReadablePdf() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ctx, SiteDb::class.java).build()
        try {
            val dao = db.dao(); val store = SiteStore(db)
            val pid = dao.insert(Project(name = "DEMO DATA - Test site"))
            val id = store.newMeeting(pid, "2027-01-12")
            dao.update(dao.meeting(id)!!.copy(attendees = "Demo Co: Ana Sample*, Ben Example", preparedBy = "Ana Sample"))
            val picture = File(ctx.filesDir, "photos").apply { mkdirs() }.resolve("pdf_test_${System.nanoTime()}.jpg")
            val bmp = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
            picture.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            dao.insert(Photo(projectId = pid, ownerType = "mom", ownerId = dao.meetingItemsOnce(id).first().id, path = picture.path, takenAt = 1, caption = "DEMO"))
            val pdf = MinutesPdf.build(ctx, dao, id)
            PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
                assertTrue(r.pageCount >= 1)
                r.openPage(0).use { assertEquals(612, it.width); assertEquals(792, it.height) }
            }
        } finally { db.close() }
    }
}
