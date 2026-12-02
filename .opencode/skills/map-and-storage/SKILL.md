---
name: Mapa y almacenamiento
description: Room, DataStore, MapLibre con tiles OSM, capas de puntos/ruta, downsample y exportación CSV/GeoJSON/HTML
---

# Mapa y almacenamiento

## Modelo de datos

- `sessions`: una fila por grabación (nombre, inicio, fin, contadores, stats).
- `samples`: una fila por muestra (lat/lon, timestamp, métricas RF, operador,
  SIM, banda, flags `serving`/`simulated`).
- `ForeignKey` con `CASCADE`: borrar una sesión borra sus muestras.
- Índices en `sessionId` y `timestampMs`.

Room v1 con `fallbackToDestructiveMigration` **solo para desarrollo**. Antes de
publicar una versión con datos que importen, escribir migraciones reales.

## Repositorio

`SessionRepository` es la única puerta a Room. Métodos clave:
`observeSessions`, `observeSamples`, `createSession`, `addSample`,
`updateCounters`, `finishSession`, `deleteSession`, `deleteAll`,
`recoverDanglingSessions`.

`SessionStats.from(samples)` calcula distancia, medias, distribución y los 50
peores puntos. Es Kotlin puro y tiene tests.

## Mapa

- `ui/map/TelemetryMap.kt` con `AndroidView(MapView)`.
- Estilo JSON incrustado con fuente ráster `https://tile.openstreetmap.org/{z}/{x}/{y}.png`.
- Capas: `route-layer` (línea), `samples-layer` (círculos con color por RSRP) y
  `current-layer` (posición actual).
- El color se calcula en Kotlin (`SignalPalette`) y se pasa como propiedad
  `color`; no usar expresiones complejas de MapLibre.
- Filtro "solo zonas débiles": `setFilter(lte(rsrp, -95))`.
- Atribución visible obligatoria.

### Ciclo de vida

`MapView.onCreate(null)` al crearlo y `onStart/onResume` al entrar;
`onPause/onStop/onDestroy` en `onDispose`. No reutilizar un `MapView` destruido
entre pantallas: se recrea al volver.

### Rendimiento

`downsample(points, max)` reduce a 2.000 puntos en vivo y 3.000 en detalle.
No reconstruir GeoJSON con más puntos de los necesarios.

## Exportación

`export/Formatters.kt`:
- CSV: cabecera fija, `Locale.US`, escape de comas/comillas.
- GeoJSON: FeatureCollection con propiedades (`rsrp_dbm`, `quality`, `band`...).
- HTML: informe autocontenido con resumen, distribución y peores puntos.

`ExportManager` escribe en `cacheDir/exports` y comparte con `FileProvider`
(autoridad `${applicationId}.fileprovider`, paths en `res/xml/file_paths.xml`).

Nunca renombrar columnas existentes del CSV sin actualizar tests y documentar.
