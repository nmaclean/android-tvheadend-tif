# ProGuard / R8 rules for app

# Keep reflection signatures and annotations
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Gson serialized fields
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep Ktor CIO server pipeline entry points if needed
-dontwarn io.ktor.**
-dontwarn org.slf4j.**

