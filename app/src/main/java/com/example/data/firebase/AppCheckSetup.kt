package com.example.data.firebase

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val BUNDLED_AISTUDIO_PROJECT_ID = "gen-lang-client-0021494217"
private const val BUNDLED_AISTUDIO_RECAPTCHA_KEY = "6LdcyzUuAAAAAGZfIX2q48Iq5sFHGkHnb-WNyoCk"

@SuppressLint("ApplySharedPref")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() ensures debug token is stored before DebugAppCheckProviderFactory reads it
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val activeProjectId = runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull().orEmpty()
            val siteKey = context.resolveOptionalStringResource("recaptcha_site_key")
            val isMismatchedBundledKey = siteKey == BUNDLED_AISTUDIO_RECAPTCHA_KEY &&
                activeProjectId.isNotBlank() &&
                activeProjectId != BUNDLED_AISTUDIO_PROJECT_ID

            when {
                isMismatchedBundledKey -> {
                    Log.w(
                        TAG,
                        "Skipping bundled reCAPTCHA site key because active Firebase project ($activeProjectId) " +
                            "differs from $BUNDLED_AISTUDIO_PROJECT_ID. Provide RECAPTCHA_SITE_KEY for $activeProjectId if App Check is enforced."
                    )
                }
                !siteKey.isNullOrBlank() -> {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for project $activeProjectId.")
                }
                else -> {
                    Log.e(TAG, "recaptcha_site_key resource string is blank or missing.")
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
