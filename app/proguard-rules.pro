# Keep MediaPipe Tasks, JNI callbacks & Flogger/Protobuf dependencies
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**
-keep class com.google.android.datatransport.** { *; }
-dontwarn com.google.android.datatransport.**

# Keep ViewBinding classes
-keepclassmembers class * implements androidx.viewbinding.ViewBinding {
    public static * inflate(...);
    public static * bind(...);
}

# Keep reflection-based resource IDs used by MainActivity.idOf
-keepclassmembers class com.codesimplebird.airassistant.R$id {
    public static int *;
}

# Preserve line numbers for crash logs
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
