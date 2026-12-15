# Reglas de R8 para GuitarChords

# Ktor y kotlinx.serialization usan reflexión sobre los modelos.
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepclassmembers class io.ktor.** { volatile <fields>; }

-keep,includedescriptorclasses class com.supplicaste.guitarchords.**$$serializer { *; }
-keepclassmembers class com.supplicaste.guitarchords.** {
    *** Companion;
}
-keepclasseswithmembers class com.supplicaste.guitarchords.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-dontwarn org.slf4j.**
-dontwarn io.ktor.**
