package com.dadplayer.playback

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.PowerManager
import com.dadplayer.testing.AppTest
import java.io.File
import kotlinx.coroutines.job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder

class PlaybackLogTest : AppTest() {
    private val file = File(app.filesDir, "playback.log")
    private val lines get() = PlaybackLog.lines.value.map { it.substringAfter("  ") }
    private fun waitForLine(text: String) = waitUntil("the log says \"$text\"") { lines.any { text in it } }

    @Before fun startEmpty() {
        waitUntil("the app has written how it starts") { app.scope.coroutineContext.job.children.none() }
        PlaybackLog.clear()
        waitUntilWritten()
    }

    /** The log writes in the background, in order. */
    private fun waitUntilWritten() {
        val mark = "mark ${System.nanoTime()}"
        PlaybackLog.add(mark)
        waitForLine(mark)
    }

    @Test fun survivesTheProcess() {
        PlaybackLog.addNow("crash")
        assertTrue("crash\n" in file.readText())
        PlaybackLog.open(app)
        waitForLine("crash")
    }

    @Test fun takesTheNameOfOlderVersions() {
        file.delete()
        File(app.filesDir, "registro.txt").writeText("24/12 10:00:00  old\n")
        PlaybackLog.open(app)
        waitForLine("old")
        assertTrue(file.exists())
        file.delete()
        PlaybackLog.open(app)
        waitUntilWritten()
        assertEquals(1, file.readLines().size)
    }

    @Test fun doesNotGrowForever() {
        repeat(4_100) { PlaybackLog.add("line $it") }
        waitForLine("line 4099")
        assertEquals(2_000, lines.size)
        assertTrue(file.readLines().size < 4_001)
    }

    @Test fun aCrashIsWrittenBeforeTheAppCloses() {
        val handler = Thread.getDefaultUncaughtExceptionHandler()!!
        handler.uncaughtException(Thread.currentThread(), IllegalStateException("boom"))
        val written = file.readText()
        assertTrue(written, "ERROR, the app closes: java.lang.IllegalStateException: boom" in written)
    }

    @Test fun saysHowThePreviousRunsEnded() {
        fun ends(reason: Int, at: Long, details: String) = shadowOf(app.getSystemService(ActivityManager::class.java)).addApplicationExitInfo(
            ApplicationExitInfoBuilder.newBuilder().setReason(reason).setTimestamp(at).setDescription(details)
                .setImportance(RunningAppProcessInfo.IMPORTANCE_CACHED).build(),
        )
        ends(ApplicationExitInfo.REASON_LOW_MEMORY, at = 2_000, details = "cached")
        ends(ApplicationExitInfo.REASON_CRASH, at = 1_000, details = "boom")
        PlaybackLog.logStart(app)
        waitUntilWritten()
        assertEquals(
            listOf(
                "ERROR (exception) (boom), while in the background, asleep",
                "Android closed it to free memory (cached), while in the background, asleep",
            ),
            lines.filter { it.startsWith("Previous run") }.map { it.substringAfter("ended at").substringAfter(": ") },
        )
        PlaybackLog.logStart(app)
        waitUntilWritten()
        assertEquals("each one is told once", 2, lines.count { it.startsWith("Previous run") })
    }

    @Test fun explainsEveryWayToEnd() {
        val known = (1..16).map(PlaybackLog::exitReason)
        assertEquals(16, known.toSet().size)
        assertTrue(known.none { it.startsWith("reason") })
        assertEquals("Android closed it to free memory", PlaybackLog.exitReason(ApplicationExitInfo.REASON_LOW_MEMORY))
        assertEquals("reason 99", PlaybackLog.exitReason(99))
    }

    @Test fun namesTheSettingsThatMayStopPlayback() {
        val power = shadowOf(app.getSystemService(PowerManager::class.java))
        val usage = shadowOf(app.getSystemService(UsageStatsManager::class.java))
        shadowOf(app.getSystemService(ActivityManager::class.java)).setBackgroundRestricted(true)
        power.setIsPowerSaveMode(true)
        power.setIgnoringBatteryOptimizations(app.packageName, true)
        val buckets = mapOf(10 to "active", 20 to "frequent use", 30 to "frequent", 40 to "rare", 45 to "RESTRICTED", 5 to "5")
        for ((bucket, name) in buckets) {
            usage.setCurrentAppStandbyBucket(bucket)
            PlaybackLog.logStart(app)
            waitForLine("RESTRICTED in the background, not optimised, battery saver on, bucket $name")
        }
    }

    @Test fun describesHowAndroidRanksTheApp() {
        val names = listOf(100, 125, 200, 230, 300, 400, 1000, 7).map(PlaybackLog::importance)
        assertEquals("on screen", names.first())
        assertEquals("importance 7", names.last())
        assertEquals(8, names.toSet().size)
    }

    @Test fun describesEveryOutput() {
        val kinds = mapOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to "speaker",
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE to "phone earpiece",
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "Bluetooth",
            AudioDeviceInfo.TYPE_BLE_HEADSET to "Bluetooth LE",
            AudioDeviceInfo.TYPE_BLE_SPEAKER to "Bluetooth LE speaker",
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO to "Bluetooth call",
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "wired",
            AudioDeviceInfo.TYPE_USB_HEADSET to "USB",
            AudioDeviceInfo.TYPE_HDMI to "type 9",
        )
        kinds.forEach { (type, name) -> assertEquals(name, PlaybackLog.describe(phone.device(type, id = 9)).substringBefore(" \"")) }
        assertEquals("none", PlaybackLog.describe(null))
    }

    @Test fun notesTheChangesOfThePhone() {
        PhoneStateLogger.start(app)
        val changes = mapOf(
            Intent.ACTION_SCREEN_OFF to "Screen off",
            Intent.ACTION_SCREEN_ON to "Screen on",
            PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED to "Doze: false",
            PowerManager.ACTION_POWER_SAVE_MODE_CHANGED to "Battery saver: false",
            AudioManager.ACTION_AUDIO_BECOMING_NOISY to "Android warns that audio is about to move to the speaker",
        )
        for ((action, line) in changes) {
            app.sendBroadcast(Intent(action))
            waitForLine(line)
        }
        waitUntilWritten()
        val before = lines.size
        PhoneStateLogger.onReceive(app, Intent("other"))
        waitUntilWritten()
        assertEquals("only the mark", before + 1, lines.size)
        PlaybackLog.clear()
        waitUntil("it's empty") { lines.isEmpty() }
    }
}
