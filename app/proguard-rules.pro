# R8 rules for Hardhat Diary.
# Room entities/DAOs are used through generated code; Compose and AndroidX ship their own consumer rules.
-keep class com.example.sitelog.data.** { *; }
# org.json is part of Android; the backup format reads it by name only through the API.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
