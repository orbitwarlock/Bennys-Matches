# Kotlinx Serialization (API DTOs, models, backups, TV transfers, replay cache)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.apexsports.app.data.remote.**$$serializer { *; }
-keepclassmembers class com.apexsports.app.data.remote.** { *** Companion; }
-keep,includedescriptorclasses class com.apexsports.app.domain.model.**$$serializer { *; }
-keepclassmembers class com.apexsports.app.domain.model.** { *** Companion; }
-keep,includedescriptorclasses class com.apexsports.app.core.**$$serializer { *; }
-keepclassmembers class com.apexsports.app.core.** { *** Companion; }

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepattributes Signature, Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# AndroidX Security Crypto / Tink
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.api.client.http.**
-dontwarn org.joda.time.**
-keep class com.google.crypto.tink.** { *; }

# Keep Media3 / ExoPlayer reflectively accessed classes
-dontwarn androidx.media3.**
