package com.guri.core.network

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assume.assumeTrue
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.atomic.AtomicInteger

/**
 * One signed-in "phone" talking to the Firebase emulators: its own FirebaseApp, so a test can have
 * several users at once, each with its own anonymous account.
 *
 * The emulators are started by `firebase emulators:exec` (the "Firebase code tests" part of the root
 * README), which sets FIRESTORE_EMULATOR_HOST and the others; without them these tests are skipped,
 * so `./gradlew test` still works anywhere. The emulators enforce the real rules from firebase/.
 */
class FirebaseEmulator private constructor(val app: FirebaseApp) {

    val auth: FirebaseAuth = FirebaseAuth.getInstance(app).apply { useEmulator(AUTH.host, AUTH.port) }
    val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(app).apply { useEmulator(FIRESTORE.host, FIRESTORE.port) }
    val database: FirebaseDatabase = FirebaseDatabase.getInstance(app).apply { useEmulator(DATABASE.host, DATABASE.port) }
    val storage: FirebaseStorage = FirebaseStorage.getInstance(app).apply { useEmulator(STORAGE.host, STORAGE.port) }

    val uid: String get() = requireNotNull(auth.currentUser).uid

    companion object {
        const val PROJECT_ID = "demo-guri-canvas"

        private data class Host(val host: String, val port: Int)

        private fun hostOf(variable: String): Host {
            val value = System.getenv(variable)
            assumeTrue("$variable not set: run these tests with the Firebase emulators", value != null)
            val (host, port) = value!!.substringAfterLast("//").split(":")
            return Host(host, port.toInt())
        }

        private val AUTH by lazy { hostOf("FIREBASE_AUTH_EMULATOR_HOST") }
        private val FIRESTORE by lazy { hostOf("FIRESTORE_EMULATOR_HOST") }
        private val DATABASE by lazy { hostOf("FIREBASE_DATABASE_EMULATOR_HOST") }
        private val STORAGE by lazy { hostOf("FIREBASE_STORAGE_EMULATOR_HOST") }

        private val appCount = AtomicInteger()
        private val liveApps = mutableListOf<FirebaseApp>()

        /** Skips the calling test unless the emulators are running. */
        fun assumeRunning() {
            AUTH; FIRESTORE; DATABASE; STORAGE
        }

        /**
         * Runs a test body against the emulators. Firebase hands some results to Android's main
         * thread, which under Robolectric only moves when the test drives it, so the body runs on a
         * background thread while this one keeps the main looper going. A plain runBlocking on the
         * test thread waits forever for the first sign-in.
         */
        fun runOnEmulators(timeoutMillis: Long = 60_000, body: suspend CoroutineScope.() -> Unit) {
            assumeRunning()
            val test = CoroutineScope(Dispatchers.IO).async { body() }
            val mainLooper = shadowOf(Looper.getMainLooper())
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (!test.isCompleted) {
                mainLooper.idle()
                if (System.currentTimeMillis() > deadline) {
                    test.cancel()
                    throw AssertionError("timed out after $timeoutMillis ms: are the emulators running?")
                }
                Thread.sleep(5)
            }
            try {
                runBlocking { test.await() } // rethrows the body's failure
            } finally {
                // One test's phones mustn't linger into the next: each holds connections and threads.
                synchronized(liveApps) { liveApps.toList().also { liveApps.clear() } }.forEach { runCatching { it.delete() } }
            }
        }

        /** A new user, signed in anonymously, as the app does. */
        suspend fun signedInUser(): FirebaseEmulator =
            newPhone().also { it.auth.signInAnonymously().await() }

        /** A new phone with nobody signed in yet. */
        fun newPhone(): FirebaseEmulator {
            assumeRunning()
            val options = FirebaseOptions.Builder()
                .setProjectId(PROJECT_ID)
                .setApplicationId("1:000000000000:android:0000000000000000")
                .setApiKey("fake-api-key")
                .setDatabaseUrl("https://$PROJECT_ID-default-rtdb.firebaseio.com")
                .setStorageBucket("$PROJECT_ID.appspot.com")
                .build()
            val app = FirebaseApp.initializeApp(
                RuntimeEnvironment.getApplication(), options, "user-${appCount.incrementAndGet()}"
            )
            synchronized(liveApps) { liveApps += app }
            return FirebaseEmulator(app)
        }
    }
}
