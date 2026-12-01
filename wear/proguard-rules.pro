# Keep kotlinx.serialization models used across Wear Data Layer
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.ankiwear.shared.model.** { *; }
-keep,includedescriptorclasses class com.ankiwear.shared.model.**$$serializer { *; }
-keepclassmembers class com.ankiwear.shared.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.ankiwear.shared.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
