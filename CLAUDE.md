@AGENTS.md

# Notas para Claude Code

La constitución completa está en `AGENTS.md` (importada arriba). Resumen de lo
que no se puede olvidar:

- Kotlin + Compose Material 3, MVVM, sin Google Play Services ni Google Maps.
- `minSdk 31`, `targetSdk 35`, MapLibre + tiles OSM, Room + DataStore.
- Textos de UI en `strings.xml`; umbrales RSRP solo en `SignalThresholds`.
- Nunca commitear el keystore ni secretos.
- Antes de terminar: `./gradlew testDebugUnitTest` y `./gradlew assembleRelease`.

Skills del proyecto: `.opencode/skills/<nombre>/SKILL.md`.
