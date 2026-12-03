---
name: Servicio de ubicación en segundo plano
description: ForegroundService de tipo location, LocationManager sin Play Services, muestreo por tiempo/distancia, batería y recuperación
---

# Servicio de ubicación en segundo plano

## Diseño actual

- `service/TrackingService.kt`: `ForegroundService` con
  `android:foregroundServiceType="location"`.
- `location/LocationTracker.kt`: `LocationManager` del framework, sin Google Play
  Services.
- `service/TrackingStatus.kt`: `TrackingController`, StateFlow compartido con la
  UI. Incluye `lastFix` (cada posición GPS, para el marcador en tiempo real) y
  `lastSample` (última muestra guardada, para métricas).

## Contrato del servicio

- Acciones: `START_TRACKING` y `STOP_TRACKING`.
- `startForeground` en `onCreate`/`onStartCommand` (límite de 5 s en Android 12+).
- Notificación `IMPORTANCE_LOW`, ongoing, con acción "Detener".
- `START_NOT_STICKY`: si el proceso muere, no se reanuda una grabación fantasma.
- `stopTracking()` cierra la sesión en Room **antes** de `stopSelf()`.

## Muestreo

`requestLocationUpdates(provider, minTimeMs, minDistanceM, listener, looper)` con
`minTime = intervalSeconds * 1000` y `minDistance = minDistanceMeters`.
Además, `acceptSample` vuelve a comprobar tiempo y distancia para la simulación.

- Se registran `GPS_PROVIDER` y `NETWORK_PROVIDER` si están activos.
- Se descartan fixes con precisión > 100 m.
- La distancia se acumula con Haversine entre muestras aceptadas.

## Batería

- Sin wake locks propios.
- El intervalo por defecto es 2 s / 10 m; el usuario puede subirlo a 10 s.
- No arrancar el servicio desde un BroadcastReceiver (restricción de Android 14+).
- No pedir `ACCESS_BACKGROUND_LOCATION`: el FGS ya cuenta como primer plano.

## Permisos

`ACCESS_FINE_LOCATION` + `FOREGROUND_SERVICE` +
`FOREGROUND_SERVICE_LOCATION`; `POST_NOTIFICATIONS` es opcional (Android 13+).
Si falta el permiso de ubicación, el servicio no debe romper: parar y avisar.

## Recuperación

`SessionRepository.recoverDanglingSessions()` se ejecuta al arrancar la app y
cierra sesiones con `endedAt = null` usando la última muestra como fin.

## Pitfalls

- Llamar `stopForeground` antes de guardar la sesión deja datos incompletos.
- Registrar callbacks de telefonía en el servicio y olvidar desregistrarlos
  provoca fugas y batería.
- En Android 14+, `startForegroundService` desde segundo plano lanza
  `ForegroundServiceStartNotAllowedException`: solo iniciar desde UI visible.
- La simulación usa `delay(interval)` en un `Job`; cancelarlo en `stopTracking`.
