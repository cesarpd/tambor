package com.shieldstream.tv.media

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro de eventos de reproducción pensado para crashes nativos (SIGABRT), donde el log del
 * player no alcanza porque el proceso muere en el acto.
 *
 * Cada evento va a tres lugares:
 * - logcat con la etiqueta [TAG], para verlo en vivo con `adb logcat -s TamborPlayback`;
 * - `Android/data/<paquete>/files/logs/playback.log`, que sobrevive a la muerte del proceso y se
 *   puede leer sin root con `adb shell cat` en Android 8/9;
 * - un buffer en memoria con las últimas [RING_SIZE] líneas, que se vuelca al archivo desde el
 *   handler de excepciones no atrapadas.
 */
object PlaybackTrace {
    private const val TAG = "TamborPlayback"
    private const val LOG_DIR = "logs"
    private const val LOG_NAME = "playback.log"
    private const val MAX_BYTES = 512L * 1024
    private const val RING_SIZE = 200

    private val lock = Any()
    private val ring = ArrayDeque<String>(RING_SIZE)
    private val clock = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private var writes = 0
    @Volatile private var logFile: File? = null
    @Volatile private var crashHandlerInstalled = false

    fun init(context: Context) {
        val dir = (context.getExternalFilesDir(LOG_DIR) ?: File(context.filesDir, LOG_DIR)).apply { mkdirs() }
        val file = File(dir, LOG_NAME)
        synchronized(lock) {
            rotateIfNeeded(file)
            logFile = file
        }
        installCrashHandler()
        event("app", "trace listo: ${file.absolutePath}")
        event("app", "app=${versionName(context)} sdk=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER} ${Build.MODEL}")
    }

    fun event(area: String, message: String) {
        val line = "${stamp()} [${Thread.currentThread().name}] $area: $message"
        Log.i(TAG, line)
        synchronized(lock) {
            if (ring.size == RING_SIZE) ring.removeFirst()
            ring.addLast(line)
            writeLocked(line)
        }
    }

    fun tail(limit: Int = RING_SIZE): List<String> = synchronized(lock) { ring.takeLast(limit) }

    private fun writeLocked(line: String) {
        val file = logFile ?: return
        runCatching {
            writes++
            if (writes % 256 == 0) rotateIfNeeded(file)
            file.appendText(line + "\n")
        }
    }

    private fun rotateIfNeeded(file: File) {
        if (!file.exists() || file.length() < MAX_BYTES) return
        val previous = File(file.parentFile, "$LOG_NAME.1")
        previous.delete()
        file.renameTo(previous)
    }

    private fun installCrashHandler() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                Log.e(TAG, "Excepción no atrapada en ${thread.name}", error)
                synchronized(lock) {
                    writeLocked("==== CRASH ${stamp()} thread=${thread.name} ${error.javaClass.name}: ${error.message}")
                    error.stackTrace.take(60).forEach { writeLocked("    at $it") }
                    writeLocked("---- últimas ${ring.size} líneas ----")
                    ring.forEach { writeLocked(it) }
                }
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun stamp(): String = synchronized(clock) { clock.format(Date()) }

    private fun versionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("?")
}
