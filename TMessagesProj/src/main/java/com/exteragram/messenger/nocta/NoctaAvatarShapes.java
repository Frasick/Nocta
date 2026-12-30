/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.SharedPreferences;
import android.graphics.Path;
import android.graphics.RectF;

import com.exteragram.messenger.ExteraConfig;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/**
 * Profile avatar shapes. The shape picked by a user is published to
 * nocta_avatars.json through the Nocta relay; every modded client downloads the
 * map and clips the profile avatar of that user to the same shape.
 */
public final class NoctaAvatarShapes {

    public static final String[] SHAPE_NAMES = {
            "Круг", "Скруглённый квадрат", "Квадрат", "Шестиугольник", "Ромб",
            "Звезда", "Щит", "Сердце", "Восьмиугольник", "Капля", "Арка", "Цветок"
    };

    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/Frasick/Nocta@main/nocta_avatars.json",
            "https://fastly.jsdelivr.net/gh/Frasick/Nocta@main/nocta_avatars.json",
            "https://gcore.jsdelivr.net/gh/Frasick/Nocta@main/nocta_avatars.json",
            "https://raw.githack.com/Frasick/Nocta/main/nocta_avatars.json",
            "https://cdn.statically.io/gh/Frasick/Nocta/main/nocta_avatars.json",
            "https://ghproxy.net/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_avatars.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_avatars.json",
            "https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_avatars.json"
    };
    private static final long REFRESH_INTERVAL = 45_000L;
    private static volatile long lastRefresh;
    private static volatile boolean loading;
    private static volatile String lastError = "";
    private static volatile String cacheRaw;
    private static volatile HashMap<Long, Integer> cacheMap;

    private NoctaAvatarShapes() {
    }

    private static SharedPreferences studio() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nocta_studio", 0);
    }

    private static SharedPreferences cachePrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nocta_avatars_cache", 0);
    }

    public static int ownShape() {
        return clampShape(studio().getInt("avatar_shape", 0));
    }

    public static String shapeName(int shape) {
        return SHAPE_NAMES[clampShape(shape)];
    }

    private static int clampShape(int shape) {
        return Math.max(0, Math.min(SHAPE_NAMES.length - 1, shape));
    }

    public static void setOwnShape(int shape) {
        final int value = clampShape(shape);
        studio().edit().putInt("avatar_shape", value).apply();
        final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        if (selfId > 0) {
            Thread thread = new Thread(() -> {
                final String error = NoctaProxy.sendAvatarShape(selfId, value);
                FileLog.d("Nocta avatar shape: publish self=" + value + " error=" + error);
                AndroidUtilities.runOnUIThread(() -> {
                    notifyUi();
                });
            }, "NoctaAvatarShapePublish");
            thread.setDaemon(true);
            thread.start();
        }
    }

    /** Any user (or the owner panel on behalf of someone) can publish a shape. */
    public static void publishShape(long userId, int shape) {
        if (userId <= 0) {
            return;
        }
        final int value = clampShape(shape);
        Thread thread = new Thread(() -> {
            final String error = NoctaProxy.sendAvatarShape(userId, value);
            FileLog.d("Nocta avatar shape: publish user=" + userId + " shape=" + value + " error=" + error);
        }, "NoctaAvatarShapeAdminPublish");
        thread.setDaemon(true);
        thread.start();
    }

    public static int shapeForUser(long userId) {
        if (userId <= 0) {
            return 0;
        }
        final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        if (userId == selfId) {
            return ownShape();
        }
        final HashMap<Long, Integer> map = remoteMap();
        final Integer value = map.get(userId);
        return value == null ? 0 : clampShape(value);
    }

    private static HashMap<Long, Integer> remoteMap() {
        final String raw = cachePrefs().getString("json", "");
        final String oldRaw = cacheRaw;
        final HashMap<Long, Integer> oldMap = cacheMap;
        if (oldMap != null && raw.equals(oldRaw)) {
            return oldMap;
        }
        final HashMap<Long, Integer> map = parse(raw);
        cacheRaw = raw;
        cacheMap = map;
        return map;
    }

    private static HashMap<Long, Integer> parse(String raw) {
        final HashMap<Long, Integer> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return map;
        }
        try {
            final JSONObject root = new JSONObject(raw);
            final JSONObject shapes = root.optJSONObject("shapes");
            if (shapes != null) {
                final java.util.Iterator<String> keys = shapes.keys();
                while (keys.hasNext()) {
                    final String key = keys.next();
                    try {
                        final long id = Long.parseLong(key);
                        final int shape = shapes.optInt(key, -1);
                        if (id > 0 && shape >= 0) {
                            map.put(id, clampShape(shape));
                        }
                    } catch (Throwable ignore) {
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return map;
    }

    public static int remoteCount() {
        return remoteMap().size();
    }

    public static String remoteError() {
        return lastError;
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
                final String old = cachePrefs().getString("json", "");
                if (!best.equals(old)) {
                    cachePrefs().edit().putString("json", best).apply();
                    cacheRaw = null;
                    cacheMap = null;
                    lastError = "";
                    AndroidUtilities.runOnUIThread(() -> {
                        notifyUi();
                        try {
                            NotificationCenter.getInstance(UserConfig.selectedAccount)
                                    .postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                        } catch (Throwable ignore) {
                        }
                    });
                } else {
                    lastError = "";
                }
                FileLog.d("Nocta avatar shapes: remote loaded=" + parse(best).size());
            } catch (Throwable e) {
                lastError = String.valueOf(e);
            } finally {
                loading = false;
            }
        }, "NoctaAvatarShapeRefresh");
        thread.setDaemon(true);
        thread.start();
    }

    private static void notifyUi() {
        try {
            NotificationCenter.getInstance(UserConfig.selectedAccount)
                    .postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        } catch (Throwable ignore) {
        }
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

    /** Clips the canvas to the chosen avatar shape. Shape 0 keeps the native circle/round rect. */
    public static void clip(Path out, RectF r, int shape) {
        out.reset();
        final float cx = r.centerX();
        final float cy = r.centerY();
        final float w = r.width();
        final float h = r.height();
        final float rx = w / 2f;
        final float ry = h / 2f;
        final float min = Math.min(w, h);
        switch (clampShape(shape)) {
            case 0:
                out.addOval(r, Path.Direction.CW);
                break;
            case 1:
                out.addRoundRect(r, min * 0.32f, min * 0.32f, Path.Direction.CW);
                break;
            case 2:
                out.addRoundRect(r, min * 0.14f, min * 0.14f, Path.Direction.CW);
                break;
            case 3:
                addPolygon(out, cx, cy, rx, ry, 6, -90f);
                break;
            case 4:
                addPolygon(out, cx, cy, rx, ry, 4, -90f);
                break;
            case 5:
                addStar(out, cx, cy, rx, ry, 5, 0.47f, -90f);
                break;
            case 6:
                out.moveTo(r.left, r.top + h * 0.12f);
                out.quadTo(cx, r.top - h * 0.04f, r.right, r.top + h * 0.12f);
                out.lineTo(r.right, r.top + h * 0.56f);
                out.quadTo(r.right, r.top + h * 0.86f, cx, r.bottom);
                out.quadTo(r.left, r.top + h * 0.86f, r.left, r.top + h * 0.56f);
                out.close();
                break;
            case 7:
                out.moveTo(cx, r.bottom);
                out.cubicTo(r.left - w * 0.06f, r.top + h * 0.62f, r.left + w * 0.05f, r.top + h * 0.04f, cx, r.top + h * 0.30f);
                out.cubicTo(r.right - w * 0.05f, r.top + h * 0.04f, r.right + w * 0.06f, r.top + h * 0.62f, cx, r.bottom);
                out.close();
                break;
            case 8:
                addPolygon(out, cx, cy, rx, ry, 8, 22.5f);
                break;
            case 9:
                out.moveTo(cx, r.top);
                out.cubicTo(r.right, r.top + h * 0.34f, r.right, r.bottom, cx, r.bottom);
                out.cubicTo(r.left, r.bottom, r.left, r.top + h * 0.34f, cx, r.top);
                out.close();
                break;
            case 10:
                out.moveTo(r.left, r.bottom);
                out.lineTo(r.left, cy);
                out.arcTo(new RectF(r.left, r.top, r.right, r.top + w), 180f, 180f, false);
                out.lineTo(r.right, r.bottom);
                out.close();
                break;
            case 11:
                addStar(out, cx, cy, rx, ry, 8, 0.72f, -90f);
                break;
            default:
                out.addOval(r, Path.Direction.CW);
                break;
        }
    }

    private static void addPolygon(Path out, float cx, float cy, float rx, float ry, int sides, float startDeg) {
        for (int i = 0; i < sides; i++) {
            final double a = Math.toRadians(startDeg + i * 360.0 / sides);
            final float x = cx + (float) Math.cos(a) * rx;
            final float y = cy + (float) Math.sin(a) * ry;
            if (i == 0) {
                out.moveTo(x, y);
            } else {
                out.lineTo(x, y);
            }
        }
        out.close();
    }

    private static void addStar(Path out, float cx, float cy, float rx, float ry, int points, float inner, float startDeg) {
        for (int i = 0; i < points * 2; i++) {
            final boolean outer = i % 2 == 0;
            final double a = Math.toRadians(startDeg + i * 180.0 / points);
            final float f = outer ? 1f : inner;
            final float x = cx + (float) Math.cos(a) * rx * f;
            final float y = cy + (float) Math.sin(a) * ry * f;
            if (i == 0) {
                out.moveTo(x, y);
            } else {
                out.lineTo(x, y);
            }
        }
        out.close();
    }
}
