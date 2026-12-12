package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.atomic.AtomicBoolean

fun isDeviceOnline(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return true
    val active = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(active) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * Reactively tracks whether the device currently has an internet connection.
 */
@Composable
fun rememberIsDeviceOnline(): Boolean {
    val context = LocalContext.current.applicationContext
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var isOnline by remember { mutableStateOf(isDeviceOnline(context)) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@DisposableEffect onDispose {}
        isOnline = isDeviceOnline(context)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mainHandler.post { isOnline = isDeviceOnline(context) }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                mainHandler.post { isOnline = online || isDeviceOnline(context) }
            }

            override fun onLost(network: Network) {
                mainHandler.post { isOnline = isDeviceOnline(context) }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }
    return isOnline
}

/**
 * Observes live connectivity changes and invokes [onNetworkRestored] on the main
 * thread whenever the device transitions from offline to online.
 */
@Composable
fun ObserveNetworkRestored(onNetworkRestored: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val latestCallback by rememberUpdatedState(onNetworkRestored)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val wasOffline = remember { AtomicBoolean(!isDeviceOnline(context)) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@DisposableEffect onDispose {}

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (wasOffline.compareAndSet(true, false)) {
                    mainHandler.post { latestCallback() }
                }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (online && wasOffline.compareAndSet(true, false)) {
                    mainHandler.post { latestCallback() }
                }
            }

            override fun onLost(network: Network) {
                if (!isDeviceOnline(context)) {
                    wasOffline.set(true)
                }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }
}
