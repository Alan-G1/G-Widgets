package com.marketwidget.rates

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast

/**
 * Launch from a focused, translucent activity, rather than a NoDisplay trampoline
 * or a cached external PendingIntent. Android 14+ restricts background starts.
 * Lens's internal Google-app activities are not a public camera-launch API.
 * No camera, accessibility, or broad package visibility permissions.
 */
class LensActionActivity : Activity() {
    private var dispatched = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(View(this))
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || dispatched || isFinishing) return
        dispatched = true
        try {
            if (!launchLens()) {
                Toast.makeText(this, R.string.search_lens_unavailable, Toast.LENGTH_LONG).show()
            }
        } finally {
            finish()
        }
    }

    private fun launchLens(): Boolean {
        val pm = packageManager
        val launcher = pm.getLaunchIntentForPackage(LENS)
        Log.i(TAG, "User tap; SDK=${Build.VERSION.SDK_INT}; Lens launcher=${launcher?.component}")
        if (launcher != null) {
            try {
                startActivity(launcher)
                Log.i(TAG, "Standalone launcher dispatched")
                return true
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "Standalone launcher not found", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "Standalone launcher refused", e)
            }
        }
        // Documented package launch API (API 33+), independent of package visibility.
        // Opt in only while this user-initiated activity is visible.
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                val sender = pm.getLaunchIntentSenderForPackage(LENS)
                val options = ActivityOptions.makeBasic()
                if (Build.VERSION.SDK_INT >= 36) {
                    options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE)
                } else if (Build.VERSION.SDK_INT >= 34) {
                    options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                }
                startIntentSender(sender, null, 0, 0, 0, options.toBundle())
                Log.i(TAG, "Standalone package IntentSender dispatched")
                return true
            } catch (e: IntentSender.SendIntentException) {
                Log.w(TAG, "Lens package sender failed", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "Lens package sender refused", e)
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "Lens package not launchable", e)
            } catch (e: PackageManager.NameNotFoundException) {
                Log.w(TAG, "Lens package missing", e)
            }
        }
        Log.w(TAG, "No supported standalone Lens launcher; no private Google activity or store launched")
        return false
    }

    companion object {
        internal const val TAG = "GSearchLens"
        private const val LENS = "com.google.ar.lens"
    }
}
