# Reglas ProGuard / R8 para MALLI 1.0 (APK ligero para gama baja)
-keep class com.agetech.malli.data.** { *; }
-keep class com.agetech.malli.security.** { *; }
-keep class com.agetech.malli.system.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
