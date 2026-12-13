/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.github

import android.content.SharedPreferences
import com.exteragram.messenger.utils.network.ExteraHttpClient
import okhttp3.Dns
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.Utilities
import java.net.InetAddress
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * GitHub contribution graph for the nickname set in Nocta settings.
 *
 * Data comes from the public contributions endpoint of the profile page, with a JSON mirror as a
 * fallback. The result is cached for a week and refreshed on demand.
 */
object GithubContributions {

    private const val PREFS = "nocta_github"
    private const val KEY = "snapshot"
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    class Snapshot(
        @JvmField val username: String,
        @JvmField val total: Int,
        /** Monday-first levels, one cell per day, already padded to weekday boundaries. */
        @JvmField val levels: IntArray,
        @JvmField val fetchedAt: Long
    )

    fun interface Callback {
        fun onResult(snapshot: Snapshot?)
    }

    @Volatile
    private var loading = false

    private fun prefs(): SharedPreferences =
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0)

    fun cached(): Snapshot? {
        val raw = prefs().getString(KEY, null) ?: return null
        return try {
            val root = JSONObject(raw)
            val array = root.optJSONArray("levels") ?: return null
            Snapshot(
                root.optString("username"),
                root.optInt("total", 0),
                IntArray(array.length()) { array.optInt(it, 0) },
                root.optLong("fetchedAt", 0L)
            )
        } catch (t: Throwable) {
            null
        }
    }

    fun refresh(username: String, force: Boolean, callback: Callback) {
        val name = username.trim().removePrefix("@")
        if (name.isEmpty()) {
            callback.onResult(null)
            return
        }
        val cached = cached()
        if (!force && cached != null && cached.username.equals(name, true) &&
            System.currentTimeMillis() - cached.fetchedAt < WEEK_MS) {
            callback.onResult(cached)
            return
        }
        if (loading) {
            if (cached != null) {
                callback.onResult(cached)
            }
            return
        }
        loading = true
        Utilities.globalQueue.postRunnable {
            var snapshot: Snapshot? = null
            try {
                snapshot = download(name)
            } catch (t: Throwable) {
                FileLog.e(t)
            }
            if (snapshot != null) {
                save(snapshot)
            }
            loading = false
            val result = snapshot
            AndroidUtilities.runOnUIThread { callback.onResult(result) }
        }
    }

    private fun save(snapshot: Snapshot) {
        try {
            val root = JSONObject()
            root.put("username", snapshot.username)
            root.put("total", snapshot.total)
            val array = JSONArray()
            for (level in snapshot.levels) {
                array.put(level)
            }
            root.put("levels", array)
            root.put("fetchedAt", snapshot.fetchedAt)
            prefs().edit().putString(KEY, root.toString()).apply()
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    private fun download(name: String): Snapshot? {
        val json = httpGet("https://github-contributions-api.jogruber.de/v4/" + name + "?y=last")
        if (json != null) {
            val snapshot = parseJson(json, name)
            if (snapshot != null && snapshot.levels.isNotEmpty()) {
                return snapshot
            }
        }
        val html = httpGet("https://github.com/users/" + name + "/contributions")
        return html?.let { parseHtml(it, name) }
    }

    private fun parseJson(json: String, name: String): Snapshot? {
        return try {
            val root = JSONObject(json)
            val total = root.optJSONObject("total")?.optInt("lastYear", 0) ?: 0
            val contributions = root.optJSONArray("contributions") ?: return null
            val dates = ArrayList<String>(contributions.length())
            val levels = ArrayList<Int>(contributions.length())
            for (i in 0 until contributions.length()) {
                val item = contributions.optJSONObject(i) ?: continue
                dates.add(item.optString("date"))
                levels.add(item.optInt("level", 0))
            }
            if (dates.isEmpty()) {
                return null
            }
            Snapshot(name, total, align(dates, levels), System.currentTimeMillis())
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }

    private fun parseHtml(html: String, name: String): Snapshot? {
        val dates = ArrayList<String>()
        val levels = ArrayList<Int>()
        for (chunk in html.split("<td")) {
            val date = Regex("data-date=\"([^\"]+)\"").find(chunk)?.groupValues?.get(1) ?: continue
            val level = Regex("data-level=\"(\\d)\"").find(chunk)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            dates.add(date)
            levels.add(level)
        }
        if (dates.isEmpty()) {
            return null
        }
        val total = Regex("([0-9,]+)\\s+contributions? in the last year").find(html)
            ?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: 0
        return Snapshot(name, total, align(dates, levels), System.currentTimeMillis())
    }

    /** Pad the beginning so the first cell falls on its real weekday. */
    private fun align(dates: List<String>, levels: List<Int>): IntArray {
        val offset = weekday(dates[0])
        val result = IntArray(offset + levels.size)
        for (i in levels.indices) {
            result[offset + i] = levels[i]
        }
        return result
    }

    private fun weekday(date: String): Int {
        return try {
            val calendar = Calendar.getInstance()
            calendar.time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date) ?: return 0
            (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7
        } catch (t: Throwable) {
            0
        }
    }

    private val client by lazy {
        ExteraHttpClient.client.newBuilder()
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    try {
                        return Dns.SYSTEM.lookup(hostname)
                    } catch (e: UnknownHostException) {
                        val ip = doh(hostname) ?: throw e
                        return listOf(InetAddress.getByName(ip))
                    }
                }
            })
            .build()
    }

    private fun doh(hostname: String): String? {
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
                    val answers = body?.let { org.json.JSONObject(it).optJSONArray("Answer") }
                    if (answers == null) {
                        return@use
                    }
                    for (i in 0 until answers.length()) {
                        val item = answers.optJSONObject(i) ?: continue
                        val data = item.optString("data")
                        if (item.optInt("type", 1) == 1 && data.count { it == '.' } == 3) {
                            return data
                        }
                    }
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
        return null
    }

    private fun httpGet(url: String): String? {
        return try {
            val request = Request.Builder().url(url).header("User-Agent", "Nocta").build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        }
    }
}
