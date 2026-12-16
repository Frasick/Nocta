package com.exteragram.messenger.nocta;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import com.exteragram.messenger.ExteraConfig;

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

/**
 * Nocta profile banners.
 *
 * Every banner is its own picture in the repository (nocta-banners/&lt;id&gt;.jpg).
 * The owner of a banner compresses it on the phone and publishes it with the GitHub
 * token from the Nocta settings; every Nocta install then downloads the same file
 * when that profile is opened. Without a token the banner stays on the device.
 */
public final class NoctaBanners {

    public interface Callback {
        void done(String error);
    }

    private static final String FOLDER = "nocta-banners";
    private static final String REPO = "Frasick/Nocta";
    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/Frasick/Nocta@main/" + FOLDER + "/",
            "https://fastly.jsdelivr.net/gh/Frasick/Nocta@main/" + FOLDER + "/",
            "https://gcore.jsdelivr.net/gh/Frasick/Nocta@main/" + FOLDER + "/",
            "https://raw.githack.com/Frasick/Nocta/main/" + FOLDER + "/",
            "https://ghproxy.net/https://raw.githubusercontent.com/Frasick/Nocta/main/" + FOLDER + "/",
            "https://gh-proxy.com/https://raw.githubusercontent.com/Frasick/Nocta/main/" + FOLDER + "/",
            "https://raw.githubusercontent.com/Frasick/Nocta/main/" + FOLDER + "/"
    };
    private static final String API_BASE = "https://api.github.com/repos/" + REPO + "/contents/" + FOLDER + "/";
    private static final String META_PREFS = "nocta_banner_meta";

    private static final long REFRESH_MS = 60_000L;
    private static final int MAX_WIDTH = 720;
    private static final int MAX_HEIGHT = 520;
    private static final int QUALITY = 62;

    private NoctaBanners() {
    }

    private static File dir() {
        final File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "nocta_banners");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static volatile long currentProfile;

    public static void setCurrentProfile(long userId) {
        currentProfile = userId;
    }

    public static long currentProfile() {
        return currentProfile;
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

    /** Saves a picked picture and publishes it when a GitHub token is configured. */
    public static void setFromUri(final long userId, final Uri uri, final Callback callback) {
        if (userId <= 0 || uri == null) {
            if (callback != null) {
                callback.done("image");
            }
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            FileLog.d("Nocta banner: setFromUri user=" + userId + " uri=" + uri);
            try {
                final Bitmap bitmap = decode(uri);
                if (bitmap == null) {
                    error = "image";
                    FileLog.d("Nocta banner: decode returned null");
                } else {
                    final FileOutputStream fos = new FileOutputStream(fileFor(userId));
                    bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, fos);
                    fos.close();
                    bitmap.recycle();
                    meta().edit().putLong("check_" + userId, System.currentTimeMillis()).apply();
                    final File saved = fileFor(userId);
                    FileLog.d("Nocta banner: saved " + saved.getAbsolutePath() + " bytes=" + saved.length());
                }
            } catch (Throwable e) {
                FileLog.e(e);
                error = "io";
                FileLog.d("Nocta banner: save failed " + e);
            }
            if (error == null) {
                error = publish(userId);
            }
            FileLog.d("Nocta banner: finished error=" + error);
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
        final int height = bounds.outHeight;
        if (width <= 0 || height <= 0) {
            return null;
        }
        int sample = 1;
        while (width / (sample * 2) >= MAX_WIDTH || height / (sample * 2) >= MAX_HEIGHT) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        in = context.getContentResolver().openInputStream(uri);
        Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
        if (in != null) {
            in.close();
        }
        if (bitmap == null) {
            return null;
        }
        float scale = 1f;
        if (bitmap.getWidth() > MAX_WIDTH) {
            scale = (float) MAX_WIDTH / bitmap.getWidth();
        }
        if (bitmap.getHeight() * scale > MAX_HEIGHT) {
            scale = (float) MAX_HEIGHT / bitmap.getHeight();
        }
        if (scale < 1f) {
            final int newWidth = Math.max(1, Math.round(bitmap.getWidth() * scale));
            final int newHeight = Math.max(1, Math.round(bitmap.getHeight() * scale));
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
        FileLog.d("Nocta banner: publish user=" + userId + " token=" + (token.isEmpty() ? "empty" : "present"));
        if (token.isEmpty()) {
            final byte[] relayBytes = readFile(fileFor(userId));
            if (relayBytes == null) {
                FileLog.d("Nocta banner: no local bytes to publish");
                return "io";
            }
            final String relayError = NoctaProxy.sendBanner(userId, relayBytes);
            FileLog.d("Nocta banner: relay upload -> " + relayError);
            return relayError;
        }
        try {
            final byte[] bytes = readFile(fileFor(userId));
            if (bytes == null) {
                FileLog.d("Nocta banner: no local bytes to publish");
                return "io";
            }
            FileLog.d("Nocta banner: publish bytes=" + bytes.length);
            final String path = FOLDER + "/" + userId + ".jpg";
            final String url = "https://api.github.com/repos/" + REPO + "/contents/" + path;
            String sha = null;
            final String meta = read(url + "?ref=main&_=" + System.currentTimeMillis(), token);
            if (meta != null && meta.indexOf('{') >= 0) {
                final JSONObject object = new JSONObject(meta);
                final String value = object.optString("sha", "");
                if (!value.isEmpty()) {
                    sha = value;
                }
            }
            final JSONObject body = new JSONObject();
            body.put("message", "nocta: banner " + userId);
            body.put("branch", "main");
            body.put("content", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP));
            if (sha != null) {
                body.put("sha", sha);
            }
            FileLog.d("Nocta banner: existing sha=" + (sha == null ? "none" : sha));
            final int code = put(url, token, body.toString());
            FileLog.d("Nocta banner: PUT " + path + " -> " + code);
            if (code < 200 || code >= 300) {
                return "http " + code;
            }
            read("https://purge.jsdelivr.net/gh/Frasick/Nocta@main/" + path, null);
            NoctaProxy.pingUpdated("banners");
            return null;
        } catch (Throwable e) {
            FileLog.e(e);
            return "net";
        }
    }

    /** Downloads the shared picture of this user; onDone always runs on the UI thread. */
    public static void refreshFor(final long userId, boolean force, final Runnable onDone) {
        if (userId <= 0) {
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
            return;
        }
        final SharedPreferences prefs = meta();
        final String key = "check_" + userId;
        final long now = System.currentTimeMillis();
        if (!force && now - prefs.getLong(key, 0) < REFRESH_MS) {
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
            return;
        }
        prefs.edit().putLong(key, now).apply();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final byte[] bytes = download(userId);
                if (bytes != null && bytes.length >= 64) {
                    final FileOutputStream fos = new FileOutputStream(fileFor(userId));
                    fos.write(bytes);
                    fos.close();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    private static byte[] download(long userId) {
        for (String mirror : MIRRORS) {
            HttpURLConnection connection = null;
            try {
                final String url = mirror + userId + ".jpg?_=" + System.currentTimeMillis();
                connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(9000);
                connection.setRequestProperty("User-Agent", "Nocta");
                if (connection.getResponseCode() != 200) {
                    continue;
                }
                final InputStream in = connection.getInputStream();
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                in.close();
                final byte[] bytes = out.toByteArray();
                if (bytes.length >= 64) {
                    return bytes;
                }
            } catch (Throwable ignore) {
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        return null;
    }

    private static SharedPreferences meta() {
        return ApplicationLoader.applicationContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE);
    }

    private static byte[] readFile(File file) {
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
            return out.toByteArray();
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
            FileLog.d("Nocta banner: GET " + code + " " + url);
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
            FileLog.d("Nocta banner: GET failed " + url + " " + e);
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
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Authorization", "token " + token);
            connection.setDoOutput(true);
            final OutputStream out = connection.getOutputStream();
            out.write(body.getBytes("UTF-8"));
            out.close();
            final int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                try {
                    final InputStream err = connection.getErrorStream();
                    if (err != null) {
                        final ByteArrayOutputStream outErr = new ByteArrayOutputStream();
                        final byte[] buffer = new byte[4096];
                        int n;
                        while ((n = err.read(buffer)) != -1) {
                            outErr.write(buffer, 0, n);
                        }
                        err.close();
                        FileLog.d("Nocta banner: PUT error body " + outErr.toString("UTF-8"));
                    }
                } catch (Throwable ignore) {
                }
            }
            return code;
        } catch (Throwable e) {
            FileLog.e(e);
            FileLog.d("Nocta banner: PUT failed " + e);
            return -1;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
