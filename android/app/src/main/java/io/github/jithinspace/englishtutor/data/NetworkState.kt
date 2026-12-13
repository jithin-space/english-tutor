package io.github.jithinspace.englishtutor.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Whether the phone has a network with internet access right now. */
fun interface NetworkState {
    fun isOnline(): Boolean
}

class AndroidNetworkState
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : NetworkState {
        override fun isOnline(): Boolean {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
