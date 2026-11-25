# Keep classes R8 cannot safely reason about on its own.

# Google Sign-In / Play Services Auth models are (de)serialized via reflection.
-keep class com.google.android.gms.auth.api.signin.** { *; }
-keep class com.google.android.gms.common.api.** { *; }

# Keep annotations and signatures needed by Play Services' reflection-based code.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Don't warn about optional/platform-only references pulled in by Play Services.
-dontwarn com.google.android.gms.**
