package io.github.alstarknight.slidex

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Crash log (roadmap 18). When the app is about to close because of an uncaught exception, the
 * error is written to a file in the app's own storage first, so a tester without a computer can copy
 * it from the About page and send it on. Only the newest crashes are kept, [MAX_CHARS] characters in all.
 */
object CrashLog {
    private const val FILE_NAME = "crash-log.txt"
    const val MAX_CHARS = 32_000

    /** Called once from [SlideXApp]; the system's own handler still runs afterwards and closes the app. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                record(app, thread.name, error)
            } catch (e: Throwable) {
                // Writing the log must never hide the crash itself.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    private fun record(context: Context, thread: String, error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val device = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val file = file(context)
        val old = if (file.exists()) file.readText() else ""
        file.writeText(keepNewest(old, crashEntry(time, buildLabel(), device, thread, trace), MAX_CHARS))
    }

    /** The whole log, newest crash last; null when there is none. */
    fun read(context: Context): String? = file(context).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        file(context).delete()
    }
}

private const val ENTRY_START = "===== "
private val entryStarts = Regex("(?m)^$ENTRY_START")

/** One crash: a line with the time, then the build, the phone, the thread and the stack trace. */
fun crashEntry(time: String, build: String, device: String, thread: String, trace: String): String =
    "$ENTRY_START$time\n$build\n$device\nthread: $thread\n${trace.trimEnd()}\n"

/** The crashes in [log], oldest first. */
fun crashEntries(log: String): List<String> {
    val starts = entryStarts.findAll(log).map { it.range.first }.toList()
    return starts.mapIndexed { i, start -> log.substring(start, starts.getOrElse(i + 1) { log.length }) }
}

/**
 * [log] with [entry] added at the end. The oldest crashes go while the text is longer than [max]; the
 * newest one always stays, cut to [max] characters when it is that long on its own.
 */
fun keepNewest(log: String, entry: String, max: Int): String {
    val entries = (crashEntries(log) + entry).toMutableList()
    while (entries.size > 1 && entries.sumOf { it.length } > max) entries.removeAt(0)
    return entries.joinToString("").take(max)
}

/** When the newest crash in [log] happened, as written in its first line. */
fun lastCrashTime(log: String): String? =
    crashEntries(log).lastOrNull()?.lineSequence()?.firstOrNull()?.removePrefix(ENTRY_START)
