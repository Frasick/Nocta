/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.exteragram.messenger.noctaGiftsRemoteAt
import com.exteragram.messenger.noctaUpgradeLog
import com.exteragram.messenger.nocta.NoctaGifts
import com.exteragram.messenger.nocta.NoctaTheme
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.BuildVars
import org.telegram.messenger.FileLog
import com.exteragram.messenger.proxy.ProxyController
import org.telegram.messenger.SharedConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a readable diagnostic bundle to Download/Nocta: device and Nocta state,
 * the app's own logcat, and every file log that already exists. The same data is
 * also saved as a zip, so the export is never an empty archive.
 */
object NoctaLogExport {

    /** Bump on every release so exported logs say which Nocta build produced them. */
    private const val NOCTA_BUILD = "117"

    /** Returns the path shown to the user, or null when nothing could be written. */
    fun export(context: Context): String? {
        return try {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val name = "Nocta-logs-" + stamp + ".txt"
            val body = StringBuilder()
            body.append("Nocta logs, exported ").append(stamp).append('\n')
            appendDiagnostics(body, stamp)

            // Make sure this session has a file to write to when logging is enabled.
            runCatching { FileLog.ensureInitied() }
            runCatching { FileLog.d("Nocta: manual log export") }

            val dir = runCatching { AndroidUtilities.getLogsDir() }.getOrNull()
            val files = dir?.listFiles { file ->
                file.isFile && (file.name.endsWith(".txt", ignoreCase = true) || file.name.endsWith(".log", ignoreCase = true))
            }?.sortedByDescending { it.lastModified() } ?: emptyList()

            body.append("\n===== files in ").append(dir?.absolutePath ?: "logs dir unavailable").append(" =====\n")
            if (files.isEmpty()) {
                body.append("No file logs yet. Diagnostics and the process logcat below are still valid.\n")
            } else {
                for (file in files) {
                    body.append("\n===== ").append(file.name).append(" =====\n")
                    body.append(runCatching { file.readText() }.getOrDefault(""))
                    body.append('\n')
                }
            }

            body.append("\n===== process logcat =====\n")
            body.append(readLogcat())

            val text = body.toString()
            val textPath = save(context, name, text.toByteArray(Charsets.UTF_8), "text/plain")
            if (textPath != null) {
                val zipName = name.removeSuffix(".txt") + ".zip"
                runCatching {
                    save(context, zipName, buildZip(name, text, files), "application/zip")
                }
            }
            textPath
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }

    private fun appendDiagnostics(body: StringBuilder, stamp: String) {
        body.append("\n===== Nocta state =====\n")
        body.append("time: ").append(stamp).append('\n')
        body.append("app: ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE)
            .append("), ").append(BuildConfig.BUILD_TYPE).append(", ").append(contextPackage()).append('\n')
        body.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            .append(", Android ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
        body.append("logging: ").append(if (BuildVars.LOGS_ENABLED) "on" else "off").append('\n')
        body.append("network: ").append(runCatching { if (ApplicationLoader.isNetworkOnline()) "online" else "offline" }.getOrDefault("unknown")).append('\n')
        body.append("proxy: ").append(proxyState()).append('\n')
        body.append("gifts: shared=").append(NoctaGifts.remoteTotalGifts())
            .append(", premium=").append(NoctaGifts.remotePremiumCount())
            .append(", pending=").append(NoctaGifts.pendingCount())
            .append(", error=").append(NoctaGifts.remoteError().ifEmpty { "none" })
            .append(", lastRefresh=").append(formatTime(runCatching { noctaGiftsRemoteAt }.getOrDefault(0L)))
            .append('\n')
        body.append("badges: shared=").append(runCatching { NoctaRanks.remoteCount() }.getOrDefault(0)).append('\n')
        body.append("sync: lastPing=").append(formatTime(runCatching { NoctaSync.lastPingAt() }.getOrDefault(0L)))
            .append(", lastPull=").append(formatTime(runCatching { NoctaSync.lastPullAt() }.getOrDefault(0L))).append('\n')
        body.append("theme: lite=").append(if (NoctaTheme.isLite()) "on" else "off")
            .append(", accent=").append(NoctaTheme.accentName())
            .append(", card=").append(NoctaTheme.cardName())
            .append(", background=").append(NoctaTheme.background().name)
            .append('\n')
        body.append("gifts: owned=").append(NoctaGifts.ownedRecords().size)
            .append(", noctaStars=").append(NoctaGifts.stars())
            .append(", maxCells=").append(NoctaTheme.giftCellLimit()).append('\n')
        body.append("nocta build: ").append(NOCTA_BUILD).append('\n')
        val trace = runCatching { NoctaTheme.traceDump() }.getOrDefault("")
        if (trace.isNotEmpty()) {
            body.append("\n===== nocta trace (gift cells, taps) =====\n").append(trace).append('\n')
        }
        val upgradeLog = runCatching { noctaUpgradeLog }.getOrDefault("")
        if (!upgradeLog.isNullOrEmpty()) {
            body.append("\n===== upgrade log =====\n").append(upgradeLog).append('\n')
        }
    }

    private fun contextPackage(): String {
        return runCatching { ApplicationLoader.applicationContext.packageName }.getOrDefault("unknown")
    }

    private fun proxyState(): String {
        return try {
            if (!SharedConfig.isProxyEnabled()) {
                return "off"
            }
            val info = ProxyController.getInstance().currentProxy
            if (info == null) "on, no proxy selected" else "on, " + info.settings.address + ":" + info.settings.port
        } catch (t: Throwable) {
            "unknown (" + t.message + ")"
        }
    }

    private fun formatTime(value: Long): String {
        if (value <= 0L) {
            return "never"
        }
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(value))
    }

    private fun readLogcat(): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "threadtime", "-t", "6000"))
            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.destroy()
            if (text.isBlank()) {
                "logcat returned nothing; the system may restrict it on this build.\n"
            } else {
                text.takeLast(600_000)
            }
        } catch (t: Throwable) {
            "logcat unavailable: " + t.message + "\n"
        }
    }

    private fun buildZip(textName: String, text: String, files: List<File>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(textName))
            zip.write(text.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (file in files) {
                runCatching {
                    zip.putNextEntry(ZipEntry("files/" + file.name))
                    zip.write(file.readBytes())
                    zip.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }

    private fun save(context: Context, name: String, bytes: ByteArray, mime: String): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Nocta")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    val stream = context.contentResolver.openOutputStream(uri)
                    if (stream != null) {
                        stream.use {
                            it.write(bytes)
                            it.flush()
                        }
                        return "Download/Nocta/" + name
                    }
                    runCatching { context.contentResolver.delete(uri, null, null) }
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
        return try {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Nocta")
            if (!dir.exists() && !dir.mkdirs()) {
                return null
            }
            val file = File(dir, name)
            file.writeBytes(bytes)
            "Download/Nocta/" + name
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }
}
