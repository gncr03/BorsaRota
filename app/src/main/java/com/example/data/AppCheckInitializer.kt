package com.example.data

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Ensures the default [FirebaseApp] is initialized. Falls back to resolving the
 * google-services string resources directly against `context.packageName` if
 * `FirebaseOptions.fromResource(context)` returns null.
 */
fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }
    FirebaseApp.initializeApp(appContext)?.let { return it }

    val res = appContext.resources
    val pkg = appContext.packageName
    fun readStringRes(name: String): String? {
        val id = res.getIdentifier(name, "string", pkg)
        return if (id != 0) res.getString(id).trim().takeIf { it.isNotEmpty() } else null
    }

    val appId = readStringRes("google_app_id")
    val apiKey = readStringRes("google_api_key")
    if (appId == null || apiKey == null) {
        Log.e(
            TAG,
            "FirebaseApp could not be initialized for $pkg: google_app_id or google_api_key string resource is missing (app/google-services.json was not bundled into this APK build)."
        )
        return null
    }

    val optionsBuilder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)
    readStringRes("project_id")?.let { optionsBuilder.setProjectId(it) }
    readStringRes("gcm_defaultSenderId")?.let { optionsBuilder.setGcmSenderId(it) }
    readStringRes("google_storage_bucket")?.let { optionsBuilder.setStorageBucket(it) }

    return FirebaseApp.initializeApp(appContext, optionsBuilder.build())
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure FirebaseApp is initialized
        val firebaseApp = ensureFirebaseInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "Skipping App Check setup because default FirebaseApp could not be initialized.")
            return
        }

        if (BuildConfig.DEBUG) {
            // 2. Debug: Read debug token from Intent extra
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // CRITICAL: MUST use synchronous commit() instead of apply() so the secret
                // is persisted before DebugAppCheckProviderFactory reads it.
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
            // 3. Release: Look up recaptcha_site_key safely without throwing Resources.NotFoundException
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
