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
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Copies the debug logs into Download/Nocta as one text file, so they can be grabbed from any
 * file manager and sent to the developer without digging into Android/data.
 */
object NoctaLogExport {

    /** Returns the path shown to the user, or null when nothing could be written. */
    fun export(context: Context): String? {
        return try {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val name = "Nocta-logs-" + stamp + ".txt"
            val body = StringBuilder()
            body.append("Nocta logs, exported ").append(stamp).append('\n')
            val dir = runCatching { AndroidUtilities.getLogsDir() }.getOrNull()
            val files = dir?.listFiles { file ->
                file.isFile && (file.name.endsWith(".txt", ignoreCase = true) || file.name.endsWith(".log", ignoreCase = true))
            }?.sortedByDescending { it.lastModified() } ?: emptyList()
            if (files.isEmpty()) {
                body.append("\nNo log files are available yet. Enable logging in Nocta settings to record new logs.\n")
            } else {
                for (file in files) {
                    body.append("\n===== ").append(file.name).append(" =====\n")
                    body.append(runCatching { file.readText() }.getOrDefault(""))
                }
            }
            save(context, name, body.toString())
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }

    private fun save(context: Context, name: String, text: String): String? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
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
