# kotlinx.serialization models (library ships its own rules; these keep saved history and routes intact).
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep,includedescriptorclasses class com.vknxworks.tubectrl.**$$serializer { *; }
-keepclassmembers class com.vknxworks.tubectrl.** {
    *** Companion;
}
-keepclasseswithmembers class com.vknxworks.tubectrl.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Media3 brings Guava; R8 keeps only what the player uses.
-dontwarn com.google.common.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.j2objc.annotations.**

# No debug, verbose or info logging in release builds (TubeCtrl's own code doesn't log; this also
# silences libraries).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
