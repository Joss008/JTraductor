# Reglas ProGuard / R8 para producción en JTraductor (KMP + Kotlinx Serialization + Ktor + Koin)
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preservar serializadores generados en todos los DTOs y modelos de dominio
-keep,includedescriptorclasses class org.example.project.**$$serializer { *; }
-keepclassmembers class org.example.project.** {
    *** Companion;
}
-keepclasseswithmembers class org.example.project.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Ktor + OkHttp
-dontwarn io.ktor.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.slf4j.**
-keep class io.ktor.** { *; }
