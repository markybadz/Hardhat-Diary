package com.example.sitelog

import android.content.Context
import android.graphics.*
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sitelog.data.*
import com.example.sitelog.pdf.ReportBuilder
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

/**
 * Builds the app's real PDF report from DEMO data with N synthetic photos and records time, memory and file size.
 * Run: ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.sitelog.ReportStressTest#build -Pandroid.testInstrumentationRunnerArguments.photos=100
 * Output PDF: /sdcard/Android/data/com.hardhatdiary.app/files/demo_report_<N>.pdf
 * The photos are generated (gradient + texture + noise), not real site photos, so size results are indicative only.
 */
@RunWith(AndroidJUnit4::class)
class ReportStressTest {
    private fun fakePhoto(file: File, w: Int, h: Int, seed: Int) {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val r = Random(seed)
        c.drawColor(Color.rgb(120 + seed % 60, 150, 190)) // sky
        c.drawRect(0f, h * 0.6f, w.toFloat(), h.toFloat(), Paint().apply { color = Color.rgb(110, 100, 85) }) // ground
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(60) { p.color = Color.rgb(r.nextInt(60, 220), r.nextInt(60, 220), r.nextInt(60, 220)); c.drawRect(r.nextInt(w).toFloat(), r.nextInt(h / 3, h).toFloat(), r.nextInt(w).toFloat(), r.nextInt(h).toFloat(), p) }
        // photo-like grain
        val px = IntArray(w * 8)
        for (y in 0 until h step 8) { bmp.getPixels(px, 0, w, 0, y, w, 8); for (i in px.indices) { val n = r.nextInt(-12, 13); val v = px[i]; px[i] = Color.rgb((Color.red(v) + n).coerceIn(0, 255), (Color.green(v) + n).coerceIn(0, 255), (Color.blue(v) + n).coerceIn(0, 255)) }; bmp.setPixels(px, 0, w, 0, y, w, 8) }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
    }

    @Test fun build() = runBlocking {
        val ctx: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val n = InstrumentationRegistry.getArguments().getString("photos")?.toIntOrNull() ?: 12
        val db = Room.inMemoryDatabaseBuilder(ctx, SiteDb::class.java).build(); val store = SiteStore(db); val dao = db.dao()
        val pid = dao.insert(Project(name = "DEMO DATA - Riverside Tower, Block A", location = "Quezon City, Metro Manila", client = "Demo Developer Corp.", units = "Metric"))
        // Real pipeline for the first photo: 4000x3000 "camera original" -> stamped copy
        val orig = PhotoTools.newOriginalFile(ctx); fakePhoto(orig, 4000, 3000, 1)
        val t0 = SystemClock.elapsedRealtime()
        val stamped = PhotoTools.stampedFileFor(ctx, orig)
        PhotoTools.createStamped(orig, stamped, PhotoTools.stampText(1_797_874_200_000L, "Asia/Manila", null))
        Log.i("REPORT_STRESS", "createStamped 4000x3000 took ${SystemClock.elapsedRealtime() - t0} ms; stamped=${stamped.length()} B original=${orig.length()} B")
        val dir = File(ctx.filesDir, "photos"); dir.mkdirs()
        val hash = BackupFormat.sha256(orig)
        val days = 6
        for (d in 0 until days) {
            val e = dao.insert(DiaryEntry(projectId = pid, date = "2026-12-${16 + d}", weather = listOf("Sunny", "Cloudy", "Light rain")[d % 3], manpower = 18 + d, equipment = "1 tower crane, 2 excavators, 1 concrete pump",
                workDone = "Level ${d + 3} slab formwork and rebar installation. Pour for grid A-D completed. Curing and daily slump tests recorded; all within specification.", notes = "Delay of 2 hours due to rain. Consultant instructed to hold pour on grid E until inspection."))
            val per = n / days + if (d < n % days) 1 else 0
            repeat(per) { k ->
                val f = File(dir, "demo_${d}_$k.jpg"); stamped.copyTo(f, overwrite = true)
                dao.insert(Photo(projectId = pid, ownerType = "entry", ownerId = e, path = f.path, caption = "Grid ${'A' + k % 6}, level ${d + 3}", takenAt = 1_797_874_200_000L + k * 60_000L, lat = 14.676 + k * 1e-5, lng = 121.0437, tzId = "Asia/Manila", accuracyM = 8.0, sha256 = hash))
            }
        }
        val i = store.newInspection(pid, Packs.names[0], "2026-12-21"); dao.update(dao.inspection(i)!!.copy(inspector = "A. Reyes"))
        dao.itemsOnce(i).forEachIndexed { k, it -> dao.updateItem(it.copy(result = if (k == 3) "Non-compliant" else "Compliant", note = if (k == 3) "Scaffold tag expired on level 4" else "")) }
        repeat(5) { k -> dao.insert(Issue(projectId = pid, title = "Punch item ${k + 1}: touch-up paint corridor $k", description = "Visible roller marks. Repaint before handover.", priority = listOf("Low", "Medium", "High")[k % 3], dueDate = "2026-12-${10 + k}", responsible = "Painting subcontractor")) }
        // DEMO root cause analysis, RACI matrix and inspection photos (one camera, one imported without a date).
        val bad = dao.insert(Issue(projectId = pid, title = "Honeycombing on column C4", location = "Level 3, grid C-4", priority = "High", responsible = "Concrete subcontractor", dueDate = "2026-12-28",
            description = "Voids visible after stripping the formwork.",
            whys = RootCause.encodeWhys(listOf("Concrete did not fill around the bars", "Vibration was too short", "Only one vibrator was working", "The spare was not checked before the pour", "No pre-pour equipment check")),
            rootCause = "No pre-pour equipment check in the pour procedure", correctiveAction = "Add equipment check to the pour checklist; repair C4 to the engineer's method",
            fishbone = RootCause.encodeFishbone(mapOf("People" to listOf("New vibrator operator", "No briefing"), "Method" to listOf("Lift too deep"), "Materials" to listOf("Slump below target"), "Equipment" to listOf("Spare vibrator broken"), "Environment" to listOf("Night pour, poor light")))))
        dao.update(dao.project(pid)!!.copy(raciRoles = Raci.rolesCsv(Raci.starterRoles)))
        Raci.starterRows.forEachIndexed { k, (act, cells) -> dao.insert(RaciRow(projectId = pid, activity = act, cells = cells, sort = k)) }
        listOf("camera" to 1_797_874_200_000L, "gallery" to 0L).forEachIndexed { k, (src, at) ->
            val f = File(dir, "demo_insp_$k.jpg"); stamped.copyTo(f, overwrite = true)
            dao.insert(Photo(projectId = pid, ownerType = "inspection", ownerId = i, path = f.path, takenAt = at, tzId = "Asia/Manila", source = src, caption = "DEMO scaffold tag, level ${k + 3}"))
        }
        val f = File(dir, "demo_issue.jpg"); stamped.copyTo(f, overwrite = true)
        dao.insert(Photo(projectId = pid, ownerType = "issue", ownerId = bad, path = f.path, takenAt = 1_797_874_200_000L, tzId = "Asia/Manila", caption = "DEMO column C4"))
        repeat(4) { store.newPm(pid, "RFI") }; repeat(4) { store.newPm(pid, "RISK") }; repeat(3) { store.newPm(pid, "CHANGE") }
        dao.pmAll(pid).forEach { dao.update(it.copy(title = "${PmKinds.titles[it.kind]} item ${it.number}: clarification of structural detail at grid ${it.number}", status = PmKinds.statuses(it.kind).first(), owner = "Structural engineer", dueDate = "2026-12-30", probability = 3 + it.number % 3, impact = 4)) }
        listOf("Foundations" to 100, "Structure" to 55, "MEP rough-in" to 20).forEach { (nm, pc) -> dao.insert(Milestone(projectId = pid, name = nm, plannedDate = "2027-01-15", percent = pc)) }

        // measure memory while the real report builder runs
        var peakJava = 0L; var running = true
        val sampler = Thread { while (running) { val rt = Runtime.getRuntime(); peakJava = maxOf(peakJava, rt.totalMemory() - rt.freeMemory()); Thread.sleep(50) } }.also { it.start() }
        val t1 = SystemClock.elapsedRealtime()
        val pdf = ReportBuilder(ctx, dao).build(pid, weekly = false)
        val ms = SystemClock.elapsedRealtime() - t1
        running = false; sampler.join()
        val outDir = ctx.getExternalFilesDir(null)!!; val out = File(outDir, "demo_report_$n.pdf"); pdf.copyTo(out, overwrite = true)
        Log.i("REPORT_STRESS", "photos=$n pdf=${pdf.length()} B (${pdf.length() / 1048576.0} MB) build=${ms} ms peakJavaHeap=${peakJava / 1048576} MB nativeHeap=${Debug.getNativeHeapAllocatedSize() / 1048576} MB heapLimit=${Runtime.getRuntime().maxMemory() / 1048576} MB")
        File(outDir, "stress_$n.txt").writeText("photos=$n\npdfBytes=${pdf.length()}\nbuildMs=$ms\npeakJavaHeapMB=${peakJava / 1048576}\nnativeHeapMB=${Debug.getNativeHeapAllocatedSize() / 1048576}\nheapLimitMB=${Runtime.getRuntime().maxMemory() / 1048576}\n")
        db.close()
    }
}
