---
name: Telefonía y escáner RF
description: Cómo leer celdas LTE/5G, RSRP/RSRQ/SINR, bandas y Dual-SIM con TelephonyManager y TelephonyCallback en minSdk 31
---

# Telefonía y escáner RF

## API usada

- `TelephonyManager.registerTelephonyCallback(executor, callback)` (API 31+).
- `TelephonyCallback.CellInfoListener` para la lista de celdas.
- `requestCellInfoUpdate` una vez al registrar cada suscripción para solicitar
  su lectura inicial. `allCellInfo` reúne datos de varias radios y no sirve
  para atribuir una medición a una SIM concreta.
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

`CellSelector.select(readings, preferredOperator, nowElapsedMs)`:

1. Reúne las lecturas por SIM y filtra celdas con RSRP cuya medición del módem
   tenga como máximo 30 segundos.
2. Si `preferredOperator` no está vacío, prioriza lecturas cuya SIM lo contenga
   (case-insensitive). Si ninguna coincide, usa todas cuando está activado
   «Permitir otros operadores». En modo exclusivo se conserva la posición sin
   atribuirle una lectura de otra red.
3. Puntúa: registrada (+100), NR (+20), RSRP. Elige el máximo.
4. Una celda LTE se etiqueta `LTE`. Si se mide NR con LTE registrada en la misma
   SIM, se etiqueta `NR_NSA`. Las demás lecturas NR se etiquetan `NR_SA`.

## Pitfalls

- `CellInfoNr` puede venir vacío en NSA según fabricante. **No es un bug de la
  app**; mostrar LTE y no inventar métricas.
- La lectura por suscripción requiere `ACCESS_FINE_LOCATION`.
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
