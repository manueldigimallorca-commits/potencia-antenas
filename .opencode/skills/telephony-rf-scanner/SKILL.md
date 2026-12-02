---
name: Telefonía y escáner RF
description: Cómo leer celdas LTE/5G, RSRP/RSRQ/SINR, bandas y Dual-SIM con TelephonyManager y TelephonyCallback en minSdk 31
---

# Telefonía y escáner RF

## API usada

- `TelephonyManager.registerTelephonyCallback(executor, callback)` (API 31+).
- `TelephonyCallback.CellInfoListener` para la lista de celdas.
- `TelephonyCallback.SignalStrengthsListener` como refresco alternativo: algunos
  OEM solo actualizan `allCellInfo` con este callback.
- `TelephonyManager.createForSubscriptionId(id)` para leer cada SIM.
- `SubscriptionManager.activeSubscriptionInfoList` para slot y operador.

Archivos: `telephony/TelephonyCollector.kt`, `domain/BandResolver.kt`.

## Normalización

`CellInfoMapper` convierte `CellInfoLte` y `CellInfoNr` en `CellSnapshot`:

| Campo | LTE | NR |
|---|---|---|
| RSRP | `CellSignalStrengthLte.rsrp` | `CellSignalStrengthNr.ssRsrp` |
| RSRQ | `rsrq` | `ssRsrq` |
| SINR | — (usar `rssnr`) | `ssSinr` |
| PCI | `CellIdentityLte.pci` | `CellIdentityNr.pci` |
| ARFCN | `earfcn` | `nrarfcn` |

`Int.MAX_VALUE` significa no disponible → `null`. Rango válido aceptado:
`-200..200`. No guardar nunca `2147483647`.

## Selección de celda

`CellSelector.select(readings, preferredOperator)`:

1. Filtra celdas con RSRP.
2. Si `preferredOperator` no está vacío, prioriza lecturas cuya SIM lo contenga
   (case-insensitive). Si ninguna coincide, usa todas.
3. Puntúa: registrada (+100), NR (+20), RSRP. Elige el máximo.
4. Tipo de red: NR + LTE presentes ⇒ `NR_NSA`; solo NR ⇒ `NR_SA`; solo LTE ⇒
   `LTE`.

## Pitfalls

- `CellInfoNr` puede venir vacío en NSA según fabricante. **No es un bug de la
  app**; mostrar LTE y no inventar métricas.
- `allCellInfo` requiere `ACCESS_FINE_LOCATION`; sin permiso devuelve null.
- En Dual-SIM algunos móviles devuelven todas las celdas en cada callback:
  deduplicar por `cellKey` si se añaden vecinas.
- `TelephonyCallback` debe desregistrarse en `stop()`; guardar la instancia.
- No usar `PhoneStateListener` (deprecado desde 31).

## Validación

- Tests de bandas: `BandResolverTest` (EARFCN/NR-ARFCN → B3/B20/n78...).
- Prueba manual: SIM Digi + `*#*#4636#*#*` para comparar PCI/banda.
- Si el móvil no muestra 5G en la app pero el icono del sistema sí, comprobar
  `CellInfoNr` en logcat (`TelephonyCollector` no loguea datos personales).

## Al añadir métricas

1. Añadir campo nullable a `CellSnapshot` y `SampleEntity`.
2. Migrar Room (subir versión y proveer migración; no usar destructive en release).
3. Mapear en `CellInfoMapper` convalidación de rango.
4. Pintar en `LiveScreen` (fila de métricas).
5. Añadir columna al CSV solo al final, sin renombrar las existentes.
