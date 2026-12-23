# ProGuard rules for Rutas Mercaderistas

-optimizations !code/simplification/arithmetic

# OkHttp — keep reflection-based platform detection
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# DataStore
-keep class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# kotlinx.serialization
-keep,includedescriptorclasses class com.rutamercaderistas.**$$serializer { *; }
-keepclassmembers class com.rutamercaderistas.** {
    *** Companion;
}
-keepclasseswithmembers class com.rutamercaderistas.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# WorkManager crea los InputMerger por reflexión (por ejemplo
# OverwritingInputMerger). Sin el constructor, el worker falla antes de doWork.
-keep class * extends androidx.work.InputMerger {
    public <init>();
}
-keep class androidx.work.OverwritingInputMerger { *; }
-keep class androidx.work.ArrayCreatingInputMerger { *; }
