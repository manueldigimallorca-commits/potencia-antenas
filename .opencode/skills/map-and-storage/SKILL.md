---
name: Mapa y almacenamiento
description: Room, DataStore, MapLibre con Esri Street por defecto, Liberty/satélite opcionales, capas de ruta, downsample y exportación CSV/GeoJSON/HTML/PDF/PNG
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
- **Esri World Street Map** por defecto (ráster, máx. zoom 19) superpuesto a
  Liberty; selector Calles / Mapa / Satélite.
- **OpenFreeMap Liberty** como opción vectorial (`https://tiles.openfreemap.org/styles/liberty`).
  Sus teselas llegan a zoom 14, así que no es la opción para inspeccionar calles
  al ampliar.
- La capa de satélite es Esri World Imagery y se inserta debajo de la primera
  `SymbolLayer` de Liberty para conservar las etiquetas; cuando el mapa base es
  Calles, la capa raster de Esri Street queda encima.
- La ruta lleva un halo blanco debajo y la calidad Regular es morada (`#8E24AA`)
  para no confundirse con las carreteras.
- Capas propias: `route-segments-layer` (línea coloreada por calidad),
  `samples-layer` (puntos opcionales, sin borde, ocultos por defecto),
  `current-layer` (posición actual), `accuracy-fill/outline` (halo de precisión)
  y `satellite-layer`.
- La pantalla de sesión usa el mapa a pantalla completa (`fitToRoute = true`,
  `showLegend = true`) y filtros flotantes; no mostrar estadísticas en esa vista.
- El marcador en vivo usa `TrackingStatus.lastFix`, no la última muestra: así se
  mueve en cada fix aunque no se guarde muestra.
- La ruta se construye con `RouteSegments` (suavizado de RSRP y cortes en huecos
  de GPS). No dibujar miles de círculos con contorno: se ve como "cuentas de
  collar".
- El color se calcula en Kotlin (`SignalPalette`) y se pasa como propiedad
  `color`; no usar expresiones complejas de MapLibre.
- El filtro "solo zonas débiles" se aplica en Kotlin al construir el GeoJSON (la
  versión 11.8 ya no expone `Layer.setFilter` en la API pública).
- Atribución visible obligatoria: `map_attribution_vector` /
  `map_attribution_satellite` en `strings.xml`.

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
- PNG (`PngReportBuilder`): imagen 1200×1280 con mapa estático, leyenda y
  resumen mínimo; es la opción principal para WhatsApp.
- HTML interactivo (`InteractiveHtmlFormatter`): MapLibre GL JS + estilo Liberty
  incrustados, datos en JSON y **mapa estático en base64 como respaldo** para
  visores sin WebGL. Botón "Mapa interactivo", filtros, satélite y panel
  colapsable en móvil. Assets en `app/src/main/assets/maplibre/` (BSD-3-Clause).
- PDF (`PdfReportBuilder`): una página A4 con mapa estático, leyenda y resumen
  mínimo. Sin porcentajes ni tablas.
- `StaticMapRenderer` unifica el mapa estático para PNG, PDF y el respaldo HTML:
  MapSnapshotter (Liberty), respaldo satelital y mapa esquemático si no hay red.

`MapBounds` calcula el recuadro geográfico con padding y tiene tests. Se usa en
el HTML y en el PDF.

`ExportManager` escribe en `cacheDir/exports` y comparte con `FileProvider`
(autoridad `${applicationId}.fileprovider`, paths en `res/xml/file_paths.xml`).

Nunca renombrar columnas existentes del CSV sin actualizar tests y documentar.
Las plantillas HTML/PDF deben escapar nombres y operadores.
