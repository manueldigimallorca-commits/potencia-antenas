# AGENTS.md — Constitución del proyecto Potencia Antenas

Este archivo es la fuente de verdad para cualquier agente (OpenCode, Claude Code,
Codex) que trabaje en este repositorio. Léelo entero antes de tocar código.
`CLAUDE.md` importa este documento.

## 1. Qué es el proyecto

App Android nativa de uso personal para medir y mapear la cobertura móvil real
(4G LTE y 5G NR SA/NSA) de **Digi por defecto en España** mientras se conduce. Registra
muestras geolocalizadas de RSRP/RSRQ/SINR, las pinta en un mapa abierto y las
exporta a CSV, GeoJSON, mapa HTML interactivo e informe PDF.

- No hay backend. Todo se guarda en el móvil.
- No se compila en local: GitHub Actions compila, firma y publica el APK.
- El APK se descarga desde una URL fija de GitHub Releases.

## 2. Stack obligatorio

| Pieza | Versión / decisión |
|---|---|
| Lenguaje | Kotlin 2.0.21, JVM target 17 |
| UI | Jetpack Compose + Material 3 |
| Arquitectura | MVVM + Clean ligera (UI → ViewModel → repositorio → Room) |
| Persistencia | Room 2.6.1 (KSP) + DataStore Preferences |
| Mapas | MapLibre Native + Esri Street (calles por defecto, z19), Liberty opcional y satélite Esri |
| Ubicación | `LocationManager` del framework (sin Google Play Services) |
| Telefonía | `TelephonyManager` + `TelephonyCallback` (API 31+) |
| minSdk / targetSdk | 31 / 35 |
| Build | AGP 8.7.3 + Gradle 8.11.1 |

## 3. Reglas de arquitectura

1. **Capas y dependencias**: `ui` → `domain`/`data`; `data` no depende de `ui`.
   El dominio (`domain/`) es Kotlin puro, sin imports de Android.
2. **Sin lógica de negocio en Composables.** Cálculos y consultas van en
   ViewModels, repositorios u objetos de dominio testeables.
3. **Room solo se toca desde repositorios.** La UI nunca importa `AppDatabase`
   ni los DAOs.
4. **Estado del servicio** se comparte con `TrackingController` (StateFlow
   singleton). No crear estados duplicados de grabación.
5. **Inyección de dependencias manual** con `AppContainer`. No añadir Hilt/Dagger
   sin justificarlo.
6. **Un ViewModel por pantalla** con estado inmutable (`data class`).
7. **Permisos**: la app exige ubicación precisa y estado del teléfono. Las
   notificaciones son opcionales. No pedir `ACCESS_BACKGROUND_LOCATION`: el
   `ForegroundService` de tipo `location` no lo necesita.
8. **Sin dependencias de Google Play Services, Firebase ni Google Maps.** El
   móvil debe funcionar aunque no tenga servicios de Google.
9. **Sin API keys ni facturación.** Mapas con Esri Street/Esri Imagery y
   OpenFreeMap/MapLibre; el HTML usa MapLibre GL JS incrustado.

## 4. Convenciones de código

- Paquete raíz: `com.manuelcoso.potenciaantenas`.
- Nombres de clases en inglés; textos de UI **siempre** en `strings.xml` (español).
- Fechas con `java.time`; números de exportación con `Locale.US` para que el CSV
  use punto decimal.
- Colores de calidad centralizados en `SignalPalette` (hex) y `ui/theme/Theme.kt`.
- Umbrales RSRP centralizados en `SignalThresholds`. **No duplicar números
  mágicos** (-80, -95, -110).
- Formato CSV/GeoJSON: no renombrar columnas existentes sin subir la versión del
  formato y documentarlo. Hay tests que dependen de ellas.
- Los `SampleEntity` se guardan crudos; la agregación (medias, distancia,
  distribución) se calcula al vuelo en `SessionStats`.
- Manejo de errores: `runCatching` en fronteras con APIs del sistema
  (telefonía, ubicación, MapLibre). Nunca dejar que una `SecurityException`
  tumbe el servicio.

## 5. Reglas de telefonía y RF

- `minSdk 31` es deliberado: `TelephonyCallback` y `CellSignalStrengthNr`.
- Los valores `Int.MAX_VALUE` de Android significan "no disponible": convertirlos
  a `null`, nunca guardarlos.
- Un `null` en RSRP es válido (celda sin datos) y debe mostrarse como "—".
- 5G NSA puede no exponer `CellInfoNr` en algunos fabricantes; la app debe seguir
  funcionando mostrando LTE. No inventar datos.
- La detección SA/NSA es heurística. Una medición NR con una celda LTE registrada
  de la misma SIM se etiqueta como NSA. Si se mide una celda LTE, se etiqueta LTE.
- Dual-SIM: se elige la SIM preferida por `preferredOperator` ("Digi" por
  defecto) y, si no coincide, la celda más fuerte.

## 6. Reglas del servicio en segundo plano

- El servicio debe llamar a `startForeground` en menos de 5 segundos y declarar
  `foregroundServiceType="location"`.
- La notificación es `IMPORTANCE_LOW`, `setOngoing(true)` y con acción "Detener".
- No usar wake locks propios: la localización ya mantiene la CPU despierta.
- El estado del servicio (`TrackingController`) expone `lastFix` en cada fix
  válido y `lastSample` solo cuando se guarda una muestra. El mapa en vivo usa
  `lastFix` para el marcador y el halo de precisión; el rastro usa las muestras.
- Al detener: desregistrar callbacks, cerrar la sesión en Room y actualizar
  `TrackingController`.
- Al arrancar la app, `recoverDanglingSessions()` cierra sesiones huérfanas.
- Cambios de ajustes se aplican a la siguiente grabación (no en caliente).

## 7. Reglas de mapas y datos

- Mapa base por defecto: **Esri World Street Map** (ráster, máx. zoom 19) en la
  app, el HTML y el mapa estático. En la app, Calles arranca con un estilo local
  y Satélite usa los rótulos de Liberty. El selector permite Calles / Mapa /
  Satélite.
- **OpenFreeMap Liberty** (`https://tiles.openfreemap.org/styles/liberty`) queda
  como mapa vectorial opcional. Recuerda que sus teselas llegan a zoom 14; no es
  la opción para inspeccionar calles a zoom alto.
- La ruta se dibuja con un **halo blanco** debajo de la línea coloreada para
  separarla de las carreteras de cualquier mapa.
- Atribución visible obligatoria según el mapa base: "© Esri, HERE, Garmin"
  en Calles; "© OpenStreetMap · OpenFreeMap · OpenMapTiles" en
  Mapa; y "© Esri, Maxar · © OpenStreetMap · OpenFreeMap · OpenMapTiles" con
  satélite. Los textos están en `strings.xml` (`map_attribution_*`).
- La pantalla de una sesión es **mapa a pantalla completa**: ruta coloreada,
  leyenda, filtros de zonas débiles/puntos y centrado. No mostrar resúmenes de
  % ni tablas en la vista principal; esos datos quedan en CSV/GeoJSON.
- La ruta se dibuja como **línea segmentada coloreada por RSRP**
  (`data/analytics/RouteSegments.kt`), con suavizado y cortes en huecos de GPS,
  y un halo blanco debajo. Los puntos son opcionales (`showPoints`, desactivado
  por defecto), pequeños y **sin borde**: evitar la nube de círculos.
- La calidad **Regular** usa morado `#8E24AA`; no volver al naranja, que se
  confunde con las carreteras del mapa.
- Los assets de MapLibre GL JS viven en `app/src/main/assets/maplibre/` y se
  incrustan en el HTML. Se conserva su licencia BSD-3-Clause.
- No descargar teselas en masa ni implementar mapas offline automáticos.
- Limitar los puntos dibujados con `downsample` (máx. 2.000 en vivo, 3.000 en
  detalle).
- Exportaciones a `cacheDir/exports` y compartir con `FileProvider`. No pedir
  permiso de almacenamiento.
- Formatos: CSV y GeoJSON (datos), **PNG** (imagen para WhatsApp), HTML
  interactivo con respaldo estático y PDF de una página con mapa + resumen
  mínimo. La imagen/PDF no llevan porcentajes ni tablas.

## 8. Tests y calidad

- Todo cálculo puro debe tener test unitario JVM (JUnit 4).
- Tests obligatorios al tocar: umbrales, bandas, Geo, `SessionStats`,
  formateadores CSV/GeoJSON/HTML, `MapBounds` e informe interactivo.
- No hay tests instrumentados en CI (no hay emulador ni hardware).
- La guía de pruebas en móvil está en
  [potencia-antenas-field-test](.opencode/skills/potencia-antenas-field-test/SKILL.md).
- Antes de dar por terminado un cambio: `./gradlew testDebugUnitTest` en verde y
  `./gradlew assembleRelease` compila.

## 9. Prohibiciones explícitas

- ❌ Commitear `release.keystore`, `*.jks`, `keystore.properties`, `local.properties`
  o cualquier secreto.
- ❌ Imprimir secretos en logs o en el README.
- ❌ Añadir Google Maps SDK, Firebase, Crashlytics o cualquier servicio con
  facturación/API key.
- ❌ Cambiar `applicationId` sin avisar: rompe las actualizaciones y la firma.
- ❌ Subir `minSdk` o cambiar `targetSdk` sin comprobar el impacto en permisos.
- ❌ Desactivar tests o el workflow para "que pase".
- ❌ Introducir `Thread.sleep`, polling agresivo o bucles sin `delay` en el
  servicio.
- ❌ Enviar datos a Internet (la app solo descarga teselas del mapa).

## 10. Flujo de trabajo para agentes

1. Leer `AGENTS.md` y la skill correspondiente a la tarea
   (`.opencode/skills/*/SKILL.md`).
2. Inspeccionar el código existente antes de añadir archivos nuevos.
3. Hacer el cambio mínimo coherente con la arquitectura.
4. Añadir/actualizar tests si se toca lógica.
5. Ejecutar `.\gradlew.bat testDebugUnitTest` (Windows) o
   `./gradlew testDebugUnitTest` (Linux/CI).
6. Actualizar la documentación si cambia el comportamiento visible.
7. No hacer commit de secretos ni de artefactos (`build/`, `*.apk`).

## 11. Mapa de archivos clave

```
app/src/main/java/com/manuelcoso/potenciaantenas/
├── PotenciaAntenasApp.kt        # Application + AppContainer (DI manual)
├── MainActivity.kt              # entry point + edge-to-edge
├── domain/                      # Kotlin puro: umbrales, bandas, geo, paleta
├── data/
│   ├── local/                   # Room: entidades, DAOs, base de datos
│   ├── repository/              # SessionRepository
│   ├── analytics/               # SessionStats
│   └── settings/                # SettingsRepository (DataStore)
├── telephony/                   # TelephonyCollector, CellInfoMapper, CellSelector
├── location/                    # LocationTracker (framework)
├── service/                     # TrackingService (FGS) + TrackingController
├── simulation/                  # ruta ficticia alrededor de tu ubicación
├── export/                      # CSV, GeoJSON, HTML interactivo, PDF, ExportManager
└── ui/                          # Compose: live, sessions, settings, map, theme
```

## 12. Limitaciones conocidas (no son bugs)

- Fabricantes que no exponen `CellInfoNr` en NSA: la app mostrará LTE.
- La potencia de transmisión del móvil no es accesible desde Android.
- OpenFreeMap/Esri no permiten descargas masivas de teselas: solo caché normal
  de MapLibre. El mapa en vivo y los informes necesitan internet para el fondo.
- El APK se instala manualmente: Play Protect avisará y las actualizaciones se
  descargan de nuevo desde Releases.
