package dev.pschmitt.jellyfin.work

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** The device's default network, as far as the download settings care. */
data class NetworkState(val metered: Boolean, val roaming: Boolean)

/**
 * The current [network] (null when offline) together with the download settings that decide whether
 * it may be used - the same meaning as DownloadManager's setAllowedOverMetered/Roaming, which the
 * external subtitle downloads use.
 */
data class DownloadNetwork(
    val network: NetworkState?,
    val overMetered: Boolean,
    val whenRoaming: Boolean,
) {
    /** [anyNetwork]: the user started this download explicitly despite the settings. */
    fun allows(anyNetwork: Boolean = false): Boolean =
        network != null &&
            (anyNetwork || ((overMetered || !network.metered) && (whenRoaming || !network.roaming)))
}

/** Follows the default network and the two download settings. */
@Singleton
class DownloadNetworkMonitor
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val appPreferences: AppPreferences,
) {
    val state: Flow<DownloadNetwork> =
        callbackFlow {
                val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
                val lock = Any()
                var network =
                    connectivityManager
                        .getNetworkCapabilities(connectivityManager.activeNetwork)
                        ?.toNetworkState()

                // Network callbacks and preference changes arrive on different threads.
                fun send(update: () -> Unit = {}) {
                    synchronized(lock) {
                        update()
                        trySend(
                            DownloadNetwork(
                                network = network,
                                overMetered =
                                    appPreferences.getValue(appPreferences.downloadOverMobileData),
                                whenRoaming =
                                    appPreferences.getValue(appPreferences.downloadWhenRoaming),
                            )
                        )
                    }
                }

                val networkCallback =
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onCapabilitiesChanged(
                            changed: Network,
                            capabilities: NetworkCapabilities,
                        ) = send { network = capabilities.toNetworkState() }

                        override fun onLost(lost: Network) = send { network = null }
                    }
                val preferenceListener =
                    SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                        send()
                    }

                send()
                connectivityManager.registerDefaultNetworkCallback(networkCallback)
                appPreferences.sharedPreferences.registerOnSharedPreferenceChangeListener(
                    preferenceListener
                )
                awaitClose {
                    connectivityManager.unregisterNetworkCallback(networkCallback)
                    appPreferences.sharedPreferences.unregisterOnSharedPreferenceChangeListener(
                        preferenceListener
                    )
                }
            }
            .conflate()

    private fun NetworkCapabilities.toNetworkState() =
        NetworkState(
            metered = !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            roaming =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING),
        )
}
