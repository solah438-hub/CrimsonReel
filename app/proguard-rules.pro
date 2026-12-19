# Keep source/line info for readable stack traces
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# youtubedl-android & FFmpeg wrapper (JNI + process reflection)
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.youtubedl_common.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keepclassmembers class com.yausername.** { *; }

# Jackson JSON models parsed internally by youtubedl-android
-keep class com.fasterxml.jackson.annotation.** { *; }
-keep class com.fasterxml.jackson.databind.** { *; }
-keep class com.fasterxml.jackson.core.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn javax.xml.**
-dontwarn java.beans.**

# Room entities & DAOs
-keep class com.example.data.db.** { *; }

# Keep AndroidX / Compose / Media3 reflection hooks clean
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
-dontwarn org.codehaus.mojo.**
