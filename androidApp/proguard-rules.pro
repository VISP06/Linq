# R8 rules for the Linq release build (isMinifyEnabled = true).
# Most libraries ship their own consumer rules (Room, kotlinx.serialization, OkHttp, Compose, DataStore).
# The rules below cover what those do not, plus what this app needs on top. Line numbers stay readable in
# crash stack traces; class names are obfuscated.

-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-renamesourcefileattribute SourceFile

# kotlinx.serialization: keep the generated serializers of Linq's protocol DTOs. The library rules already keep
# `Companion.serializer()` of @Serializable classes; this also keeps the `$$serializer` objects Ktor looks up by type.
-keepclassmembers @kotlinx.serialization.Serializable class com.vishruth.linq.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.vishruth.linq.**$$serializer { *; }

# Room (KMP): the generated database is built by LinqDatabaseConstructor without reflection, but keep the
# implementation and DAO classes so schema validation and migrations keep their names in logs.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class com.vishruth.linq.data.LinqDatabase_Impl { *; }

# Bundled SQLite: its JNI entry points are looked up by name from native code.
-keepclasseswithmembernames class androidx.sqlite.driver.bundled.** { native <methods>; }
-keep class androidx.sqlite.driver.bundled.** { *; }

# Ktor client: optional integrations that are referenced but not on the Android classpath.
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn io.ktor.util.debug.**

# Desktop-only code is in jvmMain and never part of the APK (no JNA, JmDNS or Ktor server on Android).