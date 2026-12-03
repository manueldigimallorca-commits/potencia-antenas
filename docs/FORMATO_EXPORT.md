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

## Mapa HTML interactivo

Un solo archivo `.html` con todo incrustado (MapLibre GL JS, CSS y las muestras
en JSON). Al abrirlo en un navegador:

- mapa vectorial OpenFreeMap Liberty con zoom y arrastre;
- ruta como **línea coloreada por calidad** (sin bolitas) y puntos opcionales
  pequeños, sin borde;
- popup por punto: hora, RSRP, RSRQ, SINR, banda, red, PCI y operador;
- casilla "Solo zonas débiles" y "Mostrar puntos" (desactivada por defecto);
- leyenda de colores y resumen (muestras, distancia, duración, RSRP
  medio/mínimo) en el panel;
- botón **Satélite** (Esri World Imagery) y **Centrar ruta**;
- resumen (muestras, distancia, duración, RSRP medio/mínimo, % débil) y tabla de
  los 30 peores puntos.

No necesita CDN ni cuenta: el JavaScript va dentro del archivo. Solo las teselas
del mapa se descargan al abrirlo, así que **necesita internet**; los datos y el
informe siguen visibles sin conexión. Atribución: © OpenStreetMap · OpenFreeMap ·
OpenMapTiles (y © Esri, Maxar con satélite).

## Informe PDF

PDF A4 generado en el móvil, pensado para enviar por WhatsApp o correo:

- página 1: cabecera, mapa estático de la ruta (estilo Liberty) con la **ruta
  coloreada por calidad** (sin puntos), resumen y distribución por calidad con
  barras;
- página 2: tabla de los 30 peores puntos (hora, RSRP, banda, red, calidad y
  posición).

El mapa se genera con `MapSnapshotter`; si no hay conexión al crearlo, el PDF
sale igualmente con un recuadro "Mapa no disponible" y el resto de datos.
Atribución incluida bajo el mapa.

