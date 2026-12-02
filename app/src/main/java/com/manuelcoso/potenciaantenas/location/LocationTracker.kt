package com.manuelcoso.potenciaantenas.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Proveedor de ubicación basado en el framework (sin Google Play Services),
 * para funcionar también en móviles sin servicios de Google.
 */
class LocationTracker(private val context: Context) {

    private val locationManager = context.getSystemService(LocationManager::class.java)
    private var callback: ((Location) -> Unit)? = null

    private val listener = LocationListener { location ->
        callback?.invoke(location)
    }

    fun start(minTimeMs: Long, minDistanceMeters: Float, onLocation: (Location) -> Unit): Boolean {
        callback = onLocation
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val gpsEnabled = runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)

        // Preferimos GPS (precisión real de conducción). La red solo se usa como
        // respaldo si el GPS está desactivado, para no mezclar fixes imprecisos.
        val providers = if (gpsEnabled) {
            listOf(LocationManager.GPS_PROVIDER)
        } else {
            listOf(LocationManager.NETWORK_PROVIDER)
                .filter { provider -> runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false) }
        }

        if (providers.isEmpty()) return false

        var registered = false
        providers.forEach { provider ->
            val ok = runCatching {
                locationManager.requestLocationUpdates(
                    provider,
                    minTimeMs,
                    minDistanceMeters,
                    listener,
                    Looper.getMainLooper(),
                )
                true
            }.getOrDefault(false)
            registered = registered || ok
        }
        return registered
    }

    /** Última posición conocida, útil para arrancar el mapa con algo. */
    fun lastKnown(): Location? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { provider -> runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    fun stop() {
        runCatching { locationManager.removeUpdates(listener) }
        callback = null
    }
}
