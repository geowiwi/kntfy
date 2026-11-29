# Keep the Karoo extension framework
-keep class io.hammerhead.karooext.** { *; }

# Keep the app's own classes (the extension service, Glance action callbacks and
# serializable settings are looked up by name at runtime)
-keep class com.geowiwi.kntfy.** { *; }

# Timber
-dontwarn org.jetbrains.annotations.**
-keep class timber.log.** { *; }

# General Android rules
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature
-keepattributes Exceptions

# Constructors needed for JSON serialization
-keepclassmembers class * {
    public <init>();
}

# Enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Kotlin
-keep class kotlin.** { *; }
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**
-keepclassmembers class **$WhenMappings {
    <fields>;
}
-keepclassmembers class kotlin.Metadata {
    public <methods>;
}

# Callback and listener interfaces
-keepclassmembers class * {
    void onCommand(**);
    void onStateChange(**);
    void onConnectionStateChange(**);
}

# Background services
-keep class * extends android.app.Service
-keep class * extends android.content.BroadcastReceiver

# Compose
-keep class androidx.compose.** { *; }
-keepclassmembers class * {
    @androidx.compose.** *;
}