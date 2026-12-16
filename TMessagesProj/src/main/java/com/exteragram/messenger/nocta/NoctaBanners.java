package com.exteragram.messenger.nocta;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import com.exteragram.messenger.ExteraConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Nocta profile banners.
 *
 * The picture is compressed on the phone and published by its owner into
 * nocta_banners.json in the repository, so every Nocta install can download it
 * and show the same banner on that person's profile. People without a GitHub
 * token can still set a banner for themselves; it just stays on their device.
 */
public final class NoctaBanners {

    public interface Callback {
        void done(String error);
    }

    private static final String FILE_NAME = "nocta_banners.json";
    private static final String REPO = "Frasick/Nocta";
    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/Frasick/Nocta@main/" + FILE_NAME,
            "https://fastly.jsdelivr.net/gh/Frasick/Nocta@main/" + FILE_NAME,
            "https://gcore.jsdelivr.net/gh/Frasick/Nocta@main/" + FILE_NAME,
            "https://raw.githack.com/Frasick/Nocta/main/" + FILE_NAME,
            "https://ghproxy.net/https://raw.githubusercontent.com/Frasick/Nocta/main/" + FILE_NAME,
            "https://gh-proxy.com/https://raw.githubusercontent.com/Frasick/Nocta/main/" + FILE_NAME,
            "https://raw.githubusercontent.com/Frasick/Nocta/main/" + FILE_NAME
    };
    private static final String[] PURGES = {
            "https://purge.jsdelivr.net/gh/Frasick/Nocta@main/" + FILE_NAME
    };
    private static final String API_BASE = "https://api.github.com/repos/" + REPO + "/contents/";
    private static final String META_PREFS = "nocta_banner_meta";

    private static final long REFRESH_MS = 5 * 60_000L;
    private static final int MAX_WIDTH = 720;
    private static final int QUALITY = 62;
    private static final int MAX_USERS = 6;

    private static long lastRefreshAt;
    private static boolean refreshing;

    private NoctaBanners() {
    }

    private static File dir() {
        final File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "nocta_banners");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File fileFor(long userId) {
        return new File(dir(), userId + ".jpg");
    }

    public static boolean hasBanner(long userId) {
        return userId > 0 && fileFor(userId).exists();
    }

    public static Bitmap load(long userId) {
        if (userId <= 0) {
            return null;
        }
        try {
            final File file = fileFor(userId);
            if (!file.exists() || file.length() < 64) {
                return null;
            }
            return BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Saves a picked picture for the user and publishes it when a token is present. */
    public static void setFromUri(final long userId, final Uri uri, final Callback callback) {
        if (userId <= 0 || uri == null) {
            if (callback != null) {
                callback.done("image");
            }
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            try {
                final Bitmap bitmap = decode(uri);
                if (bitmap == null) {
                    error = "image";
                } else {
                    final File out = fileFor(userId);
                    final FileOutputStream fos = new FileOutputStream(out);
                    bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, fos);
                    fos.close();
                    bitmap.recycle();
                }
            } catch (Throwable e) {
                FileLog.e(e);
                error = "io";
            }
            if (error == null) {
                error = publish(userId);
            }
            final String result = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (callback != null) {
                    callback.done(result);
                }
            });
        });
    }

    private static Bitmap decode(Uri uri) throws Throwable {
        final Context context = ApplicationLoader.applicationContext;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = context.getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(in, null, bounds);
        if (in != null) {
            in.close();
        }
        final int width = bounds.outWidth;
        if (width <= 0) {
            return null;
        }
        int sample = 1;
        while (width / (sample * 2) >= MAX_WIDTH) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        in = context.getContentResolver().openInputStream(uri);
        Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
        if (in != null) {
            in.close();
        }
        if (bitmap != null && bitmap.getWidth() > MAX_WIDTH) {
            final int newWidth = MAX_WIDTH;
            final int newHeight = Math.max(1, (int) ((long) bitmap.getHeight() * newWidth / bitmap.getWidth()));
            final Bitmap scaled = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);
            if (scaled != bitmap) {
                bitmap.recycle();
            }
            bitmap = scaled;
        }
        return bitmap;
    }

    private static String publish(long userId) {
        final String rawToken = ExteraConfig.getVipGithubToken();
        final String token = rawToken == null ? "" : rawToken.trim();
        if (token.isEmpty()) {
            return "no token";
        }
        try {
            final String url = API_BASE + FILE_NAME;
            final String meta = read(url + "?ref=main&_=" + System.currentTimeMillis(), token);
            JSONObject root = new JSONObject();
            String sha = null;
            if (meta != null && meta.indexOf('{') >= 0) {
                final JSONObject object = new JSONObject(meta);
                sha = object.optString("sha", "");
                final String content = object.optString("content", "");
                if (!content.isEmpty()) {
                    final byte[] bytes = android.util.Base64.decode(content, android.util.Base64.DEFAULT);
                    final String decoded = new String(bytes, "UTF-8");
                    if (!decoded.trim().isEmpty()) {
                        root = new JSONObject(decoded);
                    }
                }
            }
            final String data = fileBase64(fileFor(userId));
            if (data == null) {
                return "io";
            }
            final long now = System.currentTimeMillis();
            final List<JSONObject> list = new ArrayList<>();
            final JSONArray banners = root.optJSONArray("banners");
            if (banners != null) {
                for (int a = 0; a < banners.length(); a++) {
                    final JSONObject object = banners.optJSONObject(a);
                    if (object == null) {
                        continue;
                    }
                    final long id = object.optLong("id", 0);
                    if (id <= 0 || id == userId || object.optString("data", "").isEmpty()) {
                        continue;
                    }
                    list.add(object);
                }
            }
            final JSONObject self = new JSONObject();
            self.put("id", userId);
            self.put("updated", now);
            self.put("data", data);
            list.add(self);
            Collections.sort(list, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject first, JSONObject second) {
                    return Long.compare(second.optLong("updated", 0), first.optLong("updated", 0));
                }
            });
            final JSONArray next = new JSONArray();
            for (int a = 0; a < list.size() && a < MAX_USERS; a++) {
                next.put(list.get(a));
            }
            root.put("updated", now);
            root.put("banners", next);
            final JSONObject body = new JSONObject();
            body.put("message", "nocta: banner");
            body.put("branch", "main");
            body.put("content", android.util.Base64.encodeToString(root.toString().getBytes("UTF-8"), android.util.Base64.NO_WRAP));
            if (sha != null && !sha.isEmpty()) {
                body.put("sha", sha);
            }
            final int code = put(url, token, body.toString());
            if (code < 200 || code >= 300) {
                return "http " + code;
            }
            for (String purge : PURGES) {
                read(purge, null);
            }
            NoctaProxy.pingUpdated("banners");
            return null;
        } catch (Throwable e) {
            FileLog.e(e);
            return "net";
        }
    }

    /** Downloads the shared banner file; the callback always runs on the UI thread. */
    public static void refreshRemote(boolean force, final Runnable onDone) {
        final long now = System.currentTimeMillis();
        if (!force && now - lastRefreshAt < REFRESH_MS) {
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
            return;
        }
        if (refreshing) {
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
            return;
        }
        refreshing = true;
        lastRefreshAt = now;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final List<String> bodies = Collections.synchronizedList(new ArrayList<String>());
                final List<Thread> threads = new ArrayList<>();
                for (String mirror : MIRRORS) {
                    final String url = mirror + (mirror.indexOf('?') >= 0 ? "&" : "?") + "_=" + System.currentTimeMillis();
                    final Thread thread = new Thread(() -> {
                        final String text = read(url, null);
                        if (text != null && text.indexOf('{') >= 0) {
                            bodies.add(text);
                        }
                    });
                    threads.add(thread);
                    thread.start();
                }
                final long deadline = System.currentTimeMillis() + 8000;
                for (Thread thread : threads) {
                    final long left = deadline - System.currentTimeMillis();
                    if (left <= 0) {
                        break;
                    }
                    try {
                        thread.join(left);
                    } catch (InterruptedException ignore) {
                    }
                }
                String best = null;
                long bestUpdated = -1;
                int bestCount = -1;
                for (String text : bodies) {
                    try {
                        final JSONObject object = new JSONObject(text);
                        final JSONArray banners = object.optJSONArray("banners");
                        final int count = banners == null ? 0 : banners.length();
                        final long updated = object.optLong("updated", 0);
                        if (best == null || updated > bestUpdated || (updated == bestUpdated && count > bestCount)) {
                            best = text;
                            bestUpdated = updated;
                            bestCount = count;
                        }
                    } catch (Throwable ignore) {
                    }
                }
                if (best != null) {
                    apply(best);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            refreshing = false;
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    private static void apply(String body) {
        try {
            final JSONObject root = new JSONObject(body);
            final JSONArray banners = root.optJSONArray("banners");
            if (banners == null) {
                return;
            }
            final SharedPreferences prefs = meta();
            final SharedPreferences.Editor editor = prefs.edit();
            for (int a = 0; a < banners.length(); a++) {
                final JSONObject object = banners.optJSONObject(a);
                if (object == null) {
                    continue;
                }
                final long id = object.optLong("id", 0);
                final long updated = object.optLong("updated", 0);
                final String data = object.optString("data", "");
                if (id <= 0 || data.isEmpty()) {
                    continue;
                }
                if (updated <= prefs.getLong(String.valueOf(id), 0)) {
                    continue;
                }
                try {
                    final byte[] bytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT);
                    if (bytes.length < 64) {
                        continue;
                    }
                    final File out = fileFor(id);
                    final FileOutputStream fos = new FileOutputStream(out);
                    fos.write(bytes);
                    fos.close();
                    editor.putLong(String.valueOf(id), updated);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            editor.apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static SharedPreferences meta() {
        return ApplicationLoader.applicationContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE);
    }

    private static String fileBase64(File file) {
        try {
            if (!file.exists() || file.length() < 64) {
                return null;
            }
            final InputStream in = new java.io.FileInputStream(file);
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            in.close();
            return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String read(String url, String token) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(12000);
            connection.setRequestProperty("User-Agent", "Nocta");
            if (token != null) {
                connection.setRequestProperty("Authorization", "token " + token);
            }
            final int code = connection.getResponseCode();
            final InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) {
                return null;
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            stream.close();
            return out.toString("UTF-8");
        } catch (Throwable e) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static int put(String url, String token, String body) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("PUT");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("User-Agent", "Nocta");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Authorization", "token " + token);
            connection.setDoOutput(true);
            final OutputStream out = connection.getOutputStream();
            out.write(body.getBytes("UTF-8"));
            out.close();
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
}
