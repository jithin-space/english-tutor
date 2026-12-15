package io.github.jithinspace.englishtutor.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Facts sent with every request so the server's performance view can tell sessions apart. */
interface RequestInfo {
    fun appVersion(): String

    /** One of wifi, cellular, ethernet, other or none. */
    fun networkType(): String

    /** Maker and model of the phone, for feedback. */
    fun deviceModel(): String
}

class AndroidRequestInfo
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : RequestInfo {
        override fun appVersion(): String =
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                .getOrNull()
                ?.take(MAX_HEADER)
                ?: "unknown"

        override fun deviceModel(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(MAX_MODEL)

        override fun networkType(): String {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return "other"
            val active = manager.getNetworkCapabilities(manager.activeNetwork) ?: return "none"
            // Behind a VPN (Tailscale, NetBird) the active network is the VPN: report the network under it.
            val capabilities =
                if (active.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) underlying(manager) ?: active else active
            return when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            }
        }

        private fun underlying(manager: ConnectivityManager): NetworkCapabilities? =
            manager.allNetworks
                .mapNotNull(manager::getNetworkCapabilities)
                .firstOrNull {
                    it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                }

        private companion object {
            const val MAX_HEADER = 32
            const val MAX_MODEL = 64
        }
    }
