package com.example.data.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class TraceLevel(val shortLabel: String) {
    DEBUG("D"),
    INFO("I"),
    WARN("W"),
    ERROR("E")
}

data class ScanTraceEntry(
    val id: Long,
    val timestampMs: Long,
    val level: TraceLevel,
    val tag: String,
    val traceId: String?,
    val message: String
) {
    fun formatLine(): String {
        val time = TIME_FORMAT.get()?.format(Date(timestampMs)) ?: timestampMs.toString()
        val scanPrefix = if (!traceId.isNullOrBlank()) "[$traceId] " else ""
        return "$time ${level.shortLabel}/$tag: $scanPrefix$message"
    }

    private companion object {
        val TIME_FORMAT: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
            SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        }
    }
}

object ScanTraceStore {
    private const val PREFS_NAME = "wilddex_debug_prefs"
    private const val KEY_DEBUG_MODE_ENABLED = "debug_mode_enabled"
    private const val MAX_BUFFER_ENTRIES = 250

    private val entryIdGen = AtomicLong(0L)

    private val _debugModeEnabled = MutableStateFlow(false)
    val debugModeEnabled: StateFlow<Boolean> = _debugModeEnabled.asStateFlow()

    private val _entries = MutableStateFlow<List<ScanTraceEntry>>(emptyList())
    val entries: StateFlow<List<ScanTraceEntry>> = _entries.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _debugModeEnabled.value = prefs.getBoolean(KEY_DEBUG_MODE_ENABLED, false)
        initialized = true
    }

    fun setDebugModeEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DEBUG_MODE_ENABLED, enabled)
            .apply()
        _debugModeEnabled.value = enabled
        Log.i("ScanTraceStore", "In-app debug mode ${if (enabled) "ENABLED" else "DISABLED"}")
        if (enabled) {
            appendInternal(
                level = TraceLevel.INFO,
                tag = "ScanTraceStore",
                traceId = null,
                message = "Debug mode enabled — new scan trace events will appear here."
            )
        }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun formatAllForClipboard(): String =
        _entries.value.joinToString(separator = "\n") { it.formatLine() }

    fun d(tag: String, message: String, traceId: String? = null) {
        val formatted = if (!traceId.isNullOrBlank()) "[$traceId] $message" else message
        Log.d(tag, formatted)
        if (_debugModeEnabled.value) {
            appendInternal(TraceLevel.DEBUG, tag, traceId, message)
        }
    }

    fun i(tag: String, message: String, traceId: String? = null) {
        val formatted = if (!traceId.isNullOrBlank()) "[$traceId] $message" else message
        Log.i(tag, formatted)
        if (_debugModeEnabled.value) {
            appendInternal(TraceLevel.INFO, tag, traceId, message)
        }
    }

    fun w(tag: String, message: String, traceId: String? = null, throwable: Throwable? = null) {
        val formatted = if (!traceId.isNullOrBlank()) "[$traceId] $message" else message
        if (throwable != null) {
            Log.w(tag, formatted, throwable)
        } else {
            Log.w(tag, formatted)
        }
        if (_debugModeEnabled.value) {
            val detail = throwable?.let { " (${formatThrowable(it)})" }.orEmpty()
            appendInternal(TraceLevel.WARN, tag, traceId, "$message$detail")
        }
    }

    fun e(tag: String, message: String, traceId: String? = null, throwable: Throwable? = null) {
        val formatted = if (!traceId.isNullOrBlank()) "[$traceId] $message" else message
        if (throwable != null) {
            Log.e(tag, formatted, throwable)
        } else {
            Log.e(tag, formatted)
        }
        if (_debugModeEnabled.value) {
            val detail = throwable?.let { " (${formatThrowable(it)})" }.orEmpty()
            appendInternal(TraceLevel.ERROR, tag, traceId, "$message$detail")
        }
    }

    private fun formatThrowable(throwable: Throwable): String {
        val primaryName = throwable::class.simpleName ?: throwable::class.java.simpleName
        val primaryMsg = throwable.message?.takeIf { it.isNotBlank() }
            ?: throwable.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "no message"
        val cause = throwable.cause?.takeIf { it !== throwable }
        return if (cause != null) {
            val causeName = cause::class.simpleName ?: cause::class.java.simpleName
            val causeMsg = cause.message?.takeIf { it.isNotBlank() }
                ?: cause.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "no message"
            "$primaryName: $primaryMsg; cause=$causeName: $causeMsg"
        } else {
            "$primaryName: $primaryMsg"
        }
    }

    private fun appendInternal(
        level: TraceLevel,
        tag: String,
        traceId: String?,
        message: String
    ) {
        val entry = ScanTraceEntry(
            id = entryIdGen.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            tag = tag,
            traceId = traceId,
            message = message
        )
        _entries.update { current ->
            if (current.size >= MAX_BUFFER_ENTRIES) {
                current.drop(current.size - MAX_BUFFER_ENTRIES + 1) + entry
            } else {
                current + entry
            }
        }
    }
}
