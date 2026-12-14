/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.bot

import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog

/**
 * Runs the user's own Python code inside Nocta, using the Python runtime that
 * already ships with the app for plugins. No server, no Termux.
 *
 * The code must define handle(text, chat_id) and may use the "nocta" object.
 */
object NoctaBotPython {

    @Volatile private var ready = false

    fun isAvailable(): Boolean = true

    fun prepare(): Boolean {
        if (ready) {
            return true
        }
        synchronized(this) {
            if (ready) {
                return true
            }
            try {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(ApplicationLoader.applicationContext))
                }
                ready = true
            } catch (t: Throwable) {
                FileLog.e(t)
                NoctaBot.addExternalLog("python: " + (t.message ?: t.javaClass.simpleName))
                return false
            }
        }
        return ready
    }

    fun handle(code: String, text: String, chatId: Long): String? {
        if (code.isBlank() || !prepare()) {
            return null
        }
        val python = try {
            Python.getInstance()
        } catch (t: Throwable) {
            FileLog.e(t)
            return null
        }
        return try {
            val builtins = python.builtins
            val globals = builtins.callAttr("dict")
            globals.put("__name__", "nocta_bot")
            globals.put("nocta", NoctaBotBridge)
            builtins.callAttr("exec", code, globals)
            val handler = globals.callAttr("get", "handle")
            if (handler == null || handler.toString() == "None") {
                NoctaBot.addExternalLog("python: add a handle(text, chat_id) function")
                null
            } else {
                val result = handler.call(text, chatId)
                val answer = result?.toString()
                if (answer == null || answer == "None") null else answer
            }
        } catch (t: Throwable) {
            FileLog.e(t)
            NoctaBot.addExternalLog("python: " + (t.message ?: t.javaClass.simpleName))
            null
        }
    }
}
