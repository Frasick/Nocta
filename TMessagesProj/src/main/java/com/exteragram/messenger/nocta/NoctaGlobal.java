/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.SharedPreferences;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Owner-published global Nocta defaults (nocta_global.json). Users who never
 * touched an option inherit what the admin chose in the panel.
 */
public final class NoctaGlobal {

    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/Frasick/Nocta@main/nocta_global.json",
            "https://fastly.jsdelivr.net/gh/Frasick/Nocta@main/nocta_global.json",
            "https://gcore.jsdelivr.net/gh/Frasick/Nocta@main/nocta_global.json",
            "https://raw.githack.com/Frasick/Nocta/main/nocta_global.json",
            "https://cdn.statically.io/gh/Frasick/Nocta/main/nocta_global.json",
            "https://ghproxy.net/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_global.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_global.json",
            "https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_global.json"
    };
    private static final long REFRESH_INTERVAL = 60_000L;
    private static volatile long lastRefresh;
    private static volatile boolean loading;
    private static volatile String lastError = "";

    private NoctaGlobal() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nocta_global_cache", 0);
    }

    private static JSONObject cached() {
        final String raw = prefs().getString("json", "");
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return new JSONObject(raw);
        } catch (Throwable ignore) {
            return null;
        }
    }

    public static int effectMode() {
        final JSONObject o = cached();
        return o == null ? -1 : o.optInt("effect", -1);
    }

    public static int effectDensity() {
        final JSONObject o = cached();
        return o == null ? -1 : o.optInt("density", -1);
    }

    public static int effectSpeed() {
        final JSONObject o = cached();
        return o == null ? -1 : o.optInt("speed", -1);
    }

    public static int effectTint() {
        final JSONObject o = cached();
        return o == null ? -1 : o.optInt("tint", -1);
    }

    public static String lastError() {
        return lastError;
    }

    public static long updated() {
        final JSONObject o = cached();
        return o == null ? 0L : o.optLong("updated", 0L);
    }

    public static void refreshRemote(boolean force) {
        final long now = System.currentTimeMillis();
        if (loading || (!force && now - lastRefresh < REFRESH_INTERVAL)) {
            return;
        }
        loading = true;
        lastRefresh = now;
        Thread thread = new Thread(() -> {
            try {
                final List<String> bodies = Collections.synchronizedList(new ArrayList<>());
                final Thread[] workers = new Thread[MIRRORS.length];
                for (int i = 0; i < MIRRORS.length; i++) {
                    final String url = MIRRORS[i];
                    workers[i] = new Thread(() -> {
                        try {
                            final String text = httpGet(url + "?_=" + System.currentTimeMillis());
                            if (text != null && text.indexOf('{') >= 0) {
                                bodies.add(text);
                            }
                        } catch (Throwable ignore) {
                        }
                    });
                    workers[i].start();
                }
                final long deadline = System.currentTimeMillis() + 9000;
                for (Thread worker : workers) {
                    final long left = deadline - System.currentTimeMillis();
                    if (left <= 0) {
                        break;
                    }
                    try {
                        worker.join(left);
                    } catch (InterruptedException ignore) {
                    }
                }
                if (bodies.isEmpty()) {
                    lastError = "all mirrors failed";
                    return;
                }
                String best = null;
                long bestUpdated = -1;
                for (String body : bodies) {
                    try {
                        final JSONObject obj = new JSONObject(body);
                        final long updated = obj.optLong("updated", 0);
                        if (best == null || updated > bestUpdated) {
                            best = body;
                            bestUpdated = updated;
                        }
                    } catch (Throwable ignore) {
                    }
                }
                if (best == null) {
                    lastError = "bad json";
                    return;
                }
                final JSONObject obj = new JSONObject(best);
                final String old = prefs().getString("json", "");
                if (!best.equals(old)) {
                    prefs().edit().putString("json", best).apply();
                    lastError = "";
                    AndroidUtilities.runOnUIThread(() -> {
                        NoctaOverlayView.notifyChanged();
                        try {
                            org.telegram.messenger.NotificationCenter.getInstance(
                                    org.telegram.messenger.UserConfig.selectedAccount)
                                    .postNotificationName(org.telegram.messenger.NotificationCenter.reloadInterface);
                        } catch (Throwable ignore) {
                        }
                    });
                } else {
                    lastError = "";
                }
                FileLog.d("Nocta global: loaded effect=" + obj.optInt("effect", -1));
            } catch (Throwable e) {
                lastError = String.valueOf(e);
            } finally {
                loading = false;
            }
        }, "NoctaGlobalRefresh");
        thread.setDaemon(true);
        thread.start();
    }

    private static String httpGet(String urlString) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(urlString).openConnection();
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(7000);
            connection.setRequestProperty("User-Agent", "Nocta");
            if (connection.getResponseCode() != 200) {
                return null;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            return sb.toString();
        } catch (Throwable ignore) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
