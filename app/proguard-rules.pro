# La release se compila sin minificado (isMinifyEnabled = false) para evitar
# problemas de reflexión en Room y MapLibre. Estas reglas quedan preparadas por
# si en el futuro se activa R8.

-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

-keep class androidx.room.** { *; }
-keep @androidx.room.Entity class * { *; }
