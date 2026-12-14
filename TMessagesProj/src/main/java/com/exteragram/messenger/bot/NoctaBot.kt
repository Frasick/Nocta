/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.bot

import com.exteragram.messenger.botAutoStart
import com.exteragram.messenger.botMode
import com.exteragram.messenger.botPrompt
import com.exteragram.messenger.botPython
import com.exteragram.messenger.botRules
import com.exteragram.messenger.botToken
import com.exteragram.messenger.botWebhook
import com.exteragram.messenger.ai.AiController
import com.exteragram.messenger.ai.network.Client
import com.exteragram.messenger.ai.network.GenerationCallback
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections

/**
 * A small Telegram bot that lives inside Nocta.
 *
 * It talks to the Bot API with long polling, so it needs no server and no webhook
 * registration. Three ways to answer: a list of commands, the AI service that is
 * already configured in Nocta, or the user's own server (any language, Python too),
 * which receives the raw update and answers with {"text": "..."}.
 */
object NoctaBot {

    const val MODE_COMMANDS = 0
    const val MODE_AI = 1
    const val MODE_WEBHOOK = 2
    const val MODE_PYTHON = 3

    private val logLines = Collections.synchronizedList(ArrayList<String>())
    @Volatile private var running = false
    @Volatile private var startedAt = 0L
    @Volatile private var botUsername = ""
    private var worker: Thread? = null
    private var offset = 0L

    var onChange: (() -> Unit)? = null

    fun isRunning(): Boolean = running

    fun username(): String = botUsername

    fun log(): List<String> = synchronized(logLines) { ArrayList(logLines) }

    fun clearLog() {
        synchronized(logLines) { logLines.clear() }
        notifyChanged()
    }

    fun start() {
        if (running) {
            return
        }
        val token = botToken.trim()
        if (token.isEmpty()) {
            addLog("token is not set")
            return
        }
        running = true
        startedAt = System.currentTimeMillis()
        botUsername = ""
        offset = 0L
        addLog("starting")
        worker = Thread({ pollLoop(token) }, "NoctaBot").apply {
            isDaemon = true
            start()
        }
        notifyChanged()
    }

    fun stop() {
        if (!running) {
            return
        }
        running = false
        worker?.interrupt()
        worker = null
        addLog("stopped")
        notifyChanged()
    }

    private fun pollLoop(token: String) {
        if (botMode == MODE_PYTHON) {
            addLog(if (NoctaBotPython.prepare()) "python ready" else "python is not available in this build")
        }
        val me = httpGet("https://api.telegram.org/bot" + token + "/getMe", 20000)
        if (me != null) {
            try {
                val root = JSONObject(me)
                if (root.optBoolean("ok")) {
                    botUsername = root.getJSONObject("result").optString("username", "")
                    addLog("connected as @" + botUsername)
                } else {
                    addLog("api: " + root.optString("description", "error"))
                    running = false
                    notifyChanged()
                    return
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        } else {
            addLog("cannot reach api.telegram.org")
            running = false
            notifyChanged()
            return
        }
        notifyChanged()
        while (running) {
            try {
                val body = httpGet(
                    "https://api.telegram.org/bot" + token + "/getUpdates?timeout=25&offset=" + offset + "&allowed_updates=%5B%22message%22%5D",
                    40000
                )
                if (body != null) {
                    handleUpdates(body)
                }
            } catch (e: InterruptedException) {
                break
            } catch (t: Throwable) {
                if (!running) {
                    break
                }
                addLog("net: " + (t.message ?: t.javaClass.simpleName))
                try {
                    Thread.sleep(3000)
                } catch (e: InterruptedException) {
                    break
                }
            }
        }
        running = false
        notifyChanged()
    }

    private fun handleUpdates(body: String) {
        val root = try {
            JSONObject(body)
        } catch (t: Throwable) {
            return
        }
        if (!root.optBoolean("ok")) {
            addLog("api: " + root.optString("description", "error"))
            return
        }
        val result = root.optJSONArray("result") ?: return
        for (i in 0 until result.length()) {
            val update = result.optJSONObject(i) ?: continue
            offset = maxOf(offset, update.optLong("update_id") + 1)
            val message = update.optJSONObject("message") ?: continue
            handleMessage(message)
        }
    }

    private fun handleMessage(message: JSONObject) {
        val chat = message.optJSONObject("chat") ?: return
        val chatId = chat.optLong("id")
        if (chatId == 0L) {
            return
        }
        val text = message.optString("text", "")
        if (text.isEmpty()) {
            return
        }
        val from = message.optJSONObject("from")?.optString("first_name", "") ?: ""
        addLog("in " + from + ": " + text.take(120))
        when (botMode) {
            MODE_AI -> aiReply(chatId, text)
            MODE_WEBHOOK -> webhookReply(chatId, message)
            MODE_PYTHON -> pythonReply(chatId, text)
            else -> commandsReply(chatId, text)
        }
    }

    private fun commandsReply(chatId: Long, text: String) {
        val trimmed = text.trim()
        for (raw in botRules.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.indexOf('=') <= 0) {
                continue
            }
            val separator = line.indexOf('=')
            val key = line.substring(0, separator).trim()
            val answer = line.substring(separator + 1).trim()
            if (key.isEmpty() || answer.isEmpty()) {
                continue
            }
            val matches = if (key.startsWith("/")) {
                val command = trimmed.split(" ").firstOrNull() ?: ""
                command.equals(key, true)
            } else {
                trimmed.contains(key, true)
            }
            if (matches) {
                sendMessage(chatId, answer)
                return
            }
        }
        if (trimmed.startsWith("/start")) {
            sendMessage(chatId, "Hi! I run inside Nocta. Write /start=your text in the bot settings to change this answer.")
        }
    }

    private fun aiReply(chatId: Long, text: String) {
        if (!AiController.canUseAI()) {
            sendMessage(chatId, "AI is not set up in Nocta yet: choose a service and a key in the AI settings.")
            return
        }
        try {
            val prefix = botPrompt.trim()
            val prompt = if (prefix.isEmpty()) text else prefix + "\n\n" + text
            Client.Builder().build().getResponse(prompt, object : GenerationCallback {
                override fun onChunk(string: String) {
                }

                override fun onResponse(finalResponse: String) {
                    if (finalResponse.isNotEmpty()) {
                        sendMessage(chatId, finalResponse)
                    }
                }

                override fun onError(errorCode: Int, errorMessage: String) {
                    addLog("ai: " + errorMessage)
                }
            })
        } catch (t: Throwable) {
            FileLog.e(t)
            addLog("ai: " + (t.message ?: "error"))
        }
    }

    private fun webhookReply(chatId: Long, message: JSONObject) {
        val url = botWebhook.trim()
        if (url.isEmpty()) {
            addLog("server url is not set")
            return
        }
        val payload = message.toString()
        Thread({
            try {
                val response = httpPostJson(url, payload)
                if (response != null) {
                    val root = JSONObject(response)
                    var reply = root.optString("text", "")
                    if (reply.isEmpty()) {
                        reply = root.optString("reply", "")
                    }
                    if (reply.isNotEmpty()) {
                        sendMessage(chatId, reply)
                    }
                }
            } catch (t: Throwable) {
                addLog("server: " + (t.message ?: "error"))
            }
        }, "NoctaBotServer").apply {
            isDaemon = true
            start()
        }
    }

    /** Runs the user's own Python code; it answers through the return value or nocta.send(). */
    private fun pythonReply(chatId: Long, text: String) {
        val code = botPython.trim()
        if (code.isEmpty()) {
            addLog("python code is empty")
            return
        }
        if (!NoctaBotPython.isAvailable()) {
            sendMessage(chatId, "This build has no Python inside.")
            return
        }
        Thread({
            val answer = NoctaBotPython.handle(code, text, chatId)
            if (!answer.isNullOrEmpty()) {
                sendMessage(chatId, answer)
            }
        }, "NoctaBotPython").apply {
            isDaemon = true
            start()
        }
    }

    fun addExternalLog(line: String) {
        addLog(line)
    }

    fun sendMessage(chatId: Long, text: String) {
        val token = botToken.trim()
        if (token.isEmpty()) {
            return
        }
        val safe = if (text.length > 4000) text.substring(0, 4000) else text
        try {
            val encoded = URLEncoder.encode(safe, "UTF-8")
            httpGet(
                "https://api.telegram.org/bot" + token + "/sendMessage?chat_id=" + chatId + "&disable_web_page_preview=true&text=" + encoded,
                20000
            )
            addLog("out: " + safe.take(120))
        } catch (t: Throwable) {
            FileLog.e(t)
            addLog("send failed")
        }
    }

    private fun httpGet(url: String, timeout: Int): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = timeout
            connection.requestMethod = "GET"
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let { input -> BufferedReader(InputStreamReader(input, "UTF-8")).use { it.readText() } }
            if (code !in 200..299) {
                addLog("http " + code)
                return null
            }
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun httpPostJson(url: String, payload: String): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            OutputStreamWriter(connection.outputStream, "UTF-8").use { it.write(payload) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let { input -> BufferedReader(InputStreamReader(input, "UTF-8")).use { it.readText() } }
            if (code !in 200..299) {
                addLog("server http " + code)
                return null
            }
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun addLog(line: String) {
        val stamp = android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis()).toString()
        synchronized(logLines) {
            logLines.add(stamp + "  " + line)
            while (logLines.size > 200) {
                logLines.removeAt(0)
            }
        }
        notifyChanged()
    }

    private fun notifyChanged() {
        val listener = onChange ?: return
        AndroidUtilities.runOnUIThread { listener.invoke() }
    }
}
