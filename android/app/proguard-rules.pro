# React Native & SyncFlow Native Modules
-keep class com.rql.syncflow.bridge.** { *; }
-keep class com.rql.syncflow.sync.** { *; }

# Room & WorkManager (R8 full mode strips reflection-used constructors unless kept explicitly)
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(...);
}
-keep class * extends androidx.startup.Initializer {
    <init>(...);
}

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**

# Security Crypto / Tink
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite { *; }
