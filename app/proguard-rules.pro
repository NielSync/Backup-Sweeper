# Keep rules for the minified (R8) release build.
# The app uses reflection-adjacent libraries (Compose, kotlinx.serialization)
# whose generated/entry classes must survive shrinking and obfuscation.

# kotlinx.serialization: keep generated serializers and their companions.
-keepattributes Serializable, Signature, InnerClasses, EnclosingMethod
-keep,includedescriptorclasses class org.jetbrains.kotlinx.serialization.** { *; }
-keepclassmembers class org.jetbrains.kotlinx.serialization.** {
    *** serializer(...);
}
-keepclassmembers class kotlinx.serialization.** {
    public static *;
}

# AndroidX / Compose entry points and platform classes.
-keep class androidx.compose.** { *; }
-keep interface androidx.compose.** { *; }
-dontwarn androidx.compose.**
-dontwarn kotlinx.coroutines.**

# Keep application components reachable by manifest/reflection.
-keep class * extends android.app.Activity { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.content.ContentProvider { *; }
-keep class * extends android.view.View { *; }
-keep class * extends androidx.compose.ui.Modifier { *; }
-keepattributes *Annotation*, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
