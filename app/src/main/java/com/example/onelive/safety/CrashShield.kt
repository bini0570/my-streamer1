package com.example.onelive.safety

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

object CrashShield {
    private const val TAG = "OneLiveCrashShield"
    private const val LOG_FILE = "onelive_last_crash.txt"
    private const val COOLDOWN_PREF = "onelive_crash_guard"
    private const val KEY_LAST_CRASH_MS = "last_fatal_ms"

    @Volatile
    private var installed = false

    val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Safely absorbed coroutine exception", throwable)
    }

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            val appCtx = context.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                recordCrash(appCtx, thread.name, throwable)

                val isMainThread = thread === Looper.getMainLooper().thread
                if (!isMainThread) {
                    // Absorb background/worker thread exceptions so UI stays responsive and alive
                    Log.e(TAG, "Absorbed background thread exception on ${thread.name}", throwable)
                    return@setDefaultUncaughtExceptionHandler
                }

                // Main thread Looper has unwound: guard against tight crash loops and launch clean recovery UI
                val prefs = appCtx.getSharedPreferences(COOLDOWN_PREF, Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val last = prefs.getLong(KEY_LAST_CRASH_MS, 0L)
                prefs.edit().putLong(KEY_LAST_CRASH_MS, now).apply()

                if (now - last > 4_000L) {
                    runCatching {
                        val intent = Intent(appCtx, CrashRecoveryActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                            )
                            putExtra(CrashRecoveryActivity.EXTRA_REASON, throwable.localizedMessage ?: throwable::class.java.simpleName)
                        }
                        appCtx.startActivity(intent)
                    }.onFailure {
                        previousHandler?.uncaughtException(thread, throwable)
                    }
                } else {
                    previousHandler?.uncaughtException(thread, throwable)
                }

                runCatching { android.os.Process.killProcess(android.os.Process.myPid()) }
                exitProcess(1)
            }
        }
    }

    fun recordCrash(context: Context, threadName: String, throwable: Throwable) {
        runCatching {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val content = "Thread: $threadName\nTime: ${System.currentTimeMillis()}\n$sw"
            File(context.applicationContext.filesDir, LOG_FILE).writeText(content.take(8_000))
        }
    }

    fun readLastCrashSummary(context: Context): String? {
        return runCatching {
            val f = File(context.applicationContext.filesDir, LOG_FILE)
            if (f.exists()) f.readText().lineSequence().take(4).joinToString("\n") else null
        }.getOrNull()
    }

    fun clearSavedCrash(context: Context) {
        runCatching {
            File(context.applicationContext.filesDir, LOG_FILE).delete()
        }
    }
}
