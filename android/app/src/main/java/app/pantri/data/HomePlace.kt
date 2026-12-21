package app.pantri.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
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
        // "fused" (Android 12 and up) answers quickest indoors.
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in on } ?: return null
        return suspendCancellableCoroutine { waiting ->
            val cancel = CancellationSignal()
            waiting.invokeOnCancellation { cancel.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) {
                if (waiting.isActive) waiting.resume(it)
            }
        }
    }

    companion object {
        const val RADIUS_M = 150f
        const val TIMEOUT_MS = 2_000L

        /** A fix vaguer than the radius can't tell home from down the street. */
        fun isHome(metersAway: Float, accuracy: Float) = metersAway <= RADIUS_M && accuracy <= RADIUS_M
    }
}
