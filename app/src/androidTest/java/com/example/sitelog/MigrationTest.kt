package com.example.sitelog

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sitelog.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SiteDb::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory())

    private fun count(db: SupportSQLiteDatabase, table: String): Int = db.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    /** A v0.1 pilot database with real-looking rows, including orphans the old schema allowed. */
    private fun seedV1(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT INTO projects (id,name,location,client,createdAt) VALUES (1,'Tower A','Manila','ACME',1)")
        db.execSQL("INSERT INTO diary (id,projectId,date,weather,manpower,workDone,notes,createdAt) VALUES (1,1,'2026-12-20','Rain',12,'Slab','Delay',1)")
        db.execSQL("INSERT INTO issues (id,projectId,title,description,location,priority,open,createdAt) VALUES (1,1,'Crack','','L3','High',1,1)")
        db.execSQL("INSERT INTO photos (id,projectId,ownerType,ownerId,path,caption,takenAt,lat,lng) VALUES (1,1,'entry',1,'/p/1.jpg','',1,14.5,-121.1)")
        // Orphans left behind by the old non-transactional delete:
        db.execSQL("INSERT INTO diary (id,projectId,date,weather,manpower,workDone,notes,createdAt) VALUES (2,99,'2026-12-20','',0,'','',1)")
        db.execSQL("INSERT INTO photos (id,projectId,ownerType,ownerId,path,caption,takenAt,lat,lng) VALUES (2,1,'entry',77,'/p/2.jpg','',1,NULL,NULL)")
        db.execSQL("INSERT INTO photos (id,projectId,ownerType,ownerId,path,caption,takenAt,lat,lng) VALUES (3,99,'issue',1,'/p/3.jpg','',1,NULL,NULL)")
    }

    @Test fun v1ToV4KeepsValidDataAndDropsOnlyOrphans() {
        helper.createDatabase("t1", 1).apply { seedV1(this); close() }
        val db = helper.runMigrationsAndValidate("t1", 4, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        assertEquals(1, count(db, "projects")); assertEquals(1, count(db, "diary")); assertEquals(1, count(db, "issues"))
        assertEquals(1, count(db, "photos")) // the two orphan photo rows are gone
        db.query("SELECT units FROM projects WHERE id=1").use { it.moveToFirst(); assertEquals("Metric", it.getString(0)) }
        db.query("SELECT dueDate, responsible FROM issues WHERE id=1").use { it.moveToFirst(); assertEquals("", it.getString(0)); assertEquals("", it.getString(1)) }
        db.query("SELECT lng FROM photos WHERE id=1").use { it.moveToFirst(); assertEquals(-121.1, it.getDouble(0), 0.0001) }
        db.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
    }

    @Test fun v2ToV3KeepsRegistersInspectionsAndMilestones() {
        helper.createDatabase("t2", 2).apply {
            execSQL("INSERT INTO projects (id,name,location,client,createdAt,units) VALUES (1,'P','','',1,'Imperial')")
            execSQL("INSERT INTO pm_items (id,projectId,kind,number,title,description,status,owner,dueDate,probability,impact,response,timeDays,costNote,createdAt) VALUES (1,1,'RISK',1,'Flood','','Open','',' ',4,5,'',0,'',1)")
            execSQL("INSERT INTO milestones (id,projectId,name,plannedDate,percent) VALUES (1,1,'Structure','2026-12-31',40)")
            execSQL("INSERT INTO inspections (id,projectId,pack,date,inspector,notes,createdAt) VALUES (1,1,'Quality / workmanship','2026-12-20','Ana','',1)")
            execSQL("INSERT INTO inspection_items (id,inspectionId,sort,text,result,note) VALUES (1,1,0,'Dimensions checked','Compliant','')")
            execSQL("INSERT INTO inspection_items (id,inspectionId,sort,text,result,note) VALUES (2,555,0,'Orphan item','Compliant','')")
            close()
        }
        val db = helper.runMigrationsAndValidate("t2", 4, true, MIGRATION_2_3, MIGRATION_3_4)
        assertEquals(1, count(db, "pm_items")); assertEquals(1, count(db, "milestones")); assertEquals(1, count(db, "inspections"))
        assertEquals(1, count(db, "inspection_items"))
        db.query("SELECT units FROM projects").use { it.moveToFirst(); assertEquals("Imperial", it.getString(0)) }
    }

    @Test fun fullChainToV5MatchesRoomAndKeepsIssues() {
        helper.createDatabase("t5", 1).apply { seedV1(this); close() }
        val db = helper.runMigrationsAndValidate("t5", 5, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
        db.query("SELECT title, rootCause FROM issues WHERE id=1").use { it.moveToFirst(); assertEquals("Crack", it.getString(0)); assertEquals("", it.getString(1)) }
        db.query("SELECT source FROM photos WHERE id=1").use { it.moveToFirst(); assertEquals("camera", it.getString(0)) }
    }

    @Test fun fullChainToV7MatchesRoom() {
        helper.createDatabase("t7", 1).apply { seedV1(this); close() }
        val db = helper.runMigrationsAndValidate("t7", 7, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
        assertEquals(1, count(db, "projects")); assertEquals(0, count(db, "recordings"))
    }
}
