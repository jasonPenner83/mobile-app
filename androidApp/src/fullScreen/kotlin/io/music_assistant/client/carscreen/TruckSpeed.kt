package io.music_assistant.client.carscreen

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL

/** Truck speed from aa-proxy-rs on the Pi, over the Pi's own Wi-Fi network. */
internal object TruckSpeed {
    private const val SPEED_URL = "http://10.0.0.1/speed"
    private const val PI_SUBNET = "10.0.0."
    private const val TIMEOUT_MS = 1_500

    /** km/h, or null when there is no reading. Blocking. */
    fun readKmh(context: Context): Double? = runCatching {
        val network = piNetwork(context) ?: return null
        val connection = network.openConnection(URL(SPEED_URL)) as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            // {"speed": <metres per second x 1000>}
            JSONObject(body).optDouble("speed").takeUnless { it.isNaN() }?.let { it / 1000.0 * 3.6 }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun piNetwork(context: Context): Network? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        return manager.allNetworks.firstOrNull { network ->
            manager.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                manager.getLinkProperties(network)?.linkAddresses.orEmpty().any {
                    val address = it.address
                    address is Inet4Address && address.hostAddress?.startsWith(PI_SUBNET) == true
                }
        }
    }
}
