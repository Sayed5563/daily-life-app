package app.dailylife.setup

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.ui.locale
import java.io.IOException
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Finds where the user is. Both calls return null when nothing usable is found. */
interface LocationFinder {
    suspend fun current(): Place?
    suspend fun search(text: String): Place?

    /** The name of [place] in [lang], or null when the phone cannot tell (no geocoder, offline). */
    suspend fun nameIn(place: Place, lang: Lang): String? = null
}

/**
 * Uses the phone's coarse location and its built-in [Geocoder]; nothing leaves the phone through this app
 * (the app has no INTERNET permission).
 */
class AndroidLocationFinder(context: Context) : LocationFinder {
    private val context = context.applicationContext

    override suspend fun current(): Place? {
        val location = locate() ?: return null
        val address = reverse(location.latitude, location.longitude)
        val name = address?.let { placeName(it) } ?: roundedName(location.latitude, location.longitude)
        return Place(name, Coordinates(location.latitude, location.longitude), ZoneId.systemDefault())
    }

    override suspend fun search(text: String): Place? {
        val address = forward(text) ?: return null
        if (!address.hasLatitude() || !address.hasLongitude()) return null
        val name = placeName(address) ?: text.trim()
        return Place(name, Coordinates(address.latitude, address.longitude), ZoneId.systemDefault())
    }

    override suspend fun nameIn(place: Place, lang: Lang): String? {
        val (lat, lng) = place.coordinates.latitude to place.coordinates.longitude
        // The same name looked up again in the other language, if it still lands on the same place; otherwise the spot itself.
        val byName = forward(place.name, lang.locale)?.takeIf {
            it.hasLatitude() && it.hasLongitude() && abs(it.latitude - lat) < SAME_PLACE_DEG && abs(it.longitude - lng) < SAME_PLACE_DEG
        }
        return byName?.let { placeName(it) } ?: reverse(lat, lng, lang.locale)?.let { placeName(it) }
    }

    private fun placeName(a: Address): String? = a.locality ?: a.subAdminArea

    private fun roundedName(lat: Double, lng: Double) = String.format(Locale.ROOT, "%.2f, %.2f", lat, lng)

    @SuppressLint("MissingPermission") // checked just below
    private suspend fun locate(): Location? {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return try {
            val fresh = if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                withTimeoutOrNull(LOCATE_TIMEOUT_MS) { freshFix(manager) }
            } else {
                null
            }
            fresh
                ?: manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        } catch (e: SecurityException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun freshFix(manager: LocationManager): Location? = suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        LocationManagerCompat.getCurrentLocation(
            manager,
            LocationManager.NETWORK_PROVIDER,
            signal,
            ContextCompat.getMainExecutor(context),
        ) { location -> if (cont.isActive) cont.resume(location) }
    }

    private suspend fun reverse(lat: Double, lng: Double, locale: Locale = Locale.getDefault()): Address? =
        withTimeoutOrNull(LOCATE_TIMEOUT_MS) { reverseUnbounded(lat, lng, locale) }

    private suspend fun forward(text: String, locale: Locale = Locale.getDefault()): Address? =
        withTimeoutOrNull(LOCATE_TIMEOUT_MS) { forwardUnbounded(text, locale) }

    private suspend fun reverseUnbounded(lat: Double, lng: Double, locale: Locale): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, locale)
        return if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
                } catch (e: IOException) {
                    null
                }
            }
        }
    }

    private suspend fun forwardUnbounded(text: String, locale: Locale): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, locale)
        return if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocationName(text, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(text, 1)?.firstOrNull()
                } catch (e: IOException) {
                    null
                }
            }
        }
    }

    private companion object {
        const val LOCATE_TIMEOUT_MS = 10_000L
        const val SAME_PLACE_DEG = 0.3
    }
}
