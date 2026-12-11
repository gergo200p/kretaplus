# kotlinx.serialization: keep generated serializers of the shared models.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class hu.kretaplus.** { *** Companion; }
-keepclasseswithmembers class hu.kretaplus.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class hu.kretaplus.**$$serializer { *; }
# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Glance instantiates widget action callbacks by class name (reflection): keep them whole.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); *; }
