# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.chronoday.app.**$$serializer { *; }
-keepclassmembers class com.chronoday.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.chronoday.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
