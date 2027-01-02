package com.example.nexus.ai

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

internal fun hasBundledFirebaseConfig(context: Context): Boolean {
    val appCtx = context.applicationContext ?: context
    val resId = appCtx.resources.getIdentifier("google_app_id", "string", appCtx.packageName)
    if (resId == 0) return false
    return runCatching { appCtx.getString(resId).isNotBlank() }.getOrDefault(false)
}

internal fun ensureFirebaseAppInitialized(context: Context): FirebaseApp? {
    val appCtx = context.applicationContext ?: context
    FirebaseApp.getApps(appCtx).firstOrNull()?.let { return it }

    val defaultInit = runCatching { FirebaseApp.initializeApp(appCtx) }.getOrNull()
    if (defaultInit != null) return defaultInit

    val fallbackOptions = buildFirebaseOptionsFromResources(appCtx)
        ?: FirebaseOptions.fromResource(appCtx)
    if (fallbackOptions == null) {
        Log.e(TAG, "Missing google_app_id / google-services.json resources in package ${appCtx.packageName}.")
        return null
    }
    return runCatching { FirebaseApp.initializeApp(appCtx, fallbackOptions) }
        .onFailure { Log.e(TAG, "Explicit FirebaseApp.initializeApp(context, options) failed", it) }
        .getOrNull()
        ?: FirebaseApp.getApps(appCtx).firstOrNull()
}

private fun buildFirebaseOptionsFromResources(context: Context): FirebaseOptions? {
    fun readStringRes(name: String): String? {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        if (id == 0) return null
        return runCatching { context.getString(id) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    val appId = readStringRes("google_app_id") ?: return null
    val apiKey = readStringRes("google_api_key") ?: return null
    val builder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)

    readStringRes("project_id")?.let { builder.setProjectId(it) }
    readStringRes("gcm_defaultSenderId")?.let { builder.setGcmSenderId(it) }
    readStringRes("google_storage_bucket")?.let { builder.setStorageBucket(it) }
    readStringRes("firebase_database_url")?.let { builder.setDatabaseUrl(it) }
    readStringRes("ga_trackingId")?.let { builder.setGaTrackingId(it) }
    return builder.build()
}

fun configureAppCheck(context: Context, intent: Intent?) {
    val appCtx = context.applicationContext ?: context
    try {
        val app = ensureFirebaseAppInitialized(appCtx)
        if (app == null) {
            Log.e(TAG, "Skipping App Check setup because default FirebaseApp is not available.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = app.persistenceKey
                val prefs = appCtx.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() ensures the debug secret is persisted before provider init.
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
            val resId = appCtx.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                appCtx.packageName
            )
            if (resId != 0) {
                val siteKey = appCtx.getString(resId)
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
