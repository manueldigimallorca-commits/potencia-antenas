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

## Informe HTML

Archivo autocontenido (CSS incluido, sin JavaScript ni recursos externos):

- resumen: muestras, distancia, RSRP medio/mínimo, % de zonas débiles;
- distribución por calidad con barras;
- tabla de los 40 peores puntos con enlace a OpenStreetMap.

Se puede abrir sin conexión y compartir por correo o mensajería.
