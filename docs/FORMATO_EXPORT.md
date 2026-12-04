# Formato de exportación

## CSV

Separador `,`, codificación UTF-8, números con punto decimal (`Locale.US`) y
fechas ISO-8601 en UTC. Una fila por muestra, ordenadas por tiempo.

| Columna | Tipo | Descripción |
|---|---|---|
| `timestamp_iso` | texto | Instante UTC, p. ej. `2026-12-02T14:35:12.345Z` |
| `epoch_ms` | entero | Milisegundos desde 1970 |
| `lat` / `lon` | decimal | WGS-84, 6 decimales |
| `accuracy_m` | decimal | Precisión GPS en metros |
| `speed_mps` | decimal | Velocidad en m/s (si el GPS la da) |
| `operator` | texto | Operador de la SIM que aportó la celda |
| `sim_slot` | entero | Ranura de la SIM (0 = primera) |
| `network_type` | texto | `LTE`, `NR_SA`, `NR_NSA` o `UNKNOWN` |
| `rsrp_dbm` | entero | Potencia de referencia (vacío si no disponible) |
| `rsrq_db` | entero | Calidad de referencia |
| `sinr_db` | entero | SINR 5G (vacío en LTE) |
| `rssnr_db` | entero | RSSNR LTE (vacío en 5G) |
| `level` | entero | Nivel 0–4 que reporta Android |
| `pci` | entero | Physical Cell ID |
| `arfcn` | entero | EARFCN (LTE) o NR-ARFCN (5G) |
| `band` | texto | Banda estimada (`B3`, `B20`, `n78`…) |
| `serving` | booleano | La celda era la servidora |
| `simulated` | booleano | Muestra generada por el modo simulación |

Las columnas existentes no se renombran. Si se añade una métrica nueva, se
agrega al final y se actualiza este documento y los tests.

## GeoJSON

`FeatureCollection` estándar. Cada muestra es un `Point` con geometría
`[lon, lat]` y propiedades:

`timestamp_iso`, `epoch_ms`, `operator`, `network_type`, `rsrp_dbm`,
`rsrq_db`, `sinr_db`, `band`, `pci`, `quality` (`EXCELLENT`, `GOOD`, `FAIR`,
`CRITICAL`, `UNKNOWN`).

Se puede abrir en [geojson.io](https://geojson.io), QGIS o kepler.gl. Los puntos
están coloreados por `quality` si se usa una capa con estilo por atributo.

## Imagen PNG (para WhatsApp)

La opción principal para compartir con el coordinador. Es una imagen
`1200 × 1280` con fondo claro y:

- cabecera: sesión, fecha y operador;
- **mapa estático** de la ruta con la línea coloreada por calidad;
- leyenda de colores;
- resumen mínimo: muestras, distancia y duración.

No lleva porcentajes ni tablas. WhatsApp la muestra directamente, sin depender
de WebGL ni de abrir un visor de documentos.

El mapa se genera con `MapSnapshotter` usando **Esri World Street Map** y, si no
hay red, se dibuja un **mapa esquemático** con la forma de la ruta para que la
imagen nunca quede en blanco. Atribución incluida.

## Mapa HTML interactivo

Un solo archivo `.html` con todo incrustado: CSS, MapLibre GL JS, las muestras en
JSON y una **imagen estática del mapa en base64**.

- Al abrirlo, se ve primero la **imagen estática** (Esri Street) con la ruta;
  funciona aunque el visor no soporte WebGL (por ejemplo, el navegador interno
  de WhatsApp).
- Botón **“Mapa interactivo”**: oculta la imagen y activa zoom, arrastre,
  popups, filtros y selector **Calles / Mapa / Satélite**. Requiere internet para
  las teselas.
- Panel **colapsable** (en móvil empieza cerrado) para no tapar el mapa.
- Resumen mínimo: muestras, distancia y duración; sin porcentajes.
- Filtros “Solo zonas débiles” y “Mostrar puntos” (desactivado por defecto).

Se puede abrir en Chrome/PC para explorar o enviar por correo. Atribución:
© Esri, HERE, Garmin · © OpenStreetMap (calles), © OpenStreetMap · OpenFreeMap ·
OpenMapTiles (mapa vectorial) y © Esri, Maxar (satélite).

## Informe PDF

PDF A4 de **una página**, pensado para WhatsApp o correo:

- cabecera con sesión, fecha y operador;
- mapa estático de la ruta con la **línea coloreada** (Esri Street);
- leyenda de colores;
- resumen mínimo: muestras, distancia y duración.

Sin porcentajes, sin distribución y sin tablas de peores puntos. Si no hay
conexión al generar el mapa, se usa el mapa esquemático. Atribución incluida
bajo el mapa.


