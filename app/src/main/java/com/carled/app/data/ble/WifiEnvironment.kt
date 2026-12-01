package com.carled.app.data.ble

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

/**
 * Permission(s) needed to read the phone's currently-connected Wi-Fi SSID.
 * Android has gated SSID access behind location permission since API 27 (an
 * SSID can reveal physical location); API 33 adds NEARBY_WIFI_DEVICES as an
 * alternative. Both are requested together so whichever the OS version
 * actually honors is covered — see AndroidManifest note below this file.
 */
fun wifiSsidPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33) {
    arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.ACCESS_FINE_LOCATION)
} else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

// NEARBY_WIFI_DEVICES does not unredact the connected SSID; only fine location does.
fun hasWifiSsidPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

fun isLocationEnabled(context: Context): Boolean {
    val location = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return LocationManagerCompat.isLocationEnabled(location)
}

enum class SsidBand { HAS_2_4_GHZ, ONLY_5_GHZ, NOT_SEEN }

/**
 * Uses the phone's last Wi-Fi scan to tell whether [ssid] broadcasts on 2.4 GHz,
 * which the ESP32 requires. NOT_SEEN (hidden network, no permission, stale scan)
 * means "can't tell" and should not block the user.
 */
fun ssidBand(context: Context, ssid: String): SsidBand {
    if (!hasWifiSsidPermission(context)) return SsidBand.NOT_SEEN
    val results = runCatching {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifi?.scanResults.orEmpty()
    }.getOrDefault(emptyList())
    @Suppress("DEPRECATION")
    val frequencies = results.filter { it.SSID == ssid }.map { it.frequency }
    return when {
        frequencies.isEmpty() -> SsidBand.NOT_SEEN
        frequencies.any { it in 2400..2500 } -> SsidBand.HAS_2_4_GHZ
        else -> SsidBand.ONLY_5_GHZ
    }
}

/**
 * SSID of the Wi-Fi network the phone is currently connected to, or null if
 * the phone isn't on Wi-Fi, permission is missing, or (pre-API 31) location
 * services are off — all conditions under which Android itself withholds the
 * real SSID and returns a placeholder instead.
 *
 * HARD LIMIT: this can only ever return the network NAME. There is no
 * Android API, at any permission level, that exposes a saved network's
 * password back to an app — that's an OS security boundary, not something
 * this function is missing. The user must still type the Wi-Fi password.
 */
fun currentWifiSsid(context: Context): String? {
    if (!hasWifiSsidPermission(context) || !isLocationEnabled(context)) return null

    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return null
    val network = connectivityManager.activeNetwork ?: return null
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return null
    if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

    // On API 31+ getNetworkCapabilities() always redacts the SSID in transportInfo
    // (only a NetworkCallback with FLAG_INCLUDE_LOCATION_INFO gets it). The
    // deprecated WifiManager.connectionInfo still returns it with fine location.
    val wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT in 29..30) {
        capabilities.transportInfo as? WifiInfo
    } else {
        // Called during composition: never let a system-service SecurityException crash the screen.
        runCatching {
            @Suppress("DEPRECATION")
            (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.connectionInfo
        }.getOrNull()
    }

    val rawSsid = wifiInfo?.ssid ?: return null
    if (rawSsid.isBlank() || rawSsid == WifiManager.UNKNOWN_SSID) return null
    return rawSsid.trim('"')
}