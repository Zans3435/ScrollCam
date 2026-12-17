# Pertahankan atribut refleksi, generic & inner class (Wajib untuk MediaPipe JNI & Protobuf)
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Google Flogger & Guava (Wajib agar R8 tidak meng-inline FluentLogger -> fix no caller found on stack)
-keep class com.google.common.flogger.** { *; }
-keep class com.google.common.util.concurrent.** { *; }
-dontwarn com.google.common.flogger.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**

# MediaPipe JNI, Tasks & Protobuf
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**

# Abaikan AutoValue compile-time processor bawaan MediaPipe
-dontwarn javax.annotation.processing.**
-dontwarn javax.lang.model.**
-dontwarn com.google.auto.value.**
-dontwarn autovalue.shaded.**

# CameraX & AndroidX Startup
-keep class androidx.camera.** { *; }
-keep class androidx.startup.** { *; }
-keep class androidx.concurrent.** { *; }
-dontwarn androidx.camera.**

# Lifecycle & Services Scroll Cam
-keep class androidx.lifecycle.** { *; }
-keepclassmembers class * implements androidx.lifecycle.LifecycleObserver { *; }
-keep class com.scrollcam.app.service.** { *; }
