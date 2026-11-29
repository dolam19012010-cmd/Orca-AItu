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
-keep class com.csorca.orcaaitu.data.local.** { *; }
-keep class com.csorca.orcaaitu.data.remote.** { *; }
-keep class com.csorca.orcaaitu.data.preferences.** { *; }
-keep class com.csorca.orcaaitu.data.backup.** { *; }
-keep class com.csorca.orcaaitu.domain.** { *; }

# Preserve source file and line numbers for CrashActivity stack trace
-keepattributes SourceFile,LineNumberTable
