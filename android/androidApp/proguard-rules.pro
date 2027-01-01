# kotlinx.serialization: keep generated serializers for the Open-Meteo models
-keepclassmembers class com.madroid.clockwall.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.madroid.clockwall.**$$serializer { *; }
-dontwarn org.slf4j.**
