

# Keep Activities, Service, Receiver (they’re already kept via manifest)
-keep class com.example.assetprotection.ui.** { *; }
-keep class com.example.assetprotection.core.** { *; }

# AndroidX Biometric callbacks (avoid over-shrinking)
-keep class androidx.biometric.** { *; }
