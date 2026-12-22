# R8 rules for Hardhat Diary.
# Room entities/DAOs are used through generated code; Compose and AndroidX ship their own consumer rules.
-keep class com.example.sitelog.data.** { *; }
# The speech library's native code looks these up by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
# Optional dependencies of commons-compress that the app does not use.
-dontwarn org.apache.commons.**
# org.json is part of Android; the backup format reads it by name only through the API.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
