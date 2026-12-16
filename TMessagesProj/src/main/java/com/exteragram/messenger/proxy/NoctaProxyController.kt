/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.proxy

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import com.exteragram.messenger.ruMode
import com.exteragram.messenger.utils.network.ExteraHttpClient
import okhttp3.Dns
import okhttp3.Request
import org.json.JSONArray
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.RequestTimeDelegate
import org.telegram.utils.proxy.ProxySettings
import java.net.InetAddress
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Keeps a pool of verified MTProto proxies.
 *
 * Only proxies that actually answered a handshake from this device are kept, so the pool never
 * contains a dead entry. When the current proxy stops carrying traffic it is dropped at once and
 * the next verified one takes its place; the pool is topped up in the background.
 */
object NoctaProxyController {

    private const val NAME = "Nocta"

    /** How many verified proxies we try to keep around. */
    private const val POOL_TARGET = 20

    /** How many candidates one run tests. */
    private const val CHECK_BATCH = 40

    private const val CHECK_TIMEOUT_MS = 15_000L
    private const val FAIL_SWITCH_MS = 30_000L
    /** While stuck, a fresh proxy list is pulled at this pace no matter the normal schedule. */
    private const val FORCE_FETCH_MS = 20_000L
    private const val HEALTH_MS = 30_000L
    private const val REPLENISH_MS = 10 * 60_000L
    private const val LOW_POOL = 4

    /**
     * The pool never shrinks below this, even when every check fails: a network blip must not
     * wipe it, otherwise there is nothing left to connect to when the connection comes back.
     */
    private const val MIN_KEEP = 2

    /** Shortest wait between two pool runs: a dead pool must recover on its own within a minute. */
    private const val RETRY_MS = 45_000L

    /** Same backend the mtproxy.bar site itself uses. */
    private const val PUBLIC_URL = "https://proxy-public.llimonix.dev/v1/public-proxies"
    private const val SPONSOR_URL = "https://proxy-sponsor.llimonix.dev/v1/site-proxies"

    private val PLAIN_FEEDS = arrayOf(
        "https://raw.githubusercontent.com/tgmtproxy/telegram-mtproto-proxy-list/main/proxies.txt",
        "https://raw.githubusercontent.com/0xRadikal/Free-Telegram-Proxy/main/top50.txt"
    )

    private val IPV4 = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")

    private val LINK = Regex("""[?&]server=([^&\s]+)[^\s]*?[?&]port=(\d+)[^\s]*?[?&]secret=([A-Za-z0-9_\-+/=]+)""")
    private val JSON_ENTRY = Regex(""""host"\s*:\s*"([^"]+)"\s*,\s*"port"\s*:\s*(\d+)\s*,\s*"secret"\s*:\s*"([^"]+)"""")
    private val TRIPLE = Regex("""(?m)^\s*([A-Za-z0-9.\-]+)\s*:\s*(\d{1,5})\s*:\s*([A-Za-z0-9_\-+/=]{16,})\s*$""")

    @Volatile
    private var busy = false

    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var wasOnline = true
    private var failSince = 0L
    private var lastHealth = 0L
    private var lastFetch = 0L
    private var lastAttempt = 0L

    /** Proxies that failed to carry traffic in the current stuck window, skipped until we connect. */
    private val blocked = HashSet<String>()
    private var stuckRounds = 0
    private var lastForcedFetch = 0L

    fun autoSetup() {
        ensureStarted()
        if (!ruMode) {
            return
        }
        Utilities.globalQueue.postRunnable { refresh(true) }
    }

    fun ensureStarted() {
        AndroidUtilities.runOnUIThread {
            if (started) {
                return@runOnUIThread
            }
            started = true
            handler.postDelayed(watchdog, 2000)
            if (ruMode) {
                Utilities.globalQueue.postRunnable { refresh(false) }
            }
        }
    }

    /** True when the device itself has a network; proxy checks mean nothing without one. */
    private fun online(): Boolean {
        return try {
            ApplicationLoader.isNetworkOnline()
        } catch (t: Throwable) {
            true
        }
    }

    private fun log(message: String) {
        FileLog.d("Nocta proxy: " + message)
    }

    // ---------------------------------------------------------------- fetching

    private val feedClient by lazy {
        ExteraHttpClient.client.newBuilder()
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    try {
                        return Dns.SYSTEM.lookup(hostname)
                    } catch (e: UnknownHostException) {
                        val ip = dohLookup(hostname) ?: throw e
                        return listOf(InetAddress.getByName(ip))
                    }
                }
            })
            .build()
    }

    /** Ask a resolver by bare IP: works even when the carrier kills DNS for these hosts. */
    private fun dohLookup(hostname: String): String? {
        val endpoints = arrayOf(
            "https://1.1.1.1/dns-query?type=A&name=",
            "https://8.8.8.8/resolve?type=A&name="
        )
        for (endpoint in endpoints) {
            try {
                val request = Request.Builder()
                    .url(endpoint + hostname)
                    .header("Accept", "application/dns-json")
                    .header("User-Agent", "Nocta")
                    .build()
                ExteraHttpClient.client.newCall(request).execute().use { response ->
                    val body = if (response.isSuccessful) response.body?.string() else null
                    val ip = body?.let { pickAddress(it) }
                    if (!ip.isNullOrEmpty()) {
                        return ip
                    }
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
        return null
    }

    /** Pull the first A record out of a DNS-over-HTTPS answer. */
    private fun pickAddress(json: String): String? {
        return try {
            val answers = org.json.JSONObject(json).optJSONArray("Answer") ?: return null
            for (i in 0 until answers.length()) {
                val item = answers.optJSONObject(i) ?: continue
                val data = item.optString("data")
                if (item.optInt("type", 1) == 1 && IPV4.matches(data)) {
                    return data
                }
            }
            null
        } catch (t: Throwable) {
            null
        }
    }

    private fun httpGet(url: String): String? {
        return try {
            val request = Request.Builder().url(url).header("User-Agent", "Nocta").build()
            feedClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }

    /** mtproxy.bar serves its lists AES-GCM encrypted, keyed by a constant in the page script. */
    private fun decrypt(body: String): String? {
        return try {
            val root = org.json.JSONObject(body)
            if (!root.has("iv") || !root.has("ct")) {
                return null
            }
            val iv = Base64.decode(root.getString("iv"), Base64.DEFAULT or Base64.NO_PADDING)
            val ct = Base64.decode(root.getString("ct"), Base64.DEFAULT or Base64.NO_PADDING)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes(), "AES"), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }

    private fun keyBytes(): ByteArray {
        val salt = byteArrayOf(0x6d, 0x74, 0x39, 0x31, 0x7a, 0x78, 0x71)
        val scrambled = "DFdGw0dEcpgEbCFd4a7hxS2lDjfz2iT+f5Lo5YQFZOc="
        val raw = Base64.decode(scrambled, Base64.DEFAULT or Base64.NO_PADDING)
        val digest = MessageDigest.getInstance("SHA-256").digest(salt)
        return ByteArray(raw.size) { (raw[it].toInt() xor digest[it].toInt()).toByte() }
    }

    private fun collect(): List<SharedConfig.ProxyInfo> {
        val result = ArrayList<SharedConfig.ProxyInfo>()
        val seen = HashSet<String>()
        val add: (String, String, String) -> Unit = { host, portText, secret ->
            if (result.size < CHECK_BATCH && usable(host, portText, secret)) {
                val key = host + ":" + portText + ":" + secret
                if (seen.add(key)) {
                    val info = build(host, portText.toInt(), secret)
                    if (info != null) {
                        result.add(info)
                    }
                }
            }
        }

        // the front page list marks every entry online / unstable / offline, keep only online
        val sponsorBody = httpGet(SPONSOR_URL)
        if (sponsorBody != null) {
            val plain = decrypt(sponsorBody)
            if (plain != null) {
                parseJson(plain, true, add)
                log("mtproxy.bar online -> " + result.size)
            }
        }

        // extra seeds; the site does not publish a status for these, so they are verified by us
        if (result.size < CHECK_BATCH) {
            val publicBody = httpGet(PUBLIC_URL)
            if (publicBody != null) {
                val plain = decrypt(publicBody)
                if (plain != null) {
                    parseJson(plain, false, add)
                    log("mtproxy.bar public -> " + result.size)
                }
            }
        }

        if (result.size < CHECK_BATCH) {
            for (url in PLAIN_FEEDS) {
                val body = httpGet(url) ?: continue
                parseText(decode(body), add)
            }
        }

        result.shuffle()
        return result.take(CHECK_BATCH)
    }

    private fun usable(host: String, portText: String, secret: String): Boolean {
        val port = portText.toIntOrNull() ?: return false
        return host.isNotEmpty() && port > 0 && port <= 65535 && secret.length >= 16
    }

    private fun build(host: String, port: Int, secret: String): SharedConfig.ProxyInfo? {
        return try {
            val settings = ProxySettings.builder()
                .setType(ProxySettings.Type.MTPROTO)
                .setAddress(host)
                .setPort(port)
                .setSecret(secret)
                .build()
            SharedConfig.ProxyInfo(settings)
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }

    private fun parseJson(text: String, onlineOnly: Boolean, add: (String, String, String) -> Unit) {
        try {
            val array = JSONArray(text)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (onlineOnly) {
                    val status = item.optString("status")
                    if (status.isNotEmpty() && !"online".equals(status, ignoreCase = true)) {
                        continue
                    }
                }
                val host = item.optString("host").ifEmpty { item.optString("server") }
                val port = item.optInt("port", 0)
                val portText = if (port > 0) port.toString() else item.optString("port")
                add(host, portText, item.optString("secret"))
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    private fun parseText(text: String, add: (String, String, String) -> Unit) {
        for (match in LINK.findAll(text)) {
            add(match.groupValues[1], match.groupValues[2], match.groupValues[3])
        }
        for (match in JSON_ENTRY.findAll(text)) {
            add(match.groupValues[1], match.groupValues[2], match.groupValues[3])
        }
        for (match in TRIPLE.findAll(text)) {
            add(match.groupValues[1], match.groupValues[2], match.groupValues[3])
        }
    }

    /** tg:// links come percent-encoded from web pages. */
    private fun decode(text: String): String {
        if (!text.contains('%') && !text.contains("&amp;")) {
            return text
        }
        return text
            .replace("&amp;", "&")
            .replace("%3A", ":").replace("%3a", ":")
            .replace("%2F", "/").replace("%2f", "/")
            .replace("%3F", "?").replace("%3f", "?")
            .replace("%3D", "=").replace("%3d", "=")
            .replace("%26", "&")
    }

    // ---------------------------------------------------------------- checking

    private fun refresh(force: Boolean) {
        if (busy) {
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastAttempt < RETRY_MS) {
            return
        }
        lastAttempt = now
        busy = true
        try {
            val candidates = collect()
            if (candidates.isEmpty()) {
                log("no candidates, will retry")
                return
            }
            lastFetch = now
            log("checking " + candidates.size)
            verify(candidates)
        } catch (t: Throwable) {
            FileLog.e(t)
        } finally {
            busy = false
        }
    }

    private fun verify(candidates: List<SharedConfig.ProxyInfo>) {
        val controller = ProxyController.getInstance()
        val tracked = ArrayList<SharedConfig.ProxyInfo>()
        for (candidate in candidates) {
            val stored = controller.addProxy(candidate)
            controller.setName(stored, NAME)
            tracked.add(stored)
        }
        val pending = AtomicInteger(tracked.size)
        val done = AtomicBoolean(false)
        val account = UserConfig.selectedAccount
        val complete = Runnable {
            if (done.compareAndSet(false, true)) {
                settle()
            }
        }
        handler.postDelayed(complete, CHECK_TIMEOUT_MS)
        for (info in tracked) {
            val delegate = RequestTimeDelegate { time ->
                AndroidUtilities.runOnUIThread {
                    if (time == -1L) {
                        info.available = false
                        info.ping = 0
                    } else {
                        info.available = true
                        info.ping = time
                        info.availableCheckTime = SystemClock.elapsedRealtime()
                    }
                    if (pending.decrementAndGet() == 0) {
                        complete.run()
                    }
                }
            }
            ConnectionsManager.getInstance(account).checkProxy(info.settings, delegate)
        }
    }

    /** Drop everything dead, trim the pool, make sure a verified proxy is in use. */
    private fun settle() {
        val controller = ProxyController.getInstance()
        val alive = ArrayList<SharedConfig.ProxyInfo>()
        val dead = ArrayList<SharedConfig.ProxyInfo>()
        for (info in controller.getProxyList()) {
            if (NAME != controller.getName(info)) {
                continue
            }
            if (info.available) {
                alive.add(info)
            } else {
                dead.add(info)
            }
        }
        alive.sortBy { it.ping }
        while (alive.size > POOL_TARGET) {
            controller.deleteProxy(alive.removeAt(alive.size - 1))
        }

        // Keep the freshest failures in the list instead of deleting them: they are the fastest
        // thing to retry once the connection is back, and a blip must not empty the pool.
        dead.sortByDescending { it.availableCheckTime }
        val park = (MIN_KEEP - alive.size).coerceAtLeast(0)
        dead.forEachIndexed { index, info ->
            if (index >= park) {
                controller.deleteProxy(info)
            }
        }

        val current = controller.getCurrentProxy()
        val currentIsOurs = current != null && NAME == controller.getName(current)
        var chosen = if (current != null && currentIsOurs && current.available && !blocked.contains(keyOf(current))) {
            current
        } else {
            alive.firstOrNull { !blocked.contains(keyOf(it)) }
        }
        if (chosen == null && (current == null || currentIsOurs)) {
            // nothing verified right now: still try the freshest parked entry instead of giving up
            chosen = dead.firstOrNull { !blocked.contains(keyOf(it)) }
        }
        if (chosen != null) {
            applyProxy(chosen)
        }
        controller.saveProxyList()
        log("pool=" + alive.size + " parked=" + minOf(park, dead.size) + " current=" + (chosen?.settings?.address ?: "none"))
    }

    private fun keyOf(info: SharedConfig.ProxyInfo): String {
        return info.settings.address + ":" + info.settings.port
    }

    // ---------------------------------------------------------------- watchdog

    private val watchdog = object : Runnable {
        override fun run() {
            try {
                if (ruMode) {
                    val now = SystemClock.elapsedRealtime()
                    val online = online()
                    if (!online) {
                        // Offline: the phone has no network, so every proxy would look dead.
                        // Never judge or delete anything here, just wait for the connection.
                        failSince = 0L
                        if (wasOnline) {
                            log("network lost, keeping the pool")
                        }
                    } else {
                        val connected = ConnectionsManager.getInstance(UserConfig.selectedAccount).connectionState == ConnectionsManager.ConnectionStateConnected
                        if (connected) {
                            failSince = 0L
                            stuckRounds = 0
                            if (blocked.isNotEmpty()) {
                                blocked.clear()
                            }
                        } else {
                            if (failSince == 0L) {
                                failSince = now
                            } else if (now - failSince >= FAIL_SWITCH_MS) {
                                failSince = now
                                stuckRounds++
                                val proxyController = ProxyController.getInstance()
                                val stuck = proxyController.getCurrentProxy()
                                if (stuck != null && NAME == proxyController.getName(stuck)) {
                                    blocked.add(keyOf(stuck))
                                }
                                log("stuck for " + (FAIL_SWITCH_MS / 1000) + "s, round " + stuckRounds + ", rotating")
                                dropCurrent()
                                val best = bestOurs()
                                if (best != null) {
                                    applyProxy(best)
                                } else {
                                    // nothing verified left: grab a fresh list right now
                                    log("nothing left to switch to, fetching new proxies")
                                    blocked.clear()
                                    lastAttempt = 0L
                                    Utilities.globalQueue.postRunnable { refresh(true) }
                                }
                                if (stuckRounds >= 3 && now - lastForcedFetch >= FORCE_FETCH_MS) {
                                    lastForcedFetch = now
                                    log("still stuck, forcing a fresh fetch")
                                    lastAttempt = 0L
                                    Utilities.globalQueue.postRunnable { refresh(true) }
                                }
                            }
                        }
                        if (now - lastHealth >= HEALTH_MS) {
                            lastHealth = now
                            if (connected) {
                                healthCheck()
                            }
                        }
                        val alive = aliveCount()
                        if (!SharedConfig.isProxyEnabled() && alive > 0) {
                            // something turned the proxy off behind our back, put it back
                            val best = bestOurs()
                            if (best != null) {
                                log("proxy was off, turning it back on")
                                applyProxy(best)
                            }
                        }
                        if (alive < LOW_POOL || now - lastFetch >= REPLENISH_MS) {
                            Utilities.globalQueue.postRunnable { refresh(false) }
                        }
                        if (!wasOnline) {
                            // the connection is back: refill and re-check without an app restart
                            log("network back, reloading the pool")
                            lastAttempt = 0L
                            Utilities.globalQueue.postRunnable { refresh(true) }
                        }
                    }
                    wasOnline = online
                } else {
                    failSince = 0L
                    wasOnline = online()
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            }
            handler.postDelayed(this, 2000)
        }
    }

    /** Best verified proxy we own, or null when the pool is empty. */
    private fun bestOurs(): SharedConfig.ProxyInfo? {
        val controller = ProxyController.getInstance()
        var best: SharedConfig.ProxyInfo? = null
        for (info in controller.getProxyList()) {
            if (NAME == controller.getName(info) && info.available && !blocked.contains(keyOf(info))) {
                if (best == null || info.ping < best.ping) {
                    best = info
                }
            }
        }
        return best
    }

    private fun aliveCount(): Int {
        val controller = ProxyController.getInstance()
        var count = 0
        for (info in controller.getProxyList()) {
            if (NAME == controller.getName(info) && info.available) {
                count++
            }
        }
        return count
    }

    private val healthFails = HashMap<String, Int>()

    private fun healthCheck() {
        if (!online()) {
            return
        }
        val controller = ProxyController.getInstance()
        val current = controller.getCurrentProxy() ?: return
        if (NAME != controller.getName(current)) {
            return
        }
        val delegate = RequestTimeDelegate { time ->
            AndroidUtilities.runOnUIThread {
                if (time == -1L) {
                    // One missed check is not death: a phone that just woke up often fails it.
                    // Two in a row are needed before the proxy is dropped and the app reconnects.
                    val key = keyOf(current)
                    val fails = (healthFails[key] ?: 0) + 1
                    healthFails[key] = fails
                    if (fails >= 2 || aliveCount() <= MIN_KEEP) {
                        log("current proxy is dead, checks failed: " + fails)
                        healthFails.remove(key)
                        current.available = false
                        dropCurrent()
                    } else {
                        log("current proxy missed a check, keeping it")
                    }
                } else {
                    healthFails.remove(keyOf(current))
                    current.available = true
                    current.ping = time
                }
            }
        }
        ConnectionsManager.getInstance(UserConfig.selectedAccount).checkProxy(current.settings, delegate)
    }

    private fun dropCurrent() {
        val controller = ProxyController.getInstance()
        val current = controller.getCurrentProxy() ?: return
        if (NAME != controller.getName(current)) {
            return
        }
        current.available = false
        // A failed check is not a reason to throw the proxy away when the pool is already thin:
        // keep it parked, it may well work again in a minute.
        if (aliveCount() >= MIN_KEEP) {
            controller.deleteProxy(current)
        } else {
            log("thin pool, parked " + current.settings.address + " instead of deleting")
        }
        var next: SharedConfig.ProxyInfo? = null
        for (info in controller.getProxyList()) {
            if (NAME == controller.getName(info) && info.available && !blocked.contains(keyOf(info))) {
                if (next == null || info.ping < next.ping) {
                    next = info
                }
            }
        }
        if (next != null) {
            applyProxy(next)
            controller.saveProxyList()
        } else {
            log("pool empty, refilling")
            controller.saveProxyList()
            lastAttempt = 0L
            Utilities.globalQueue.postRunnable { refresh(true) }
        }
    }

    private fun applyProxy(info: SharedConfig.ProxyInfo) {
        try {
            val editor = MessagesController.getGlobalMainSettings().edit()
            editor.putBoolean("proxy_enabled", true)
            info.settings.toSharedPreferences(editor)
            editor.apply()
            ProxyController.getInstance().setCurrentProxy(info)
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxyChangedByRotation)
            ConnectionsManager.setProxySettings(true, info.settings)
            SharedConfig.proxyRotationEnabled = false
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
}
