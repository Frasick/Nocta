/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Keeps one lightweight push stream open while the app process is alive.
 * The mini proxy (or the owner's app) sends a ping when badges/gifts change,
 * and we immediately pull the fresh JSON instead of waiting for a manual
 * refresh or restarting the app. There is no periodic timer here.
 */
public final class NoctaSync {

    private static volatile boolean started;
    private static final Object LOCK = new Object();
    private static long lastHandled;
    private static volatile long lastPingAt;
    private static volatile long lastPullAt;

    private NoctaSync() {
    }

    public static void start() {
        if (started) {
            return;
        }
        started = true;
        final Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    HttpURLConnection connection = null;
                    try {
                        final URL url = new URL("https://ntfy.sh/" + NoctaProxy.UPDATE_TOPIC + "/json");
                        connection = (HttpURLConnection) url.openConnection();
                        connection.setConnectTimeout(15000);
                        connection.setReadTimeout(0);
                        connection.setRequestProperty("Accept", "application/x-ndjson");
                        final int code = connection.getResponseCode();
                        if (code >= 200 && code < 300) {
                            final BufferedReader reader = new BufferedReader(
                                    new InputStreamReader(connection.getInputStream(), "UTF-8"));
                            String line;
                            while ((line = reader.readLine()) != null) {
                                if (line.contains("message")
                                        && (line.contains("gifts") || line.contains("badges") || line.contains("banners")
                                        || line.contains("avatars") || line.contains("global") || line.contains("all"))) {
                                    handle(line);
                                }
                            }
                            reader.close();
                        }
                    } catch (Throwable e) {
                        FileLog.d("Nocta sync stream: " + e);
                    } finally {
                        if (connection != null) {
                            connection.disconnect();
                        }
                    }
                    try {
                        Thread.sleep(4000L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "NoctaSync");
        thread.setDaemon(true);
        thread.start();

        // The push stream is best-effort: if a ping is missed, banners must still
        // refresh within a minute and gifts/badges within two minutes without restarting the app.
        final Thread refresh = new Thread(new Runnable() {
            @Override
            public void run() {
                NoctaGifts.flushPending();
                NoctaGifts.backfillSenderIdentity();
                NoctaAvatarShapes.refreshRemote(true);
                NoctaGlobal.refreshRemote(true);
                long lastSlow = 0L;
                while (true) {
                    try {
                        Thread.sleep(60_000L);
                    } catch (InterruptedException e) {
                        return;
                    }
                    try {
                        final long now = System.currentTimeMillis();
                        final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
                        final long openId = NoctaBanners.currentProfile();
                        NoctaBanners.refreshFor(openId > 0 ? openId : selfId, true, null);
                        lastPullAt = now;
                        if (now - lastSlow >= 120_000L) {
                            lastSlow = now;
                            NoctaGifts.flushPending();
                            NoctaGifts.backfillSenderIdentity();
                            NoctaGifts.refreshRemote(true);
                            NoctaRanks.refreshRemote(true);
                            NoctaAvatarShapes.refreshRemote(true);
                            NoctaGlobal.refreshRemote(true);
                        }
                    } catch (Throwable e) {
                        FileLog.d("Nocta periodic refresh: " + e);
                    }
                }
            }
        }, "NoctaRefresh");
        refresh.setDaemon(true);
        refresh.start();
    }

    public static long lastPingAt() {
        return lastPingAt;
    }

    public static long lastPullAt() {
        return lastPullAt;
    }

    private static void handle(String line) {
        final long now = System.currentTimeMillis();
        synchronized (LOCK) {
            if (now - lastHandled < 1200L) {
                return;
            }
            lastHandled = now;
        }
        lastPingAt = now;
        lastPullAt = now;
        final boolean gifts = line.contains("gifts") || line.contains("all");
        final boolean badges = line.contains("badges") || line.contains("all");
        final boolean banners = line.contains("banners") || line.contains("all");
        final boolean avatars = line.contains("avatars") || line.contains("all");
        final boolean global = line.contains("global") || line.contains("all");
        if (avatars) {
            NoctaAvatarShapes.refreshRemote(true);
        }
        if (global) {
            NoctaGlobal.refreshRemote(true);
            NoctaOverlayView.notifyChanged();
        }
        if (gifts) {
            NoctaGifts.refreshRemote(true);
            NoctaGifts.backfillSenderIdentity();
        }
        if (badges) {
            NoctaRanks.refreshRemote(true);
        }
        if (banners) {
            final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            final long openId = NoctaBanners.currentProfile();
            NoctaBanners.refreshFor(openId > 0 ? openId : selfId, true, null);
        }
    }
}
