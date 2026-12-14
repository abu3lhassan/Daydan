package com.abu3lhassan.daydan.settings

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper

/** The outcome of one location request. */
sealed class FixResult {
    data class Found(val location: Location) : FixResult()
    /** Location is turned off on the phone. */
    object Off : FixResult()
    /** No fix in time (indoors, no sky). */
    object TimedOut : FixResult()
}

/**
 * One fresh position for prayer times and the qibla, from the best provider the phone has
 * (fused, then GPS, then network); the last known position only if no fix comes in time.
 * Nothing is kept running afterwards and nothing leaves the phone through Daydan.
 */
object LocationFix {
    private const val TIMEOUT_MS = 20_000L

    @SuppressLint("MissingPermission")
    fun request(context: Context, done: (FixResult) -> Unit) {
        val lm = context.getSystemService(LocationManager::class.java) ?: return done(FixResult.Off)
        val enabled = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        if (enabled.isEmpty()) return done(FixResult.Off)
        // always a fresh fix: a cached one can be hours old and from another city; the cache is only the fallback
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in enabled -> LocationManager.FUSED_PROVIDER
            LocationManager.GPS_PROVIDER in enabled -> LocationManager.GPS_PROVIDER
            else -> enabled.first()
        }
        val main = Handler(Looper.getMainLooper())
        var finished = false
        fun finish(r: FixResult) { if (!finished) { finished = true; done(r) } }
        if (Build.VERSION.SDK_INT >= 30) {
            val cancel = CancellationSignal()
            main.postDelayed({ cancel.cancel(); finish(lastAny(lm)?.let { FixResult.Found(it) } ?: FixResult.TimedOut) }, TIMEOUT_MS)
            runCatching {
                lm.getCurrentLocation(provider, cancel, context.mainExecutor) { loc ->
                    finish(loc?.let { FixResult.Found(it) } ?: lastAny(lm)?.let { FixResult.Found(it) } ?: FixResult.TimedOut)
                }
            }.onFailure { finish(FixResult.TimedOut) }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) { lm.removeUpdates(this); finish(FixResult.Found(location)) }
                @Deprecated("old API") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            runCatching { lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper()) }.onFailure { finish(FixResult.TimedOut) }
            main.postDelayed({ lm.removeUpdates(listener); finish(lastAny(lm)?.let { FixResult.Found(it) } ?: FixResult.TimedOut) }, TIMEOUT_MS)
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastAny(lm: LocationManager): Location? =
        lm.getProviders(false).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
}
