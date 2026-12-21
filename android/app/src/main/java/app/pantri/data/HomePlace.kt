package app.pantri.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.coroutines.resume

/** Whether the phone is at the home address saved in Settings, for which tab the app opens on. */
class HomePlace(private val context: Context, private val settings: Settings) {
    /** Look the address up (once, when it's saved). Null: there's no such place. Throws IOException without a connection. */
    suspend fun find(address: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) throw IOException("no geocoder")
        @Suppress("DEPRECATION") // the replacement needs Android 13
        Geocoder(context).getFromLocationName(address, 1)?.firstOrNull()?.let { it.latitude to it.longitude }
    }

    /** False with no address, no permission or no good fix in time. */
    suspend fun isHere(): Boolean {
        val (lat, lng) = settings.homePoint ?: return false
        val fix = withTimeoutOrNull(TIMEOUT_MS) { locate() } ?: return false
        val apart = FloatArray(1)
        Location.distanceBetween(lat, lng, fix.latitude, fix.longitude, apart)
        return isHome(apart[0], if (fix.hasAccuracy()) fix.accuracy else 0f)
    }

    @SuppressLint("MissingPermission") // checked first
    private suspend fun locate(): Location? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val on = manager.getProviders(true)
        on.mapNotNull { manager.getLastKnownLocation(it) }.filter { ageMs(it) < RECENT_MS && it.hasAccuracy() && it.accuracy <= RADIUS_M }
            .minByOrNull { ageMs(it) }?.let { return it }
        // Whichever knows first: "fused" (Android 12 and up) or Wi-Fi, and GPS only when there's neither.
        val ask = listOf("fused", LocationManager.NETWORK_PROVIDER).filter { it in on }.ifEmpty { on.filter { it == LocationManager.GPS_PROVIDER } }
        if (ask.isEmpty()) return null
        return suspendCancellableCoroutine { waiting ->
            val cancel = CancellationSignal()
            waiting.invokeOnCancellation { cancel.cancel() }
            var left = ask.size
            for (provider in ask) {
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) { fix ->
                    left--
                    if (waiting.isActive && (fix != null || left == 0)) waiting.resume(fix)
                }
            }
        }
    }

    private fun ageMs(at: Location) = (SystemClock.elapsedRealtimeNanos() - at.elapsedRealtimeNanos) / 1_000_000

    companion object {
        const val RADIUS_M = 150f
        const val TIMEOUT_MS = 3_000L

        /** A position from the last few minutes is as good as asking again. */
        const val RECENT_MS = 5 * 60_000L

        /** A fix vaguer than the radius can't tell home from down the street. */
        fun isHome(metersAway: Float, accuracy: Float) = metersAway <= RADIUS_M && accuracy <= RADIUS_M
    }
}
