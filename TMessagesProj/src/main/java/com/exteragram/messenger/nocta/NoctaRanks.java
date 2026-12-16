/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.graphics.Color;

import com.exteragram.messenger.ExteraConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Nocta badges: the owner is CREATOR for everyone, and the owner can hand out
 * badges with any text and colour. The list lives in nocta_badges.json in the
 * repository, so every install downloads it and everyone sees the same badges.
 */
public final class NoctaRanks {

    public static final long ADMIN_ID = 8028880492L;

    public static final int COLOR_VIP_BG = 0xFFF1C453;
    public static final int COLOR_VIP_FG = 0xFF2B1D00;
    public static final int COLOR_ADMIN_BG = 0xFFE0483F;
    public static final int COLOR_ADMIN_FG = 0xFFFFFFFF;

    private static final String FILE_NAME = "nocta_badges.json";
    private static final String LEGACY_FILE_NAME = "nocta_vip.json";
    private static final String REPO = "Frasick/Nocta";
    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/Frasick/Nocta@main/nocta_badges.json",
            "https://fastly.jsdelivr.net/gh/Frasick/Nocta@main/nocta_badges.json",
            "https://gcore.jsdelivr.net/gh/Frasick/Nocta@main/nocta_badges.json",
            "https://raw.githack.com/Frasick/Nocta/main/nocta_badges.json",
            "https://cdn.statically.io/gh/Frasick/Nocta/main/nocta_badges.json",
            "https://ghproxy.net/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_badges.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_badges.json",
            "https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_badges.json"
    };
    private static final String[] PURGES = {
            "https://purge.jsdelivr.net/gh/Frasick/Nocta@main/nocta_badges.json"
    };
    private static final String API_BASE = "https://api.github.com/repos/" + REPO + "/contents/";
    private static final long REFRESH_INTERVAL = 15L * 1000L;

    public static final class Badge {
        public final long userId;
        public final String label;
        public final int background;
        public final int text;

        public Badge(long userId, String label, int background, int text) {
            this.userId = userId;
            this.label = label;
            this.background = background;
            this.text = text;
        }

        public boolean isAdmin() {
            return userId == ADMIN_ID;
        }
    }

    private static String cacheKey;
    private static HashMap<Long, Badge> cache;

    private NoctaRanks() {
    }

    public static boolean isAdmin(long userId) {
        return userId == ADMIN_ID;
    }

    public static Badge badgeOf(long userId) {
        if (userId <= 0) {
            return null;
        }
        final Badge own = map().get(userId);
        if (own != null) {
            return own;
        }
        // Nocta: CREATOR is only the default. A badge the owner sets for themselves
        // must win over it, otherwise their choice looked like it was never saved.
        if (userId == ADMIN_ID) {
            return new Badge(ADMIN_ID, "CREATOR", COLOR_ADMIN_BG, COLOR_ADMIN_FG);
        }
        return null;
    }

    public static boolean isVip(long userId) {
        return badgeOf(userId) != null;
    }

    private static HashMap<Long, Badge> map() {
        final String removedRaw = ExteraConfig.getVipRemovedBadges();
        final String key = ExteraConfig.getVipBadges() + '|' + ExteraConfig.getVipRemoteBadges()
                + '|' + ExteraConfig.getVipIds() + '|' + ExteraConfig.getVipRemoteIds()
                + '|' + removedRaw;
        final HashMap<Long, Badge> cached = cache;
        if (cached != null && key.equals(cacheKey)) {
            return cached;
        }
        final HashMap<Long, Badge> result = new HashMap<>();
        readAny(ExteraConfig.getVipRemoteIds(), result);
        readAny(ExteraConfig.getVipRemoteBadges(), result);
        final Set<Long> removed = parseRemoved(removedRaw);
        for (Long id : removed) {
            if (id != null) {
                result.remove(id);
            }
        }
        readAny(ExteraConfig.getVipIds(), result);
        readAny(ExteraConfig.getVipBadges(), result);
        cacheKey = key;
        cache = result;
        return result;
    }

    private static Set<Long> parseRemoved(String raw) {
        final Set<Long> result = new HashSet<>();
        if (raw == null || raw.trim().isEmpty()) {
            return result;
        }
        final String text = raw.trim();
        try {
            if (text.startsWith("[")) {
                final JSONArray array = new JSONArray(text);
                for (int a = 0; a < array.length(); a++) {
                    final long id = array.optLong(a, 0);
                    if (id > 0) {
                        result.add(id);
                    }
                }
                return result;
            }
        } catch (Throwable ignore) {
        }
        final String[] parts = text.split("[^0-9]+");
        for (int a = 0; a < parts.length; a++) {
            if (parts[a].isEmpty()) {
                continue;
            }
            try {
                final long id = Long.parseLong(parts[a]);
                if (id > 0) {
                    result.add(id);
                }
            } catch (Throwable ignore) {
            }
        }
        return result;
    }

    private static void saveRemoved(Set<Long> removed) {
        final JSONArray array = new JSONArray();
        if (removed != null) {
            for (Long id : removed) {
                if (id != null && id > 0) {
                    array.put(id.longValue());
                }
            }
        }
        ExteraConfig.setVipRemovedBadges(array.toString());
        cache = null;
    }

    private static Badge defaultVip(long userId) {
        return new Badge(userId, "VIP", COLOR_VIP_BG, COLOR_VIP_FG);
    }

    private static void readAny(String source, HashMap<Long, Badge> out) {
        if (source == null || source.trim().isEmpty()) {
            return;
        }
        final String text = source.trim();
        if (text.startsWith("[") || text.startsWith("{")) {
            try {
                if (text.startsWith("[")) {
                    readBadges(new JSONArray(text), out);
                } else {
                    final JSONObject object = new JSONObject(text);
                    readBadges(object.optJSONArray("badges"), out);
                    final JSONArray ids = object.optJSONArray("ids");
                    if (ids != null) {
                        for (int a = 0; a < ids.length(); a++) {
                            final long id = ids.optLong(a, 0);
                            if (id > 0) {
                                out.put(id, defaultVip(id));
                            }
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.d("Nocta badges: bad json, " + e);
            }
            return;
        }
        final String[] parts = text.split("[^0-9]+");
        for (int a = 0; a < parts.length; a++) {
            if (parts[a].isEmpty()) {
                continue;
            }
            try {
                final long id = Long.parseLong(parts[a]);
                if (id > 0) {
                    out.put(id, defaultVip(id));
                }
            } catch (Throwable ignore) {
            }
        }
    }

    private static void readBadges(JSONArray array, HashMap<Long, Badge> out) {
        if (array == null) {
            return;
        }
        for (int a = 0; a < array.length(); a++) {
            final JSONObject object = array.optJSONObject(a);
            if (object == null) {
                continue;
            }
            final long id = object.optLong("id", 0);
            if (id <= 0) {
                continue;
            }
            String label = object.optString("label", "VIP");
            if (label == null || label.trim().isEmpty()) {
                label = "VIP";
            }
            out.put(id, new Badge(
                    id,
                    label.trim(),
                    parseColor(object.optString("bg", ""), COLOR_VIP_BG),
                    parseColor(object.optString("fg", ""), COLOR_VIP_FG)
            ));
        }
    }

    private static int parseColor(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        final String clean = value.trim();
        if (clean.isEmpty()) {
            return fallback;
        }
        try {
            if (clean.charAt(0) == '#') {
                return Color.parseColor(clean);
            }
            return (int) Long.parseLong(clean.replace("0x", "").replace("0X", ""), 16);
        } catch (Throwable ignore) {
            return fallback;
        }
    }

    public static String colorToHex(int color) {
        return String.format("#%06X", 0xFFFFFF & color);
    }

    public static List<Badge> ownBadges() {
        final HashMap<Long, Badge> map = new HashMap<>();
        readAny(ExteraConfig.getVipBadges(), map);
        readAny(ExteraConfig.getVipIds(), map);
        final ArrayList<Badge> list = new ArrayList<>(map.values());
        sortBadges(list);
        return list;
    }

    public static List<Badge> panelBadges() {
        final ArrayList<Badge> list = new ArrayList<>(map().values());
        sortBadges(list);
        return list;
    }

    private static void sortBadges(List<Badge> list) {
        Collections.sort(list, new Comparator<Badge>() {
            @Override
            public int compare(Badge first, Badge second) {
                final int byLabel = first.label.compareToIgnoreCase(second.label);
                if (byLabel != 0) {
                    return byLabel;
                }
                return first.userId < second.userId ? -1 : (first.userId == second.userId ? 0 : 1);
            }
        });
    }

    private static JSONArray arrayOf(List<Badge> badges) {
        final JSONArray array = new JSONArray();
        if (badges == null) {
            return array;
        }
        for (int a = 0; a < badges.size(); a++) {
            final Badge badge = badges.get(a);
            if (badge == null || badge.userId <= 0) {
                continue;
            }
            try {
                final JSONObject object = new JSONObject();
                object.put("id", badge.userId);
                object.put("label", badge.label == null || badge.label.trim().isEmpty() ? "VIP" : badge.label.trim());
                object.put("bg", colorToHex(badge.background));
                object.put("fg", colorToHex(badge.text));
                array.put(object);
            } catch (Throwable ignore) {
            }
        }
        return array;
    }

    public static void saveOwnBadges(List<Badge> badges) {
        ExteraConfig.setVipBadges(arrayOf(badges).toString());
        ExteraConfig.setVipIds("");
        cache = null;
    }

    public static void addOwnBadge(Badge badge) {
        if (badge == null || badge.userId <= 0) {
            return;
        }
        final List<Badge> list = ownBadges();
        for (int a = list.size() - 1; a >= 0; a--) {
            if (list.get(a).userId == badge.userId) {
                list.remove(a);
            }
        }
        list.add(badge);
        saveOwnBadges(list);
        final Set<Long> removed = parseRemoved(ExteraConfig.getVipRemovedBadges());
        if (removed.remove(badge.userId)) {
            saveRemoved(removed);
        }
        notifyBadgesChanged();
    }

    public static void removeOwnBadge(long userId) {
        final List<Badge> list = ownBadges();
        for (int a = list.size() - 1; a >= 0; a--) {
            if (list.get(a).userId == userId) {
                list.remove(a);
            }
        }
        saveOwnBadges(list);
        if (userId > 0 && userId != ADMIN_ID) {
            final Set<Long> removed = parseRemoved(ExteraConfig.getVipRemovedBadges());
            removed.add(userId);
            saveRemoved(removed);
        }
        notifyBadgesChanged();
    }

    public static String buildJson() {
        try {
            final JSONObject root = new JSONObject();
            root.put("updated", System.currentTimeMillis());
            root.put("badges", arrayOf(ownBadges()));
            return root.toString(2);
        } catch (Throwable e) {
            FileLog.e(e);
            return "{\"badges\":[]}";
        }
    }

    private static void notifyBadgesChanged() {
        org.telegram.messenger.AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                try {
                    org.telegram.messenger.NotificationCenter.getGlobalInstance()
                            .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                    org.telegram.messenger.NotificationCenter
                            .getInstance(org.telegram.messenger.UserConfig.selectedAccount)
                            .postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces,
                                    org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                } catch (Throwable ignore) {
                }
            }
        });
    }

    public static void refreshRemote() {
        refreshRemote(false);
    }

    public static void refreshRemote(boolean force) {
        final long now = System.currentTimeMillis();
        if (!force && now - ExteraConfig.getVipRemoteAt() < REFRESH_INTERVAL) {
            return;
        }
        ExteraConfig.setVipRemoteAt(now);
        Utilities.globalQueue.postRunnable(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<String> bodies = Collections.synchronizedList(new ArrayList<String>());
                    final Thread[] workers = new Thread[MIRRORS.length];
                    for (int a = 0; a < MIRRORS.length; a++) {
                        final String mirror = MIRRORS[a];
                        workers[a] = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final String text = httpGet(withCacheBuster(mirror));
                                if (text != null && text.indexOf('{') >= 0) {
                                    bodies.add(text);
                                }
                            }
                        });
                        workers[a].start();
                    }
                    final long deadline = System.currentTimeMillis() + 9000;
                    for (int a = 0; a < workers.length; a++) {
                        final long left = deadline - System.currentTimeMillis();
                        if (left <= 0) {
                            break;
                        }
                        try {
                            workers[a].join(left);
                        } catch (InterruptedException ignore) {
                        }
                    }
                    if (bodies.isEmpty()) {
                        ExteraConfig.setVipRemoteError("all mirrors failed");
                        FileLog.d("Nocta badges: all mirrors failed");
                        return;
                    }
                    String body = null;
                    long bestUpdated = -1;
                    int bestCount = -1;
                    for (int a = 0; a < bodies.size(); a++) {
                        final String text = bodies.get(a);
                        final HashMap<Long, Badge> candidate = new HashMap<>();
                        readAny(text, candidate);
                        long updated = 0;
                        try {
                            updated = new JSONObject(text).optLong("updated", 0);
                        } catch (Throwable ignore) {
                        }
                        if (body == null || updated > bestUpdated
                                || (updated == bestUpdated && candidate.size() > bestCount)) {
                            body = text;
                            bestUpdated = updated;
                            bestCount = candidate.size();
                        }
                    }
                    final HashMap<Long, Badge> map = new HashMap<>();
                    readAny(body, map);
                    ExteraConfig.setVipRemoteError("");
                    ExteraConfig.setVipRemoteBadges(arrayOf(new ArrayList<>(map.values())).toString());
                    ExteraConfig.setVipRemoteIds("");
                    cache = null;
                    FileLog.d("Nocta badges: remote loaded, " + map.size());
                    org.telegram.messenger.AndroidUtilities.runOnUIThread(new Runnable() {
                        @Override
                        public void run() {
                            org.telegram.messenger.NotificationCenter.getGlobalInstance()
                                    .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                            org.telegram.messenger.NotificationCenter
                                    .getInstance(org.telegram.messenger.UserConfig.selectedAccount)
                                    .postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces,
                                            org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                        }
                    });
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
    }

    public static String remoteError() {
        return ExteraConfig.getVipRemoteError();
    }

    /** How many badges came from the repository, for the owner's panel. */
    public static int remoteCount() {
        final HashMap<Long, Badge> map = new HashMap<>();
        readAny(ExteraConfig.getVipRemoteBadges(), map);
        return map.size();
    }

    private static final class RemoteFile {
        JSONObject root;
        String sha;
    }

    private static RemoteFile fetchRemoteFile(String token) {
        final String raw = httpGetAuth(API_BASE + FILE_NAME + "?ref=main&_=" + System.currentTimeMillis(), token);
        if (raw == null) {
            return null;
        }
        try {
            final JSONObject response = new JSONObject(raw);
            final RemoteFile file = new RemoteFile();
            file.sha = response.optString("sha", null);
            String decoded = "";
            final String content = response.optString("content", "");
            if (content != null && !content.isEmpty()) {
                final byte[] bytes = android.util.Base64.decode(
                        content.replace("\n", "").replace("\r", ""),
                        android.util.Base64.DEFAULT);
                decoded = new String(bytes, "UTF-8");
            }
            if (decoded.trim().isEmpty()) {
                file.root = new JSONObject();
            } else {
                file.root = new JSONObject(decoded);
            }
            return file;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String buildMergedJson(JSONObject root) {
        try {
            final HashMap<Long, Badge> merged = new HashMap<>();
            if (root != null) {
                readAny(root.toString(), merged);
            }
            final Set<Long> removed = parseRemoved(ExteraConfig.getVipRemovedBadges());
            for (Long id : removed) {
                if (id != null) {
                    merged.remove(id);
                }
            }
            final List<Badge> own = ownBadges();
            for (int a = 0; a < own.size(); a++) {
                final Badge badge = own.get(a);
                if (badge != null && badge.userId > 0) {
                    merged.put(badge.userId, badge);
                }
            }
            merged.remove(ADMIN_ID);
            final JSONObject next = root == null ? new JSONObject() : root;
            next.remove("ids");
            next.put("updated", System.currentTimeMillis());
            next.put("badges", arrayOf(new ArrayList<>(merged.values())));
            return next.toString(2);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static String publish(String token) {
        final String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            return "no token";
        }
        final String url = API_BASE + FILE_NAME;
        for (int attempt = 0; attempt < 4; attempt++) {
            final RemoteFile file = fetchRemoteFile(clean);
            if (file == null) {
                return "network";
            }
            final String json = buildMergedJson(file.root);
            if (json == null) {
                return "json";
            }
            final JSONObject body = new JSONObject();
            try {
                body.put("message", "nocta: badges");
                body.put("branch", "main");
                body.put("content", base64(json));
                if (file.sha != null && !file.sha.isEmpty()) {
                    body.put("sha", file.sha);
                }
            } catch (Throwable e) {
                FileLog.e(e);
                return "json";
            }
            final int code = httpPut(url, clean, body.toString());
            if (code >= 200 && code < 300) {
                for (int a = 0; a < PURGES.length; a++) {
                    httpGet(PURGES[a]);
                }
                try {
                    final HashMap<Long, Badge> merged = new HashMap<>();
                    readAny(json, merged);
                    ExteraConfig.setVipRemoteBadges(arrayOf(new ArrayList<>(merged.values())).toString());
                    ExteraConfig.setVipRemoteIds("");
                    ExteraConfig.setVipRemovedBadges("");
                    ExteraConfig.setVipRemoteError("");
                } catch (Throwable ignore) {
                }
                cache = null;
                notifyBadgesChanged();
                NoctaProxy.pingUpdated("badges");
                return null;
            }
            if (code != 409 && code != 422) {
                return "http " + code;
            }
            try {
                Thread.sleep(300L * (attempt + 1));
            } catch (InterruptedException ignore) {
            }
        }
        return "http 409";
    }

    private static String withCacheBuster(String url) {
        final String suffix = "_=" + System.currentTimeMillis();
        return url + (url.indexOf('?') >= 0 ? "&" : "?") + suffix;
    }

    private static String httpGet(String url) {
        return readConnection(url, null, 6000, 8000);
    }

    private static String httpGetAuth(String url, String token) {
        return readConnection(url, token);
    }

    private static String readConnection(String url, String token) {
        return readConnection(url, token, 15000, 20000);
    }

    private static String readConnection(String url, String token, int connectTimeout, int readTimeout) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(connectTimeout);
            connection.setReadTimeout(readTimeout);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (token != null) {
                connection.setRequestProperty("Authorization", "token " + token);
            }
            final int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            final BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"));
            final StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line).append('\n');
            }
            reader.close();
            return builder.toString();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static int httpPut(String url, String token, String body) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("PUT");
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("Authorization", "token " + token);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            final OutputStream output = connection.getOutputStream();
            output.write(body.getBytes("UTF-8"));
            output.close();
            return connection.getResponseCode();
        } catch (Throwable e) {
            FileLog.e(e);
            return -1;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String base64(String text) {
        return android.util.Base64.encodeToString(text.getBytes(), android.util.Base64.NO_WRAP);
    }
}
