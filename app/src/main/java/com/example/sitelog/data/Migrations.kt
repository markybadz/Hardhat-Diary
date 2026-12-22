package com.example.sitelog.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 1 -> 2 keeps all pilot data: adds columns to projects/issues and four new tables. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `projects` ADD COLUMN `units` TEXT NOT NULL DEFAULT 'Metric'")
        db.execSQL("ALTER TABLE `issues` ADD COLUMN `dueDate` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `issues` ADD COLUMN `responsible` TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS `pm_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `number` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `status` TEXT NOT NULL, `owner` TEXT NOT NULL, `dueDate` TEXT NOT NULL, `probability` INTEGER NOT NULL, `impact` INTEGER NOT NULL, `response` TEXT NOT NULL, `timeDays` INTEGER NOT NULL, `costNote` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pm_items_projectId_kind` ON `pm_items` (`projectId`, `kind`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `name` TEXT NOT NULL, `plannedDate` TEXT NOT NULL, `percent` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_milestones_projectId` ON `milestones` (`projectId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `inspections` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `pack` TEXT NOT NULL, `date` TEXT NOT NULL, `inspector` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_inspections_projectId` ON `inspections` (`projectId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `inspection_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `inspectionId` INTEGER NOT NULL, `sort` INTEGER NOT NULL, `text` TEXT NOT NULL, `result` TEXT NOT NULL, `note` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_inspection_items_inspectionId` ON `inspection_items` (`inspectionId`)")
    }
}

/**
 * 2 -> 3 adds foreign keys with cascading deletes. SQLite cannot add a foreign key to an existing table, so
 * each child table is rebuilt: create new, copy only rows that still have a valid parent (orphans are dropped),
 * drop old, rename. Runs inside Room's migration transaction, so a failure leaves the v2 database untouched.
 * Generated from the exported schema app/schemas/.../3.json.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `diary_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `date` TEXT NOT NULL, `weather` TEXT NOT NULL, `manpower` INTEGER NOT NULL, `workDone` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("INSERT INTO `diary_new` (id,projectId,date,weather,manpower,workDone,notes,createdAt) SELECT id,projectId,date,weather,manpower,workDone,notes,createdAt FROM `diary` WHERE projectId IN (SELECT id FROM projects)")
        db.execSQL("DROP TABLE `diary`")
        db.execSQL("ALTER TABLE `diary_new` RENAME TO `diary`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_diary_projectId` ON `diary` (`projectId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `issues_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `location` TEXT NOT NULL, `priority` TEXT NOT NULL, `open` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `dueDate` TEXT NOT NULL DEFAULT '', `responsible` TEXT NOT NULL DEFAULT '', FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("INSERT INTO `issues_new` (id,projectId,title,description,location,priority,open,createdAt,dueDate,responsible) SELECT id,projectId,title,description,location,priority,open,createdAt,dueDate,responsible FROM `issues` WHERE projectId IN (SELECT id FROM projects)")
        db.execSQL("DROP TABLE `issues`")
        db.execSQL("ALTER TABLE `issues_new` RENAME TO `issues`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_issues_projectId` ON `issues` (`projectId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `pm_items_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `number` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `status` TEXT NOT NULL, `owner` TEXT NOT NULL, `dueDate` TEXT NOT NULL, `probability` INTEGER NOT NULL, `impact` INTEGER NOT NULL, `response` TEXT NOT NULL, `timeDays` INTEGER NOT NULL, `costNote` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("INSERT INTO `pm_items_new` (id,projectId,kind,number,title,description,status,owner,dueDate,probability,impact,response,timeDays,costNote,createdAt) SELECT id,projectId,kind,number,title,description,status,owner,dueDate,probability,impact,response,timeDays,costNote,createdAt FROM `pm_items` WHERE projectId IN (SELECT id FROM projects)")
        db.execSQL("DROP TABLE `pm_items`")
        db.execSQL("ALTER TABLE `pm_items_new` RENAME TO `pm_items`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pm_items_projectId_kind` ON `pm_items` (`projectId`, `kind`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `milestones_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `name` TEXT NOT NULL, `plannedDate` TEXT NOT NULL, `percent` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("INSERT INTO `milestones_new` (id,projectId,name,plannedDate,percent) SELECT id,projectId,name,plannedDate,percent FROM `milestones` WHERE projectId IN (SELECT id FROM projects)")
        db.execSQL("DROP TABLE `milestones`")
        db.execSQL("ALTER TABLE `milestones_new` RENAME TO `milestones`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_milestones_projectId` ON `milestones` (`projectId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `inspections_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `pack` TEXT NOT NULL, `date` TEXT NOT NULL, `inspector` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("INSERT INTO `inspections_new` (id,projectId,pack,date,inspector,notes,createdAt) SELECT id,projectId,pack,date,inspector,notes,createdAt FROM `inspections` WHERE projectId IN (SELECT id FROM projects)")
        db.execSQL("DROP TABLE `inspections`")
        db.execSQL("ALTER TABLE `inspections_new` RENAME TO `inspections`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_inspections_projectId` ON `inspections` (`projectId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `inspection_items_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `inspectionId` INTEGER NOT NULL, `sort` INTEGER NOT NULL, `text` TEXT NOT NULL, `result` TEXT NOT NULL, `note` TEXT NOT NULL, FOREIGN KEY(`inspectionId`) REFERENCES `inspections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("INSERT INTO `inspection_items_new` (id,inspectionId,sort,text,result,note) SELECT id,inspectionId,sort,text,result,note FROM `inspection_items` WHERE inspectionId IN (SELECT id FROM inspections)")
        db.execSQL("DROP TABLE `inspection_items`")
        db.execSQL("ALTER TABLE `inspection_items_new` RENAME TO `inspection_items`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_inspection_items_inspectionId` ON `inspection_items` (`inspectionId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `photos_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `ownerType` TEXT NOT NULL, `ownerId` INTEGER NOT NULL, `path` TEXT NOT NULL, `caption` TEXT NOT NULL, `takenAt` INTEGER NOT NULL, `lat` REAL, `lng` REAL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("INSERT INTO `photos_new` (id,projectId,ownerType,ownerId,path,caption,takenAt,lat,lng) SELECT id,projectId,ownerType,ownerId,path,caption,takenAt,lat,lng FROM `photos` WHERE projectId IN (SELECT id FROM projects) AND ((ownerType = 'entry' AND ownerId IN (SELECT id FROM diary)) OR (ownerType = 'issue' AND ownerId IN (SELECT id FROM issues)) OR (ownerType = 'inspection' AND ownerId IN (SELECT id FROM inspections)))")
        db.execSQL("DROP TABLE `photos`")
        db.execSQL("ALTER TABLE `photos_new` RENAME TO `photos`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_projectId` ON `photos` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_ownerType_ownerId` ON `photos` (`ownerType`, `ownerId`)")
    }
}

/** 3 -> 4: photo evidence metadata (time zone, GPS accuracy, SHA-256, original file) and equipment on diary entries. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `diary` ADD COLUMN `equipment` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `photos` ADD COLUMN `tzId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `photos` ADD COLUMN `accuracyM` REAL")
        db.execSQL("ALTER TABLE `photos` ADD COLUMN `sha256` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `photos` ADD COLUMN `origPath` TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE issues ADD COLUMN whys TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE issues ADD COLUMN rootCause TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE issues ADD COLUMN correctiveAction TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE issues ADD COLUMN fishbone TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE projects ADD COLUMN raciRoles TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE photos ADD COLUMN source TEXT NOT NULL DEFAULT 'camera'")
        db.execSQL("CREATE TABLE IF NOT EXISTS `raci_rows` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `activity` TEXT NOT NULL, `cells` TEXT NOT NULL DEFAULT '', `sort` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_raci_rows_projectId` ON `raci_rows` (`projectId`)")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `meetings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `committee` TEXT NOT NULL, `title` TEXT NOT NULL, `number` TEXT NOT NULL, `subject` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `venue` TEXT NOT NULL, `materials` TEXT NOT NULL, `attendees` TEXT NOT NULL, `preparedBy` TEXT NOT NULL, `reviewedBy` TEXT NOT NULL, `approvedBy` TEXT NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_meetings_projectId` ON `meetings` (`projectId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `meeting_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `meetingId` INTEGER NOT NULL, `sort` INTEGER NOT NULL, `sub` INTEGER NOT NULL, `title` TEXT NOT NULL, `particulars` TEXT NOT NULL, `responsible` TEXT NOT NULL, `dueDate` TEXT NOT NULL, `done` INTEGER NOT NULL, FOREIGN KEY(`meetingId`) REFERENCES `meetings`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_items_meetingId` ON `meeting_items` (`meetingId`)")
    }
}

/** 6 -> 7 adds voice recordings. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `recordings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `title` TEXT NOT NULL, `path` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `transcript` TEXT NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recordings_projectId` ON `recordings` (`projectId`)")
    }
}
