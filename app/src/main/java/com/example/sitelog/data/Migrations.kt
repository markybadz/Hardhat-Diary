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

/** 2 -> 3 adds voice recordings. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `recordings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `title` TEXT NOT NULL, `path` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `transcript` TEXT NOT NULL, `language` TEXT NOT NULL, `status` TEXT NOT NULL, `model` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recordings_projectId` ON `recordings` (`projectId`)")
    }
}
