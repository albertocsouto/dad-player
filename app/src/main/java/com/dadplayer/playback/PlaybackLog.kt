package com.dadplayer.playback

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.usage.UsageStatsManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.content.edit
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A log of everything that affects playback: plays and pauses with their cause, the audio focus, the outputs, the foreground
 * services, and how the process ended the last time. The user can read and share it from the settings, to find out why the
 * music stopped without connecting the phone to a computer.
 */
object PlaybackLog {
    private const val MAX_LINES = 2000
    private const val FILE_NAME = "playback.log"
    private const val OLD_FILE_NAME = "registro.txt"
    private const val TAG = "DadPlayer"
    private val io = Executors.newSingleThreadExecutor()
    private val time = SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT)
    private var file: File? = null
    private var written = 0

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines

    fun open(context: Context) {
        val f = File(context.filesDir, FILE_NAME)
        file = f
        io.execute {
            if (!f.exists()) File(context.filesDir, OLD_FILE_NAME).renameTo(f)
            val old = if (f.exists()) f.readLines().takeLast(MAX_LINES) else emptyList()
            written = old.size
            _lines.value = old + _lines.value
        }
    }

    fun add(text: String) {
        val line = "${time.format(Date())}  $text"
        Log.i(TAG, text)
        io.execute { append(line) }
    }

    /** Writes on the calling thread. For crashes, because the process is about to die. */
    fun addNow(text: String) {
        val line = "${time.format(Date())}  $text"
        Log.e(TAG, text)
        synchronized(this) { file?.appendText("$line\n") }
    }

    fun clear() = io.execute {
        _lines.value = emptyList()
        written = 0
        synchronized(this) { file?.writeText("") }
    }

    private fun append(line: String) {
        val all = (_lines.value + line).takeLast(MAX_LINES)
        _lines.value = all
        synchronized(this) {
            val f = file ?: return
            val fileIsTooLong = ++written > MAX_LINES * 2
            if (fileIsTooLong) {
                f.writeText(all.joinToString("\n", postfix = "\n"))
                written = all.size
            } else {
                f.appendText("$line\n")
            }
        }
    }

    /** Logs how the last process ended, and the settings of the phone that may stop playback. */
    fun logStart(context: Context) {
        val am = context.getSystemService(ActivityManager::class.java)
        val prefs = context.getSharedPreferences("log", Context.MODE_PRIVATE)
        val seen = prefs.getLong("exitSeen", 0)
        val exits = am.getHistoricalProcessExitReasons(null, 0, 10).filter { it.timestamp > seen }.sortedBy { it.timestamp }
        for (e in exits) {
            add(
                "Previous run: ended at ${time.format(Date(e.timestamp))}: ${exitReason(e.reason)}" +
                    (e.description?.let { " ($it)" } ?: "") + ", while ${importance(e.importance)}",
            )
        }
        exits.maxOfOrNull { it.timestamp }?.let { prefs.edit { putLong("exitSeen", it) } }
        val power = context.getSystemService(PowerManager::class.java)
        val bucket = context.getSystemService(UsageStatsManager::class.java).appStandbyBucket
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        add(
            "App $version starts on Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MODEL}. Battery: " +
                listOfNotNull(
                    if (am.isBackgroundRestricted) "RESTRICTED in the background" else null,
                    if (power.isIgnoringBatteryOptimizations(context.packageName)) "not optimised" else "optimised",
                    if (power.isPowerSaveMode) "battery saver on" else null,
                    "bucket ${bucketName(bucket)}",
                ).joinToString(", "),
        )
    }

    fun importanceNow(): String {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return importance(info.importance)
    }

    fun importance(value: Int) = when (value) {
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "on screen"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE -> "with a foreground service"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "visible"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE -> "perceptible"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "in the background with a service, NOT in the foreground"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED -> "in the background, asleep"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_GONE -> "closed"
        else -> "importance $value"
    }

    internal fun exitReason(reason: Int) = when (reason) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "it exited"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by a signal"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Android closed it to free memory"
        ApplicationExitInfo.REASON_CRASH -> "ERROR (exception)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native ERROR"
        ApplicationExitInfo.REASON_ANR -> "it did not respond (ANR)"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "it failed to start"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "a permission changed"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Android closed it for using too much"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "closed by the user or by an update"
        ApplicationExitInfo.REASON_USER_STOPPED -> "stopped by the user"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "a dependency died"
        ApplicationExitInfo.REASON_OTHER -> "other system reason"
        ApplicationExitInfo.REASON_FREEZER -> "Android froze and closed it"
        ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "the state of the app changed"
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "it was updated"
        else -> "reason $reason"
    }

    private fun bucketName(bucket: Int) = when (bucket) {
        UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "active"
        UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "frequent use"
        UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "frequent"
        UsageStatsManager.STANDBY_BUCKET_RARE -> "rare"
        UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> "RESTRICTED"
        else -> bucket.toString()
    }

    fun describe(d: AudioDeviceInfo?): String {
        if (d == null) return "none"
        val kind = when (d.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "phone earpiece"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE"
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth LE speaker"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth call"
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "wired"
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
            else -> "type ${d.type}"
        }
        val name = d.productName?.toString().orEmpty()
        return if (name.isBlank() || d.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) kind else "$kind \"$name\""
    }
}
