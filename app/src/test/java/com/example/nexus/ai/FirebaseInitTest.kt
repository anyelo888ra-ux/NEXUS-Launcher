package com.example.nexus.ai

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseInitTest {

    @Test
    fun firebaseInitializationMatchesBundledConfiguration() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hasConfig = hasBundledFirebaseConfig(context)

        if (hasConfig) {
            val options = FirebaseOptions.fromResource(context)
            assertNotNull("FirebaseOptions.fromResource(context) should not be null", options)
            assertEquals("gen-lang-client-0494325858", options?.projectId)
            assertEquals("1:834351046434:android:dc155e133de93433014f7b", options?.applicationId)

            val app = ensureFirebaseAppInitialized(context)
            assertNotNull("FirebaseApp should initialize cleanly", app)
            assertTrue(FirebaseApp.getApps(context).isNotEmpty())
        } else {
            // When built without google-services.json (e.g., an external fork/CI without secrets),
            // initialization must return null gracefully and surface a clear diagnostic message.
            val app = ensureFirebaseAppInitialized(context)
            assertNull(app)

            val repo = NexusGeminiRepository(context)
            val err = runCatching {
                runBlocking {
                    repo.streamReply(
                        history = emptyList(),
                        userPrompt = "Hola",
                        onPartialText = { _, _ -> }
                    )
                }
            }.exceptionOrNull()
            assertTrue(err is IllegalStateException)
            assertTrue(err?.message.orEmpty().contains("google-services.json"))
        }
    }

    @Test
    fun configureAppCheckHandlesDebugTokenSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launchIntent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "debug-token-nexus-123")

        configureAppCheck(context, launchIntent)

        if (hasBundledFirebaseConfig(context)) {
            val app = FirebaseApp.getInstance()
            val prefs = context.getSharedPreferences(
                "com.google.firebase.appcheck.debug.store.${app.persistenceKey}",
                Context.MODE_PRIVATE
            )
            assertEquals(
                "debug-token-nexus-123",
                prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
            )
        }
    }
}
