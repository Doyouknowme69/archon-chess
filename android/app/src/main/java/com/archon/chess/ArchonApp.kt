package com.archon.chess

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

class ArchonApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Install handler BEFORE ContentProviders (e.g. WorkManager InitializationProvider) initialize.
        installCrashHandler(base)
    }

    override fun onCreate() {
        super.onCreate()
        installCrashHandler(this)
    }

    companion object {
        const val CRASH_FILE_NAME = "last_crash.txt"
        const val EXTRA_CRASH_LOG = "extra_crash_log"

        @Volatile
        private var handlerInstalled = false

        @Volatile
        private var crashing = false

        fun installCrashHandler(context: Context) {
            if (handlerInstalled) return
            val appCtx = try {
                context.applicationContext ?: context
            } catch (_: Throwable) {
                context
            }
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                if (crashing) {
                    previous?.uncaughtException(thread, throwable)
                    return@setDefaultUncaughtExceptionHandler
                }
                crashing = true
                try {
                    val report = buildCrashReport(thread, throwable)
                    saveCrashReport(appCtx, report)
                    launchCrashScreen(appCtx, report)
                    try {
                        Thread.sleep(250L)
                    } catch (_: InterruptedException) {
                    }
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                } catch (_: Throwable) {
                    previous?.uncaughtException(thread, throwable)
                }
            }
            handlerInstalled = true
        }

        fun reportNonFatalStartupIssue(context: Context, tag: String, throwable: Throwable) {
            try {
                val report = buildCrashReport(Thread.currentThread(), throwable, prefix = "Startup guard ($tag)")
                saveCrashReport(context.applicationContext ?: context, report)
            } catch (_: Throwable) {
            }
        }

        private fun buildCrashReport(
            thread: Thread,
            throwable: Throwable,
            prefix: String? = null
        ): String {
            val stamp = try {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.ENGLISH).format(Date())
            } catch (_: Throwable) {
                System.currentTimeMillis().toString()
            }
            val abis = try {
                Build.SUPPORTED_ABIS.joinToString(", ")
            } catch (_: Throwable) {
                "unknown"
            }
            val trace = try {
                Log.getStackTraceString(throwable)
            } catch (_: Throwable) {
                throwable.toString()
            }
            return buildString {
                appendLine("=== ARCHON CHESS CRASH REPORT ===")
                if (!prefix.isNullOrBlank()) appendLine("Context: $prefix")
                appendLine("Time: $stamp")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("ABIs: $abis")
                appendLine("Thread: ${thread.name} (id=${thread.id})")
                appendLine("Exception: ${throwable.javaClass.name}: ${throwable.message ?: "(no message)"}")
                appendLine()
                appendLine(trace)
            }
        }

        private fun saveCrashReport(context: Context, report: String) {
            try {
                File(context.filesDir, CRASH_FILE_NAME).writeText(report, Charsets.UTF_8)
            } catch (_: Throwable) {
            }
        }

        private fun launchCrashScreen(context: Context, report: String) {
            val intent = Intent(context, CrashReportActivity::class.java).apply {
                putExtra(EXTRA_CRASH_LOG, report)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            context.startActivity(intent)
        }
    }
}
