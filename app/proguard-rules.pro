# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses, Signature, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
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

# Keep Baidu Location SDK (AARs do not ship consumer proguard rules)
-keep class com.baidu.** { *; }
-keep interface com.baidu.** { *; }
-dontwarn com.baidu.**
-dontwarn vi.com.**

