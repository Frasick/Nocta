/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Transport for the Nocta mini proxy. Ordinary users never need a GitHub token:
 * gift actions are posted to the relay topic with a random name, and the relay
 * running in GitHub Actions writes them into nocta_gifts.json with its own
 * repository token. The same topic is used to wake up all running Nocta apps
 * when the shared state changes.
 */
public final class NoctaProxy {

    public static final String ACTION_TOPIC = "nocta_act_9c4e2a7b1f6d8035b2e7c9a4d1f60835";
    public static final String UPDATE_TOPIC = "nocta_upd_4f8b1d6a3e9c7025a1d8f4b6c2e90357";
    private static final String NTFY_BASE = "https://ntfy.sh/";

    private NoctaProxy() {
    }

    public static String sendGift(long fromId, long toId, JSONObject gift) {
        if (toId <= 0 || gift == null) {
            return "bad user";
        }
        try {
            final JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("action", "send_gift");
            root.put("from", Math.max(0L, fromId));
            root.put("to", toId);
            root.put("gift", gift);
            return post(ACTION_TOPIC, root.toString());
        } catch (Throwable e) {
            return "json";
        }
    }

    /** Tells the relay to replace an already shared gift with its upgraded copy. */
    public static String upgradeGift(long ownerId, JSONObject gift) {
        if (ownerId <= 0 || gift == null) {
            return "bad user";
        }
        try {
            final JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("action", "upgrade_gift");
            root.put("owner", ownerId);
            root.put("gift", gift);
            return post(ACTION_TOPIC, root.toString());
        } catch (Throwable e) {
            return "json";
        }
    }

    /** Publishes a user's profile avatar shape for all modded clients. */
    public static String sendAvatarShape(long userId, int shape) {
        if (userId <= 0) {
            return "bad user";
        }
        try {
            final JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("action", "set_avatar_shape");
            root.put("user", userId);
            root.put("shape", shape);
            root.put("ts", System.currentTimeMillis());
            return post(ACTION_TOPIC, root.toString());
        } catch (Throwable e) {
            return "json";
        }
    }

    /** Owner panel: publishes global effect defaults for all users. */
    public static String sendGlobalEffect(int effect, int density, int speed, int tint) {
        try {
            final JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("action", "set_global");
            root.put("effect", effect);
            root.put("density", density);
            root.put("speed", speed);
            root.put("tint", tint);
            root.put("ts", System.currentTimeMillis());
            return post(ACTION_TOPIC, root.toString());
        } catch (Throwable e) {
            return "json";
        }
    }

    public static boolean pingUpdated(String scope) {
        try {
            final JSONObject root = new JSONObject();
            root.put("event", "updated");
            root.put("scope", scope == null ? "all" : scope);
            root.put("ts", System.currentTimeMillis());
            return post(UPDATE_TOPIC, root.toString()) == null;
        } catch (Throwable e) {
            return false;
        }
    }

    public static String sendBanner(long userId, byte[] jpeg) {
        if (userId <= 0 || jpeg == null || jpeg.length < 64) {
            return "bad image";
        }
        HttpURLConnection connection = null;
        try {
            final JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("action", "banner");
            root.put("user", userId);
            root.put("ts", System.currentTimeMillis());
            connection = (HttpURLConnection) new URL(NTFY_BASE + ACTION_TOPIC).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("PUT");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "image/jpeg");
            connection.setRequestProperty("Filename", userId + ".jpg");
            connection.setRequestProperty("Message", root.toString());
            connection.setRequestProperty("Firebase", "no");
            final OutputStream output = connection.getOutputStream();
            output.write(jpeg);
            output.close();
            final int code = connection.getResponseCode();
            if (code >= 200 && code < 300) {
                return null;
            }
            return "http " + code;
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.d("Nocta proxy: banner upload " + e);
            return "network";
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String post(String topic, String body) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(NTFY_BASE + topic).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(12000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Firebase", "no");
            final OutputStream output = connection.getOutputStream();
            output.write(body.getBytes("UTF-8"));
            output.close();
            final int code = connection.getResponseCode();
            if (code >= 200 && code < 300) {
                return null;
            }
            return "http " + code;
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.d("Nocta proxy: " + e);
            return "network";
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
