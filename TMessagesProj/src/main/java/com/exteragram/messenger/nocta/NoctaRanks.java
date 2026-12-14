/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Nocta ranks: the owner of the mod is an admin for everyone who installs it,
 * and the admin can hand out VIP marks. VIP ids are kept in a small file in the
 * repository, so every Nocta build fetches the same list.
 */
public final class NoctaRanks {

    public static final long ADMIN_ID = 8028880492L;

    public static final int RANK_NONE = 0;
    public static final int RANK_VIP = 1;
    public static final int RANK_ADMIN = 2;

    private static final String VIP_RAW_URL = "https://raw.githubusercontent.com/Frasick/exteraGram/main/nocta_vip.json";
    private static final String VIP_API_URL = "https://api.github.com/repos/Frasick/exteraGram/contents/nocta_vip.json";

    private static String cacheSource;
    private static long[] cacheIds;

    private NoctaRanks() {
    }

    public static boolean isAdmin(long userId) {
        return userId == ADMIN_ID;
    }

    public static int rankOf(long userId) {
        if (userId == 0) {
            return RANK_NONE;
        }
        if (userId == ADMIN_ID) {
            return RANK_ADMIN;
        }
        return isVip(userId) ? RANK_VIP : RANK_NONE;
    }

    public static boolean isVip(long userId) {
        final long[] ids = vipIds();
        for (int a = 0; a < ids.length; a++) {
            if (ids[a] == userId) {
                return true;
            }
        }
        return false;
    }

    public static long[] vipIds() {
        final String source = ExteraConfig.getVipIds() + "|" + ExteraConfig.getVipRemoteIds();
        final long[] cached = cacheIds;
        if (cached != null && source.equals(cacheSource)) {
            return cached;
        }
        final ArrayList<Long> list = new ArrayList<>();
        readIds(ExteraConfig.getVipIds(), list);
        readIds(ExteraConfig.getVipRemoteIds(), list);
        final long[] result = new long[list.size()];
        for (int a = 0; a < result.length; a++) {
            result[a] = list.get(a);
        }
        cacheSource = source;
        cacheIds = result;
        return result;
    }

    private static void readIds(String source, ArrayList<Long> out) {
        if (source == null || source.isEmpty()) {
            return;
        }
        final String[] parts = source.split("[^0-9]+");
        for (int a = 0; a < parts.length; a++) {
            if (parts[a].isEmpty()) {
                continue;
            }
            try {
                final long id = Long.parseLong(parts[a]);
                if (id > 0 && !out.contains(id)) {
                    out.add(id);
                }
            } catch (Throwable ignore) {
            }
        }
    }

    public static List<Long> ownIds() {
        final ArrayList<Long> list = new ArrayList<>();
        readIds(ExteraConfig.getVipIds(), list);
        return list;
    }

    public static void saveOwnIds(List<Long> ids) {
        final StringBuilder builder = new StringBuilder();
        for (int a = 0; a < ids.size(); a++) {
            final Long id = ids.get(a);
            if (id == null || id <= 0) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(id);
        }
        ExteraConfig.setVipIds(builder.toString());
        cacheIds = null;
    }

    public static void addOwnId(long id) {
        if (id <= 0) {
            return;
        }
        final List<Long> ids = ownIds();
        if (!ids.contains(id)) {
            ids.add(id);
            saveOwnIds(ids);
        }
    }

    public static void removeOwnId(long id) {
        final List<Long> ids = ownIds();
        if (ids.remove(Long.valueOf(id))) {
            saveOwnIds(ids);
        }
    }

    public static String buildJson() {
        final List<Long> ids = ownIds();
        final StringBuilder builder = new StringBuilder("{\n  \"ids\": [");
        for (int a = 0; a < ids.size(); a++) {
            if (a > 0) {
                builder.append(", ");
            }
            builder.append(ids.get(a));
        }
        builder.append("]\n}\n");
        return builder.toString();
    }

    /** Downloads the shared VIP list at most twice a day. */
    public static void refreshRemote() {
        final long now = System.currentTimeMillis();
        if (now - ExteraConfig.getVipRemoteAt() < 12L * 60L * 60L * 1000L) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            final String body = httpGet(VIP_RAW_URL);
            if (body == null) {
                return;
            }
            final StringBuilder ids = new StringBuilder();
            final String[] parts = body.split("[^0-9]+");
            for (int a = 0; a < parts.length; a++) {
                if (parts[a].isEmpty() || parts[a].length() > 18) {
                    continue;
                }
                try {
                    final long id = Long.parseLong(parts[a]);
                    if (id > 1000 && id != ADMIN_ID) {
                        if (ids.length() > 0) {
                            ids.append(',');
                        }
                        ids.append(id);
                    }
                } catch (Throwable ignore) {
                }
            }
            if (ids.length() > 0) {
                ExteraConfig.setVipRemoteIds(ids.toString());
                cacheIds = null;
            }
            ExteraConfig.setVipRemoteAt(now);
        });
    }

    /** Uploads the list to the repository so that every Nocta user sees it. */
    public static String publish(String token) {
        final String cleanToken = token == null ? "" : token.trim();
        if (cleanToken.isEmpty()) {
            return "no token";
        }
        final String json = buildJson();
        String sha = null;
        final String existing = httpGetAuth(VIP_API_URL + "?ref=main", cleanToken);
        if (existing != null) {
            sha = jsonStringField(existing, "sha");
        }
        final StringBuilder body = new StringBuilder();
        body.append("{\"message\":\"nocta: update vip list\",\"branch\":\"main\",\"content\":\"");
        body.append(base64(json));
        body.append('"');
        if (sha != null && !sha.isEmpty()) {
            body.append(",\"sha\":\"").append(sha).append('"');
        }
        body.append('}');
        final int code = httpPut(VIP_API_URL, cleanToken, body.toString());
        if (code >= 200 && code < 300) {
            return null;
        }
        return "http " + code;
    }

    private static String jsonStringField(String json, String field) {
        final int key = json.indexOf("\"" + field + "\"");
        if (key < 0) {
            return null;
        }
        final int colon = json.indexOf(':', key);
        if (colon < 0) {
            return null;
        }
        final int start = json.indexOf('"', colon);
        if (start < 0) {
            return null;
        }
        final int end = json.indexOf('"', start + 1);
        if (end < 0) {
            return null;
        }
        return json.substring(start + 1, end);
    }

    private static String httpGet(String url) {
        return readConnection(url, null, null);
    }

    private static String httpGetAuth(String url, String token) {
        return readConnection(url, token, null);
    }

    private static String readConnection(String url, String token, String body) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (token != null) {
                connection.setRequestProperty("Authorization", "token " + token);
            }
            if (body != null) {
                connection.setRequestMethod("PUT");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                final OutputStream output = connection.getOutputStream();
                output.write(body.getBytes("UTF-8"));
                output.close();
            }
            final int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            final BufferedReader reader = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream(), "UTF-8"));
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
