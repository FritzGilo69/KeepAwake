package com.ng.keepawake.service

/** Tracks the most recently resumed package and clears it when that package backgrounds. */
internal class ForegroundAppTracker {
    var foregroundPackage: String? = null
        private set

    fun onForeground(packageName: String?) {
        if (!packageName.isNullOrBlank()) foregroundPackage = packageName
    }

    fun onBackground(packageName: String?) {
        if (!packageName.isNullOrBlank() && foregroundPackage == packageName) {
            foregroundPackage = null
        }
    }
}
