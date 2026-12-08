package com.tilelauncher.tv.data

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.view.InputDevice
import androidx.core.content.ContextCompat
import java.net.Inet4Address

/** Connection shown in the launcher's status bar. */
data class NetworkStatus(
    val connected: Boolean,
    val label: String,
    val detail: String,
    val bars: Int
) {
    companion object {
        val Offline = NetworkStatus(false, "Offline", "", 0)
    }
}

data class BluetoothStatus(val available: Boolean, val on: Boolean)

data class DeviceSnapshot(
    val network: NetworkStatus,
    val bluetooth: BluetoothStatus,
    val keyboard: Boolean,
    val mouse: Boolean
)

/**
 * Reads the bits of hardware state the status bar shows. Nothing here needs a
 * privileged permission: network state is install-time, and Bluetooth state needs
 * BLUETOOTH_CONNECT on Android 12+ only (guarded, degrades to "unknown").
 */
object DeviceStatus {

    fun snapshot(context: Context): DeviceSnapshot = DeviceSnapshot(
        network = network(context),
        bluetooth = bluetooth(context),
        keyboard = inputDevices().any { device ->
            !device.isVirtual &&
                (device.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
        },
        mouse = inputDevices().any { device ->
            !device.isVirtual && (
                (device.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
                    (device.sources and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD
                )
        }
    )

    private fun network(context: Context): NetworkStatus {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatus.Offline
        val active = runCatching { manager.activeNetwork }.getOrNull()
            ?: return NetworkStatus.Offline
        val caps = runCatching { manager.getNetworkCapabilities(active) }.getOrNull()
            ?: return NetworkStatus.Offline
        val link = runCatching { manager.getLinkProperties(active) }.getOrNull()
        val ip = link?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }
            ?.address?.hostAddress

        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val (bars, percent) = wifiSignal(context)
                NetworkStatus(
                    connected = true,
                    label = "Wi-Fi",
                    detail = if (percent >= 0) "$percent%" else ip.orEmpty(),
                    bars = bars
                )
            }

            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkStatus(
                connected = true,
                label = "Ethernet",
                detail = link?.interfaceName ?: ip.orEmpty(),
                bars = 3
            )

            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkStatus(
                connected = true,
                label = "Mobile",
                detail = ip.orEmpty(),
                bars = 2
            )

            else -> NetworkStatus(
                connected = true,
                label = "Connected",
                detail = link?.interfaceName ?: ip.orEmpty(),
                bars = 2
            )
        }
    }

    /** Returns signal bars (1–3) and an approximate percentage, or (-1, -1). */
    private fun wifiSignal(context: Context): Pair<Int, Int> {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return -1 to -1
        val rssi = runCatching { wifi.connectionInfo.rssi }.getOrDefault(Int.MIN_VALUE)
        if (rssi == Int.MIN_VALUE || rssi <= -100) return -1 to -1
        val percent = (((rssi + 100) * 100) / 60).coerceIn(0, 100)
        val bars = when {
            rssi >= -58 -> 3
            rssi >= -72 -> 2
            else -> 1
        }
        return bars to percent
    }

    private fun bluetooth(context: Context): BluetoothStatus {
        val adapter = runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()
            ?: return BluetoothStatus(false, false)
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return BluetoothStatus(true, false)
        val on = runCatching { adapter.isEnabled }.getOrDefault(false)
        return BluetoothStatus(true, on)
    }

    private fun inputDevices(): List<InputDevice> =
        InputDevice.getDeviceIds().toList().mapNotNull { id ->
            runCatching { InputDevice.getDevice(id) }.getOrNull()
        }
}
