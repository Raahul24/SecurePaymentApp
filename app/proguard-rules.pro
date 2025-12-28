# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.

# Keep biometric classes
-keep class androidx.biometric.** { *; }

# Keep security classes
-keep class com.securepay.security.** { *; }
-keep class com.securepay.biometric.** { *; }

# Keep network models
-keep class com.securepay.network.** { *; }

# Retrofit
-keepattributes Signature
-keepattributes *Annotation*
-keep class retrofit2.** { *; }
