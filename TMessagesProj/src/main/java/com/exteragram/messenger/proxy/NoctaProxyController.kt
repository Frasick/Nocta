/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.proxy

import com.exteragram.messenger.ruMode
import com.exteragram.messenger.utils.network.ExteraHttpClient
import okhttp3.Request
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesController
import org.telegram.messenger.ProxyRotationController
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.RequestTimeDelegate
import org.telegram.utils.proxy.ProxySettings
import java.util.concurrent.atomic.AtomicInteger
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Keeps a small pool of live MTProto proxies fetched from public feeds.
 *
 * Every run: download feed, take a handful of fresh candidates, ask Telegram itself to
 * handshake each one (ConnectionsManager.checkProxy), keep the fastest, delete the ones
 * we added earlier that no longer answer, and switch the client over to it.
 */
object NoctaProxyController {

    private const val NAME = "Nocta"
    private const val MAX_KEEP = 6
    private const val MAX_CANDIDATES = 8
    private const val STALL_MS = 10_000L

    private val FEEDS = arrayOf(
        "https://raw.githubusercontent.com/0xRadikal/Free-Telegram-Proxy/main/top50.txt",
        "https://raw.githubusercontent.com/tgmtproxy/telegram-mtproto-proxy-list/main/proxies.txt"
    )

    private val LINK = Regex("""(?:server|host)=([^&\s]+)[^\s]*?[?&]port=(\d+)[^\s]*?secret=([0-9a-fA-F]+)""")

    @Volatile
    private var busy = false

    fun autoSetup() {
        if (!ruMode || busy) {
            return
        }
        busy = true
        ensureStarted()
        Utilities.globalQueue.postRunnable {
            try {
                val feed = fetchFeed()
                if (feed != null) {
                    val candidates = parse(feed)
                    if (candidates.isNotEmpty()) {
                        check(candidates)
                    }
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            } finally {
                busy = false
            }
        }
    }

    private fun fetchFeed(): String? {
        for (url in FEEDS) {
            val body = try {
                val request = Request.Builder().url(url).header("User-Agent", "Nocta").build()
                ExteraHttpClient.client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.string() else null
                }
            } catch (t: Throwable) {
                FileLog.e(t)
                null
            }
            if (body != null && body.contains("secret=")) {
                return body
            }
        }
        return null
    }

    private fun parse(text: String): List<SharedConfig.ProxyInfo> {
        val result = ArrayList<SharedConfig.ProxyInfo>()
        val seen = HashSet<String>()
        for (match in LINK.findAll(text)) {
            val host = match.groupValues[1]
            val port = match.groupValues[2].toIntOrNull() ?: continue
            val secret = match.groupValues[3]
            if (host.isEmpty() || port <= 0 || port > 65535 || secret.length < 16) {
                continue
            }
            val key = listOf(host, port.toString(), secret).joinToString(":")
            if (!seen.add(key)) {
                continue
            }
            try {
                val settings = ProxySettings.builder()
                    .setType(ProxySettings.Type.MTPROTO)
                    .setAddress(host)
                    .setPort(port)
                    .setSecret(secret)
                    .build()
                result.add(SharedConfig.ProxyInfo(settings))
            } catch (t: Throwable) {
                FileLog.e(t)
            }
            if (result.size >= MAX_CANDIDATES) {
                break
            }
        }
        return result
    }

    private fun check(candidates: List<SharedConfig.ProxyInfo>) {
        val controller = ProxyController.getInstance()
        val tracked = ArrayList<SharedConfig.ProxyInfo>()
        for (candidate in candidates) {
            tracked.add(controller.addProxy(candidate))
        }
        val pending = AtomicInteger(tracked.size)
        val best = arrayOfNulls<SharedConfig.ProxyInfo>(1)
        val account = UserConfig.selectedAccount
        for (info in tracked) {
            val delegate = RequestTimeDelegate { time ->
                AndroidUtilities.runOnUIThread {
                    if (time == -1L) {
                        info.available = false
                        info.ping = 0
                    } else {
                        info.available = true
                        info.ping = time
                        val current = best[0]
                        if (current == null || time < current.ping) {
                            best[0] = info
                        }
                    }
                    if (pending.decrementAndGet() == 0) {
                        finish(best[0], tracked)
                    }
                }
            }
            ConnectionsManager.getInstance(account).checkProxy(info.settings, delegate)
        }
    }

    private fun finish(best: SharedConfig.ProxyInfo?, tracked: List<SharedConfig.ProxyInfo>) {
        val controller = ProxyController.getInstance()
        val chosen = best
        if (chosen != null) {
            controller.setName(chosen, NAME)
            applyProxy(chosen)
        }
        // drop dead entries we added earlier
        for (info in tracked) {
            if (info !== chosen && !info.available) {
                controller.deleteProxy(info)
            }
        }
        // keep the pool small: ours, alive, best first
        val ours = ArrayList<SharedConfig.ProxyInfo>()
        for (info in controller.getProxyList()) {
            if (NAME == controller.getName(info)) {
                ours.add(info)
            }
        }
        ours.sortBy { it.ping }
        var kept = 0
        for (info in ours) {
            if (info === chosen || info.available) {
                kept++
            }
        }
        var extra = 0
        for (info in ours) {
            if (info === chosen) {
                continue
            }
            extra++
            if (extra > MAX_KEEP || !info.available) {
                controller.deleteProxy(info)
            }
        }
        controller.saveProxyList()
        if (chosen != null) {
            AndroidUtilities.runOnUIThread {
                try {
                    ApplicationLoader.checkProxyForNetworkState()
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
            }
        }
    }

    private var rotationReady = false

    /** Make the chosen proxy the real one: persist it, hand it to the native layer and arm rotation. */
    private fun applyProxy(info: SharedConfig.ProxyInfo) {
        try {
            val editor = MessagesController.getGlobalMainSettings().edit()
            editor.putBoolean("proxy_enabled", true)
            info.settings.toSharedPreferences(editor)
            editor.apply()
            ProxyController.getInstance().setCurrentProxy(info)
            ConnectionsManager.setProxySettings(true, info.settings)
            SharedConfig.proxyRotationEnabled = true
            SharedConfig.proxyRotationTimeout = ProxyRotationController.DEFAULT_TIMEOUT_INDEX
            AndroidUtilities.runOnUIThread {
                try {
                    ApplicationLoader.checkProxyForNetworkState()
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var failSince = 0L
    private var watchdogRunning = false

    fun ensureStarted() {
        AndroidUtilities.runOnUIThread {
            if (!rotationReady) {
                rotationReady = true
                try {
                    ProxyRotationController.init()
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
            }
            if (!watchdogRunning) {
                watchdogRunning = true
                handler.postDelayed(watchdog, 3000)
            }
        }
    }

    private val watchdog = object : Runnable {
        override fun run() {
            try {
                if (ruMode) {
                    val state = ConnectionsManager.getInstance(UserConfig.selectedAccount).connectionState
                    if (state == ConnectionsManager.ConnectionStateConnected) {
                        failSince = 0L
                    } else {
                        val now = SystemClock.elapsedRealtime()
                        if (failSince == 0L) {
                            failSince = now
                        } else if (now - failSince >= STALL_MS) {
                            failSince = 0L
                            rotate()
                        }
                    }
                } else {
                    failSince = 0L
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            }
            handler.postDelayed(this, 3000)
        }
    }

    /** No connection for [STALL_MS]: drop the current proxy and try the next one. */
    private fun rotate() {
        val controller = ProxyController.getInstance()
        val current = controller.getCurrentProxy()
        val pool = ArrayList<SharedConfig.ProxyInfo>()
        for (info in controller.getProxyList()) {
            if (NAME == controller.getName(info)) {
                pool.add(info)
            }
        }
        pool.sortBy { if (it.available) it.ping else Long.MAX_VALUE }
        val next = pool.firstOrNull { it !== current && it.available }
        if (current != null && NAME == controller.getName(current)) {
            controller.deleteProxy(current)
        }
        if (next != null) {
            applyProxy(next)
        } else {
            controller.saveProxyList()
            autoSetup()
        }
    }
}
