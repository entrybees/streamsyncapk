package com.example.diagnostics

import android.content.Context
import android.util.Log
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.atomic.AtomicBoolean

data class RecordedCrashReport(
    val timestampMs: Long,
    val threadName: String,
    val exceptionSummary: String,
    val stackTracePreview: String
)

/**
 * Lightweight local crash recorder that captures uncaught exceptions before delegating
 * to the platform's default crash handler. Persists synchronously via SharedPreferences.commit()
 * so device-specific crashes on physical Google TV hardware can be inspected in Settings.
 */
object CrashDiagnosticsStore {

    private const val PREFS_NAME = "streamsync_crash_diagnostics"
    private const val KEY_TIMESTAMP = "last_crash_timestamp_ms"
    private const val KEY_THREAD = "last_crash_thread"
    private const val KEY_SUMMARY = "last_crash_summary"
    private const val KEY_STACK = "last_crash_stack"
    private const val MAX_STACK_CHARS = 1800

    private val installed = AtomicBoolean(false)

    fun installOnce(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                recordCrash(appContext, thread.name, throwable)
            } catch (err: Throwable) {
                Log.w("CrashDiagnosticsStore", "Unable to record crash diagnostics", err)
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun recordCrash(context: Context, threadName: String, throwable: Throwable) {
        val rootCause = findRootCause(throwable)
        val summary = buildString {
            append(throwable.javaClass.simpleName)
            if (!throwable.message.isNullOrBlank()) {
                append(": ")
                append(throwable.message!!.take(220))
            }
            if (rootCause !== throwable) {
                append(" (cause: ")
                append(rootCause.javaClass.simpleName)
                if (!rootCause.message.isNullOrBlank()) {
                    append(": ")
                    append(rootCause.message!!.take(160))
                }
                append(")")
            }
        }

        val fullStack = runCatching {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            sw.toString()
        }.getOrDefault(throwable.toString())

        val trimmedStack = fullStack
            .lineSequence()
            .take(18)
            .joinToString("\n")
            .take(MAX_STACK_CHARS)

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_TIMESTAMP, System.currentTimeMillis())
            .putString(KEY_THREAD, threadName.ifBlank { "unknown" })
            .putString(KEY_SUMMARY, summary)
            .putString(KEY_STACK, trimmedStack)
            .commit()
    }

    fun readLastCrash(context: Context): RecordedCrashReport? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val timestamp = prefs.getLong(KEY_TIMESTAMP, 0L)
        val summary = prefs.getString(KEY_SUMMARY, null).orEmpty()
        if (timestamp <= 0L || summary.isBlank()) return null
        return RecordedCrashReport(
            timestampMs = timestamp,
            threadName = prefs.getString(KEY_THREAD, "unknown").orEmpty(),
            exceptionSummary = summary,
            stackTracePreview = prefs.getString(KEY_STACK, "").orEmpty()
        )
    }

    fun clear(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    private fun findRootCause(throwable: Throwable): Throwable {
        var current = throwable
        var depth = 0
        while (current.cause != null && current.cause !== current && depth < 12) {
            current = current.cause!!
            depth++
        }
        return current
    }
}
