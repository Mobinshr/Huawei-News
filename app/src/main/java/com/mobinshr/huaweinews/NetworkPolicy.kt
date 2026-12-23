package com.mobinshr.huaweinews

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Runtime check for Android's network cost classification.
 * UNMETERED is intentionally described as "non-metered", not strictly Wi-Fi.
 */
object NetworkPolicy {
    fun isCurrentNetworkUnmetered(context: Context): Boolean {
        val connectivity = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

/** Pure rules kept separate so data-use decisions can be unit tested without Android services. */
object NetworkRules {
    fun canLoadImages(
        imagesEnabled: Boolean,
        onlyOnUnmetered: Boolean,
        isUnmetered: Boolean
    ): Boolean = imagesEnabled && (!onlyOnUnmetered || isUnmetered)

    fun canUseOnlineTranslation(
        fallbackEnabled: Boolean,
        onlyOnUnmetered: Boolean,
        isUnmetered: Boolean
    ): Boolean = fallbackEnabled && (!onlyOnUnmetered || isUnmetered)
}
