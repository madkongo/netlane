# kotlinx.serialization: keep generated serializers for the config model (AppConfig, Transport, AppChoice, ...).
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers @kotlinx.serialization.Serializable class com.babapps.netlane.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.babapps.netlane.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.babapps.netlane.**$$serializer { *; }
# OkHttp ships its own consumer rules; these silence optional platform warnings.
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
# Open source: nothing to hide, and crash reports from users stay readable. Unused code is still removed.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
