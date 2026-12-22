package com.example.sitelog

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Runs the real migration SQL (extracted from Migrations.kt) on a plain SQLite engine and compares the result with the
 * schema Room exported for the target version. This checks the SQL and the data handling. It does NOT replace Room's own
 * MigrationTestHelper test (app/src/androidTest/.../MigrationTest.kt), which needs a device or emulator.
 */
class MigrationSqlTest {
    private val schemaDir = File("schemas/com.example.sitelog.data.SiteDb")
    private fun schema(v: Int) = JSONObject(File(schemaDir, "$v.json").readText()).getJSONObject("database").getJSONArray("entities")

    private fun createVersion(v: Int): Connection {
        val c = DriverManager.getConnection("jdbc:sqlite::memory:")
        c.createStatement().use { st ->
            val ents = schema(v)
            for (i in 0 until ents.length()) {
                val e = ents.getJSONObject(i); val t = e.getString("tableName")
                st.execute(e.getString("createSql").replace("\${TABLE_NAME}", t))
                val idx = e.getJSONArray("indices")
                for (j in 0 until idx.length()) st.execute(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", t))
            }
        }
        return c
    }

    private fun migrationSql(name: String): List<String> {
        val src = File("src/main/java/com/example/sitelog/data/Migrations.kt").readText()
        val start = src.indexOf("val $name")
        val end = src.indexOf("\nval ", start + 1).let { if (it < 0) src.length else it }
        return Regex("""db\.execSQL\("(.*)"\)""").findAll(src.substring(start, end)).map { it.groupValues[1] }.toList()
    }

    private fun Connection.rows(sql: String): List<List<Any?>> = createStatement().use { st ->
        st.executeQuery(sql).use { rs -> val n = rs.metaData.columnCount; buildList { while (rs.next()) add((1..n).map { rs.getObject(it) }) } }
    }

    private fun describe(c: Connection): Map<String, Any> {
        val out = sortedMapOf<String, Any>()
        for ((name) in c.rows("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")) {
            val cols = c.rows("PRAGMA table_info(`$name`)").map { listOf(it[1], it[2], it[3], it[5]) } // name,type,notnull,pk
            val fks = c.rows("PRAGMA foreign_key_list(`$name`)").map { listOf(it[2], it[3], it[4], it[6]) }.sortedBy { it.toString() } // table,from,to,on_delete
            val idx = c.rows("PRAGMA index_list(`$name`)").filter { !(it[1] as String).startsWith("sqlite_") }.map { i -> listOf(i[1], c.rows("PRAGMA index_info(`${i[1]}`)").map { it[2] }) }.sortedBy { it.toString() }
            out[name as String] = listOf(cols, fks, idx)
        }
        return out
    }

    private fun migrate(c: Connection, vararg names: String) {
        c.autoCommit = false
        names.forEach { n -> migrationSql(n).forEach { c.createStatement().use { st -> st.execute(it) } } }
        c.commit()
    }

    private fun seedV1(c: Connection) = c.createStatement().use { st ->
        st.execute("INSERT INTO projects VALUES (1,'Tower A','Manila','ACME',1)")
        st.execute("INSERT INTO diary VALUES (1,1,'2026-12-20','Rain',12,'Slab','Delay',1)")
        st.execute("INSERT INTO diary VALUES (2,99,'2026-12-20','',0,'','',1)")                    // orphan: no such project
        st.execute("INSERT INTO issues VALUES (1,1,'Crack','','L3','High',1,1)")
        st.execute("INSERT INTO photos VALUES (1,1,'entry',1,'/p/1.jpg','',1,14.5,-121.1)")
        st.execute("INSERT INTO photos VALUES (2,1,'entry',77,'/p/2.jpg','',1,NULL,NULL)")         // orphan: owner missing
        st.execute("INSERT INTO photos VALUES (3,99,'issue',1,'/p/3.jpg','',1,NULL,NULL)")         // orphan: project missing
    }

    @Test fun v1ToV3MatchesRoomSchemaAndKeepsData() {
        val c = createVersion(1); seedV1(c)
        migrate(c, "MIGRATION_1_2", "MIGRATION_2_3")
        assertEquals(describe(createVersion(3)), describe(c))
        assertEquals(listOf(listOf<Any?>(1)), c.rows("SELECT COUNT(*) FROM diary"))
        assertEquals(listOf(listOf<Any?>(1)), c.rows("SELECT COUNT(*) FROM photos"))
        assertEquals(listOf<Any?>("Metric"), c.rows("SELECT units FROM projects").first())
        assertEquals(listOf<Any?>(-121.1), c.rows("SELECT lng FROM photos WHERE id=1").first())
        assertTrue(c.rows("PRAGMA foreign_key_check").isEmpty())
    }

    @Test fun v2ToV3KeepsAllValidRowsInEveryTable() {
        val c = createVersion(2)
        c.createStatement().use { st ->
            st.execute("INSERT INTO projects VALUES (1,'P','','',1,'Imperial')")
            st.execute("INSERT INTO pm_items VALUES (1,1,'RISK',1,'Flood','','Open','','',4,5,'',0,'',1)")
            st.execute("INSERT INTO milestones VALUES (1,1,'Structure','2026-12-31',40)")
            st.execute("INSERT INTO inspections VALUES (1,1,'Quality / workmanship','2026-12-20','Ana','',1)")
            st.execute("INSERT INTO inspection_items VALUES (1,1,0,'Dimensions','Compliant','')")
            st.execute("INSERT INTO inspection_items VALUES (2,555,0,'Orphan','Compliant','')")
        }
        migrate(c, "MIGRATION_2_3")
        assertEquals(describe(createVersion(3)), describe(c))
        for (t in listOf("pm_items", "milestones", "inspections", "inspection_items")) assertEquals(t, listOf(listOf<Any?>(1)), c.rows("SELECT COUNT(*) FROM $t"))
        assertEquals(listOf<Any?>("Imperial"), c.rows("SELECT units FROM projects").first())
    }

    @Test fun v3ToV4AddsPhotoEvidenceColumnsWithoutLosingData() {
        val c = createVersion(3)
        c.createStatement().use { st ->
            st.execute("INSERT INTO projects VALUES (1,'P','','',1,'Metric')")
            st.execute("INSERT INTO diary VALUES (1,1,'2026-12-22','',0,'Slab','',1)")
            st.execute("INSERT INTO photos VALUES (1,1,'entry',1,'/p/1.jpg','cap',5,-12.5,121.0)")
        }
        migrate(c, "MIGRATION_3_4")
        assertEquals(describe(createVersion(4)), describe(c))
        assertEquals(listOf<Any?>("", null, "", "", "cap", -12.5), c.rows("SELECT tzId, accuracyM, sha256, origPath, caption, lat FROM photos").first())
        assertEquals(listOf<Any?>("", "Slab"), c.rows("SELECT equipment, workDone FROM diary").first())
    }

    @Test fun fullChainFromTheFirstPilotReachesV4() {
        val c = createVersion(1); seedV1(c)
        migrate(c, "MIGRATION_1_2", "MIGRATION_2_3", "MIGRATION_3_4")
        assertEquals(describe(createVersion(4)), describe(c))
        assertTrue(c.rows("PRAGMA foreign_key_check").isEmpty())
        assertEquals(listOf<Any?>(-121.1), c.rows("SELECT lng FROM photos WHERE id=1").first())
    }

    @Test fun v4ToV5AddsToolColumnsAndRaciWithoutLosingData() {
        val c = createVersion(4)
        c.createStatement().use { st ->
            st.execute("INSERT INTO projects (id,name,location,client,createdAt,units) VALUES (1,'P','','',1,'Metric')")
            st.execute("INSERT INTO issues (id,projectId,title,description,location,priority,open,createdAt,dueDate,responsible) VALUES (1,1,'Crack','d','L3','High',1,1,'','Ana')")
            st.execute("INSERT INTO photos (id,projectId,ownerType,ownerId,path,caption,takenAt,lat,lng,tzId,accuracyM,sha256,origPath) VALUES (1,1,'issue',1,'/p/1.jpg','cap',5,NULL,NULL,'',NULL,'','')")
        }
        migrate(c, "MIGRATION_4_5")
        assertEquals(describe(createVersion(5)), describe(c))
        assertEquals(listOf<Any?>("Crack", "Ana", "", "", "", ""), c.rows("SELECT title,responsible,whys,rootCause,correctiveAction,fishbone FROM issues").first())
        assertEquals(listOf<Any?>("cap", "camera"), c.rows("SELECT caption,source FROM photos").first())
        assertEquals(listOf<Any?>(""), c.rows("SELECT raciRoles FROM projects").first())
    }

    @Test fun fullChainFromTheFirstPilotReachesV5() {
        val c = createVersion(1); seedV1(c)
        migrate(c, "MIGRATION_1_2", "MIGRATION_2_3", "MIGRATION_3_4", "MIGRATION_4_5")
        assertEquals(describe(createVersion(5)), describe(c))
        assertTrue(c.rows("PRAGMA foreign_key_check").isEmpty())
    }

    @Test fun v5ToV6AddsMinutesTablesAndTheFullChainMatches() {
        val c = createVersion(5)
        c.createStatement().use { it.execute("INSERT INTO projects (id,name,location,client,createdAt,units,raciRoles) VALUES (1,'P','','',1,'Metric','')") }
        migrate(c, "MIGRATION_5_6")
        assertEquals(describe(createVersion(6)), describe(c))
        assertEquals(listOf(listOf<Any?>(1)), c.rows("SELECT COUNT(*) FROM projects"))
        val old = createVersion(1); seedV1(old)
        migrate(old, "MIGRATION_1_2", "MIGRATION_2_3", "MIGRATION_3_4", "MIGRATION_4_5", "MIGRATION_5_6")
        assertEquals(describe(createVersion(6)), describe(old))
        assertTrue(old.rows("PRAGMA foreign_key_check").isEmpty())
    }

    @Test fun cascadesAndForeignKeysBehaveAfterMigration() {
        val c = createVersion(1); seedV1(c); migrate(c, "MIGRATION_1_2", "MIGRATION_2_3")
        c.autoCommit = true // PRAGMA foreign_keys is a no-op inside an open transaction
        c.createStatement().use { st ->
            st.execute("PRAGMA foreign_keys=ON")
            assertThrowsSql { st.execute("INSERT INTO diary (projectId,date,weather,manpower,workDone,notes,createdAt) VALUES (404,'x','',0,'','',1)") }
            st.execute("DELETE FROM projects WHERE id=1")
        }
        for (t in listOf("diary", "issues", "photos")) assertEquals(t, listOf(listOf<Any?>(0)), c.rows("SELECT COUNT(*) FROM $t"))
    }

    @Test fun failedMigrationLeavesTheOldDatabaseIntact() {
        val c = createVersion(2)
        c.createStatement().use { it.execute("INSERT INTO projects VALUES (1,'P','','',1,'Metric')"); it.execute("INSERT INTO diary VALUES (1,1,'d','',0,'','',1)") }
        c.autoCommit = false
        try {
            c.createStatement().use { st ->
                migrationSql("MIGRATION_2_3").take(6).forEach { st.execute(it) }
                st.execute("THIS IS NOT SQL")
            }
            fail("expected failure")
        } catch (_: java.sql.SQLException) { c.rollback() }
        c.autoCommit = true
        assertEquals(listOf(listOf<Any?>(1)), c.rows("SELECT COUNT(*) FROM diary"))
        assertEquals(describe(createVersion(2)), describe(c))
    }

    private fun assertThrowsSql(f: () -> Unit) { try { f(); fail("expected SQL error") } catch (_: java.sql.SQLException) {} }

    @Test fun v6ToV7AddsRecordingsAndMatches() {
        val c = createVersion(6)
        migrate(c, "MIGRATION_6_7")
        assertEquals(describe(createVersion(7)), describe(c))
    }
}
