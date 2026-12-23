package com.example.auth

import android.content.Context
import android.util.Log
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

private const val TAG = "PlayServicesCheck"

/**
 * Runtime detection for Google Play Services (GMS).
 *
 * Returns `false` cleanly on Amazon Fire TV / Firestick, de-Googled ROMs, or any device where
 * Google Play Services is missing, disabled, or unavailable, without ever throwing.
 */
object PlayServicesAvailability {
    @Volatile
    internal var testOverride: Boolean? = null

    fun isAvailable(context: Context): Boolean {
        testOverride?.let { return it }
        return try {
            val status = GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context.applicationContext)
            status == ConnectionResult.SUCCESS
        } catch (t: Throwable) {
            Log.i(TAG, "Google Play Services unavailable on this device: ${t.message}")
            false
        }
    }
}
