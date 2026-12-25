package com.dadplayer.testing

import android.os.Looper
import androidx.media3.test.utils.robolectric.ShadowMediaCodecConfig
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dadplayer.App
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

private const val PATIENCE_MS = 10_000L
private const val STEP_MS = 10L

/** Runs the real app on a simulated phone, with its own databases, files and players. Only the phone and the internet are fake. */
@RunWith(AndroidJUnit4::class)
abstract class AppTest {
    @get:Rule val codecs: ShadowMediaCodecConfig = ShadowMediaCodecConfig.withAllDefaultSupportedCodecs()

    val app: App = ApplicationProvider.getApplicationContext()
    val phone = Phone(app)

    @Before fun startWithoutInternet() = FakeWeb.disconnect()

    /** Background work must not outlive its test, because the next one gets another app. */
    @After fun closeTheApp() {
        val work = app.scope.coroutineContext.job
        app.scope.cancel()
        waitUntil("the app stops working") { work.children.none() }
        app.db.close()
        app.podcastDb.close()
    }

    /** Lets [ms] of the phone's time go by. */
    fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Lets time go by until [condition] holds, while the other threads work. */
    fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + PATIENCE_MS * 1_000_000
        while (!condition()) {
            if (System.nanoTime() > deadline) throw AssertionError("Still waiting until $what")
            advance(STEP_MS)
            Thread.sleep(1)
        }
    }

    /** The first value of [flow] that meets [condition]. */
    fun <T : Any> waitFor(flow: Flow<T?>, condition: (T) -> Boolean = { true }): T = await { flow.filterNotNull().first(condition) }

    /** Runs a suspending [action] while the main thread keeps working, as in the app. */
    fun <T> await(action: suspend CoroutineScope.() -> T): T {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val result = scope.async(block = action)
        waitUntil("the action ends") { result.isCompleted }
        return runBlocking { result.await().also { scope.coroutineContext.job.cancelAndJoin() } }
    }
}
