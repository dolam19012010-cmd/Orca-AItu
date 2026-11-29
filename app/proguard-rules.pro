# ProGuard rules for AItu

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Gson & Networking
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class * extends com.google.gson.reflect.TypeToken
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Data models
-keep class com.aitu.app.data.local.** { *; }
-keep class com.aitu.app.data.remote.** { *; }
-keep class com.aitu.app.data.preferences.** { *; }
-keep class com.aitu.app.data.backup.** { *; }
-keep class com.aitu.app.domain.** { *; }

# Preserve source file and line numbers for CrashActivity stack trace
-keepattributes SourceFile,LineNumberTable
