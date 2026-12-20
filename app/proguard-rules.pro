-keep class com.jhaiian.clint.** { *; }
-keepattributes SourceFile,LineNumberTable
-keep class android.webkit.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep public class com.caverock.androidsvg.** { *; }
-keep class com.google.flatbuffers.** { *; }
-dontwarn com.google.flatbuffers.**
-dontwarn pl.droidsonroids.gif.**
# Rhino JS engine for mini programs: accessed reflectively, and it references
# java.beans classes that Android does not provide.
-keep class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
