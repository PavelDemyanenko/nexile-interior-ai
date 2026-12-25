# kotlinx.serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,allowobfuscation,allowoptimization class * {
    <fields>;
}
-dontwarn kotlinx.serialization.**

# Ktor
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**

# Koin
-keep class org.koin.** { *; }
-dontwarn org.koin.**

# Coil
-keep class coil3.** { *; }
-dontwarn coil3.**

# Compose Multiplatform
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Navigation
-keep class androidx.navigation.** { *; }
-dontwarn androidx.navigation.**

# Project models (kotlinx.serialization @Serializable)
-keep class com.app.data.models.** { *; }
-keep class com.app.domain.models.** { *; }
-keep @kotlinx.serialization.Serializable class * { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

-keepattributes Exceptions,InnerClasses,Signature,EnclosingMethod

# Google Tink (crypto) — missing transitive deps
-dontwarn com.google.api.client.http.**
-dontwarn com.google.api.client.http.javanet.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.joda.time.Instant

# Room / WorkManager: WorkManagerInitializer (androidx.startup, runs before any screen) creates WorkDatabase through
# a generated *_Impl class via reflection - R8 removed it and the release build crashed at launch (found 2026-10-19 after
# an app-store moderator reported "app does not start" on an early build).
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class androidx.work.** { *; }
-dontwarn androidx.room.paging.**
