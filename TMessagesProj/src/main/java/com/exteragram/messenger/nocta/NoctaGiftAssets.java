/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Complete database of Telegram Star Gift collectibles used by Nocta.
 *
 * <p>assets/nocta/gifts/manifest.json is generated from the open
 * https://github.com/CoreEase/tg-gifts dump (docs/api/v1): every upgradable
 * gift, every one of its models and patterns and all 80 official backdrops with
 * the original names, exact HEX colors and rarity_permille. The .tgs/.png
 * assets themselves are pulled from the same dump and cached in app files, so
 * the APK stays small while every attribute stays real.</p>
 */
public final class NoctaGiftAssets {

    private static final String MANIFEST_PATH = "nocta/gifts/manifest.json";
    private static final String ASSET_ROOT = "nocta/gifts/";
    private static final String RAW_BASE = "https://raw.githubusercontent.com/CoreEase/tg-gifts/main/";
    private static final String JSD_BASE = "https://cdn.jsdelivr.net/gh/CoreEase/tg-gifts@main/";
    private static final int PATTERN_SAMPLE = 4;
    private static final int CACHE_KB = 12 * 1024;

    public static final class Model {
        public final String key;
        public final String slug;
        public final String name;
        /** Rarity in permille, exactly as in the Telegram catalog. */
        public final int rarityPermille;
        /** Path in the source dump (gifts/..assets/models/xxx.tgs). */
        public final String file;
        /** Optional path of a copy bundled in the APK. */
        public final String bundled;

        Model(String key, String slug, String name, int rarityPermille, String file, String bundled) {
            this.key = key;
            this.slug = slug == null || slug.isEmpty() ? key : slug;
            this.name = name == null ? "" : name;
            this.rarityPermille = Math.max(0, rarityPermille);
            this.file = file;
            this.bundled = bundled;
        }

        public float rarity() {
            return rarityPermille / 10f;
        }
    }

    public static final class Pattern {
        public final String key;
        public final String slug;
        public final String name;
        public final int rarityPermille;
        public final String file;
        public final String bundled;

        Pattern(String key, String slug, String name, int rarityPermille, String file, String bundled) {
            this.key = key;
            this.slug = slug == null || slug.isEmpty() ? key : slug;
            this.name = name == null ? "" : name;
            this.rarityPermille = Math.max(0, rarityPermille);
            this.file = file;
            this.bundled = bundled;
        }

        public float rarity() {
            return rarityPermille / 10f;
        }
    }

    public static final class Backdrop {
        public final String key;
        public final String name;
        public final int center;
        public final int edge;
        public final int patternColor;
        public final int text;
        public final int backdropId;

        Backdrop(String key, String name, int center, int edge, int patternColor, int text, int backdropId) {
            this.key = key;
            this.name = name == null ? "" : name;
            this.center = center;
            this.edge = edge;
            this.patternColor = patternColor;
            this.text = text;
            this.backdropId = backdropId;
        }
    }

    public static final class BackdropEntry {
        public final Backdrop backdrop;
        /** Rarity in permille for this gift. */
        public final int rarityPermille;

        BackdropEntry(Backdrop backdrop, int rarityPermille) {
            this.backdrop = backdrop;
            this.rarityPermille = Math.max(0, rarityPermille);
        }

        public float rarity() {
            return rarityPermille / 10f;
        }
    }

    public static final class Gift {
        public final String kind;
        public final String slug;
        public final String name;
        public final String id;
        public final List<Model> models = new ArrayList<>();
        public final List<Pattern> patterns = new ArrayList<>();
        public final List<BackdropEntry> backdrops = new ArrayList<>();
        private final Map<String, Model> modelByKey = new HashMap<>();
        private final Map<String, Pattern> patternByKey = new HashMap<>();
        private final Map<String, BackdropEntry> backdropByKey = new HashMap<>();

        Gift(String kind, String slug, String name, String id) {
            this.kind = kind;
            this.slug = slug;
            this.name = name == null ? "" : name;
            this.id = id;
        }
    }

    private static final Object LOCK = new Object();
    private static final Map<String, Backdrop> BACKDROPS = new HashMap<>();
    private static final Map<String, Gift> GIFTS = new HashMap<>();
    private static final Map<String, Gift> GIFTS_BY_SLUG = new HashMap<>();
    private static final Map<String, Model> MODELS = new HashMap<>();
    private static final Map<String, Pattern> PATTERNS = new HashMap<>();
    private static final Map<String, String> BACKDROP_ALIASES = new HashMap<>();
    private static boolean loaded;
    private static boolean loadFailed;
    private static LruCache<String, Bitmap> patternCache;

    static {
        BACKDROP_ALIASES.put("midnight", "midnight-blue");
        BACKDROP_ALIASES.put("ocean", "marine-blue");
        BACKDROP_ALIASES.put("sunset", "burnt-sienna");
        BACKDROP_ALIASES.put("candy", "mexican-pink");
        BACKDROP_ALIASES.put("forest", "jade-green");
        BACKDROP_ALIASES.put("royal", "purple");
        BACKDROP_ALIASES.put("snow", "ivory-white");
        BACKDROP_ALIASES.put("ember", "fire-engine");
        BACKDROP_ALIASES.put("lavender", "lavender");
        BACKDROP_ALIASES.put("gold", "pure-gold");
    }

    private NoctaGiftAssets() {
    }

    private static Context app() {
        return ApplicationLoader.applicationContext;
    }

    private static AssetManager assets() {
        final Context context = app();
        return context == null ? null : context.getAssets();
    }

    private static int color(String hex, int fallback) {
        if (hex == null) {
            return fallback;
        }
        String clean = hex.trim();
        if (clean.startsWith("#")) {
            clean = clean.substring(1);
        }
        if (clean.length() == 8) {
            clean = clean.substring(2);
        }
        try {
            return (int) Long.parseLong(clean, 16) | 0xFF000000;
        } catch (Throwable ignore) {
            return fallback;
        }
    }

    private static void ensureLoaded() {
        if (loaded || loadFailed) {
            return;
        }
        synchronized (LOCK) {
            if (loaded || loadFailed) {
                return;
            }
            try {
                final AssetManager manager = assets();
                if (manager == null) {
                    loadFailed = true;
                    return;
                }
                InputStream in = null;
                try {
                    in = manager.open(MANIFEST_PATH);
                    final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    final byte[] chunk = new byte[16384];
                    int read;
                    while ((read = in.read(chunk)) > 0) {
                        buffer.write(chunk, 0, read);
                    }
                    final JSONObject root = new JSONObject(new String(buffer.toByteArray(), "UTF-8"));
                    parse(root);
                    loaded = true;
                    FileLog.d("Nocta gifts assets: loaded " + GIFTS.size() + " gifts, "
                            + BACKDROPS.size() + " backdrops, " + MODELS.size() + " models, "
                            + PATTERNS.size() + " patterns");
                } finally {
                    if (in != null) {
                        in.close();
                    }
                }
            } catch (Throwable e) {
                loadFailed = true;
                FileLog.e(e);
            }
        }
    }

    private static void parse(JSONObject root) {
        final JSONObject backdropObj = root.optJSONObject("backdrops");
        if (backdropObj != null) {
            final Iterator<String> keys = backdropObj.keys();
            while (keys.hasNext()) {
                final String slug = keys.next();
                final JSONObject item = backdropObj.optJSONObject(slug);
                if (item == null) {
                    continue;
                }
                final Backdrop backdrop = new Backdrop(
                        slug,
                        item.optString("n", slug),
                        color(item.optString("c", ""), 0xFF1B2A4A),
                        color(item.optString("e", ""), 0xFF070B18),
                        color(item.optString("p", ""), 0xFFFFFFFF),
                        color(item.optString("t", ""), 0xFFFFFFFF),
                        item.optInt("id", 0)
                );
                BACKDROPS.put(slug, backdrop);
            }
        }

        final JSONObject giftsObj = root.optJSONObject("gifts");
        if (giftsObj == null) {
            return;
        }
        final Iterator<String> kinds = giftsObj.keys();
        while (kinds.hasNext()) {
            final String kind = kinds.next();
            final JSONObject item = giftsObj.optJSONObject(kind);
            if (item == null) {
                continue;
            }
            final Gift gift = new Gift(
                    kind,
                    item.optString("s", kind),
                    item.optString("n", kind),
                    item.optString("id", "")
            );

            // Compact database format: [key, name, rarityPermille, bundled, remote].
            final JSONArray models = item.optJSONArray("m");
            if (models != null) {
                for (int a = 0; a < models.length(); a++) {
                    final JSONArray row = models.optJSONArray(a);
                    if (row == null || row.length() < 3) {
                        continue;
                    }
                    final String key = row.optString(0, kind + "/model" + a);
                    final Model model = new Model(
                            key,
                            slugOf(key),
                            row.optString(1, ""),
                            permille(row.optInt(2, 10)),
                            row.optString(4, ""),
                            row.optString(3, "")
                    );
                    gift.models.add(model);
                    gift.modelByKey.put(model.key, model);
                    MODELS.put(model.key, model);
                }
            } else {
                // Legacy format from the first curated manifest.
                final JSONArray oldModels = item.optJSONArray("models");
                if (oldModels != null) {
                    for (int a = 0; a < oldModels.length(); a++) {
                        final JSONObject obj = oldModels.optJSONObject(a);
                        if (obj == null) {
                            continue;
                        }
                        final String key = obj.optString("k", kind + "/model" + a);
                        final String file = obj.optString("f", "");
                        final Model model = new Model(key, slugOf(key), obj.optString("n", ""),
                                percentToPermille((float) obj.optDouble("r", 1.0)),
                                "gifts/" + gift.slug + "/assets/models/" + fileName(file), file);
                        gift.models.add(model);
                        gift.modelByKey.put(model.key, model);
                        MODELS.put(model.key, model);
                    }
                }
            }

            final JSONArray patterns = item.optJSONArray("p");
            if (patterns != null) {
                for (int a = 0; a < patterns.length(); a++) {
                    final JSONArray row = patterns.optJSONArray(a);
                    if (row == null || row.length() < 3) {
                        continue;
                    }
                    final String key = row.optString(0, kind + "/pattern" + a);
                    final Pattern pattern = new Pattern(
                            key,
                            slugOf(key),
                            row.optString(1, ""),
                            permille(row.optInt(2, 2)),
                            row.optString(4, ""),
                            row.optString(3, "")
                    );
                    gift.patterns.add(pattern);
                    gift.patternByKey.put(pattern.key, pattern);
                    PATTERNS.put(pattern.key, pattern);
                }
            } else {
                final JSONArray oldPatterns = item.optJSONArray("patterns");
                if (oldPatterns != null) {
                    for (int a = 0; a < oldPatterns.length(); a++) {
                        final JSONObject obj = oldPatterns.optJSONObject(a);
                        if (obj == null) {
                            continue;
                        }
                        final String key = obj.optString("k", kind + "/pattern" + a);
                        final String file = obj.optString("f", "");
                        final Pattern pattern = new Pattern(key, slugOf(key), obj.optString("n", ""),
                                percentToPermille((float) obj.optDouble("r", 0.5)),
                                "gifts/" + gift.slug + "/assets/patterns/" + fileName(file), file);
                        gift.patterns.add(pattern);
                        gift.patternByKey.put(pattern.key, pattern);
                        PATTERNS.put(pattern.key, pattern);
                    }
                }
            }

            final JSONArray backdrops = item.optJSONArray("b");
            if (backdrops != null) {
                for (int a = 0; a < backdrops.length(); a++) {
                    final JSONArray pair = backdrops.optJSONArray(a);
                    if (pair == null || pair.length() < 1) {
                        continue;
                    }
                    final String slug = pair.optString(0, "");
                    final Backdrop backdrop = BACKDROPS.get(slug);
                    if (backdrop == null) {
                        continue;
                    }
                    final BackdropEntry entry = new BackdropEntry(backdrop, pair.length() > 1 ? permille(pair.optInt(1, 10)) : 10);
                    gift.backdrops.add(entry);
                    gift.backdropByKey.put(slug, entry);
                }
            } else {
                final JSONArray oldBackdrops = item.optJSONArray("backdrops");
                if (oldBackdrops != null) {
                    for (int a = 0; a < oldBackdrops.length(); a++) {
                        final JSONArray pair = oldBackdrops.optJSONArray(a);
                        if (pair == null || pair.length() < 1) {
                            continue;
                        }
                        final String slug = pair.optString(0, "");
                        final Backdrop backdrop = BACKDROPS.get(slug);
                        if (backdrop == null) {
                            continue;
                        }
                        final BackdropEntry entry = new BackdropEntry(backdrop,
                                percentToPermille((float) pair.optDouble(1, 1.0)));
                        gift.backdrops.add(entry);
                        gift.backdropByKey.put(slug, entry);
                    }
                }
            }
            GIFTS.put(kind, gift);
            GIFTS_BY_SLUG.put(gift.slug, gift);
        }
    }

    private static int permille(Number value) {
        if (value == null) {
            return 0;
        }
        return Math.max(0, Math.round(value.floatValue()));
    }

    private static int percentToPermille(float percent) {
        return Math.max(0, Math.round(percent * 10f));
    }

    private static String slugOf(String key) {
        final int slash = key == null ? -1 : key.indexOf('/');
        return slash < 0 ? key : key.substring(slash + 1);
    }

    private static String fileName(String path) {
        final int slash = path == null ? -1 : path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    public static boolean isLoaded() {
        ensureLoaded();
        return loaded;
    }

    public static Gift gift(String kind) {
        ensureLoaded();
        if (kind == null) {
            return null;
        }
        final Gift direct = GIFTS.get(kind);
        return direct != null ? direct : GIFTS_BY_SLUG.get(kind);
    }

    public static Gift giftBySlug(String slug) {
        ensureLoaded();
        return slug == null ? null : GIFTS_BY_SLUG.get(slug);
    }

    public static List<Gift> allGifts() {
        ensureLoaded();
        return new ArrayList<>(GIFTS.values());
    }

    public static Model findModel(String key) {
        ensureLoaded();
        if (key == null) {
            return null;
        }
        final Model direct = MODELS.get(key);
        if (direct != null) {
            return direct;
        }
        for (Model model : MODELS.values()) {
            if (key.equalsIgnoreCase(model.key) || key.equalsIgnoreCase(model.slug)
                    || key.equalsIgnoreCase(model.file) || key.equalsIgnoreCase(fileName(model.file))) {
                return model;
            }
        }
        return null;
    }

    public static Pattern findPattern(String key) {
        ensureLoaded();
        if (key == null) {
            return null;
        }
        final Pattern direct = PATTERNS.get(key);
        if (direct != null) {
            return direct;
        }
        for (Pattern pattern : PATTERNS.values()) {
            if (key.equalsIgnoreCase(pattern.key) || key.equalsIgnoreCase(pattern.slug)
                    || key.equalsIgnoreCase(pattern.file) || key.equalsIgnoreCase(fileName(pattern.file))) {
                return pattern;
            }
        }
        return null;
    }

    public static Backdrop findBackdrop(String key) {
        ensureLoaded();
        if (key == null) {
            return BACKDROPS.get("midnight-blue");
        }
        Backdrop backdrop = BACKDROPS.get(key);
        if (backdrop != null) {
            return backdrop;
        }
        final String alias = BACKDROP_ALIASES.get(key);
        if (alias != null) {
            backdrop = BACKDROPS.get(alias);
            if (backdrop != null) {
                return backdrop;
            }
        }
        for (Backdrop item : BACKDROPS.values()) {
            if (key.equalsIgnoreCase(item.name) || key.replace(' ', '-').equalsIgnoreCase(item.key)) {
                return item;
            }
        }
        return null;
    }

    /** All 80 official Telegram backdrops, with this gift's rarity when listed. */
    public static List<BackdropEntry> allBackdrops(String kind) {
        ensureLoaded();
        final Gift gift = gift(kind);
        final ArrayList<BackdropEntry> list = new ArrayList<>(BACKDROPS.size());
        for (Backdrop backdrop : BACKDROPS.values()) {
            final BackdropEntry entry = gift == null ? null : gift.backdropByKey.get(backdrop.key);
            list.add(entry != null ? entry : new BackdropEntry(backdrop, 10));
        }
        Collections.sort(list, (a, b) -> a.backdrop.name.compareToIgnoreCase(b.backdrop.name));
        return list;
    }

    /** Number of official backdrops loaded from the manifest (80). */
    public static int backdropCount() {
        ensureLoaded();
        return BACKDROPS.size();
    }

    public static Model resolveModel(String kind, String key) {
        final Gift gift = gift(kind);
        if (gift == null || gift.models.isEmpty()) {
            return null;
        }
        if (key != null && !key.isEmpty()) {
            Model model = gift.modelByKey.get(key);
            if (model == null && key.indexOf('/') < 0) {
                model = gift.modelByKey.get(kind + "/" + key);
            }
            if (model == null) {
                for (Model item : gift.models) {
                    if (key.equalsIgnoreCase(item.slug) || key.equalsIgnoreCase(item.name)
                            || key.equalsIgnoreCase(fileName(item.file))) {
                        model = item;
                        break;
                    }
                }
            }
            if (model != null) {
                return model;
            }
        }
        return gift.models.get(0);
    }

    public static Pattern resolvePattern(String kind, String key) {
        final Gift gift = gift(kind);
        if (gift == null || gift.patterns.isEmpty()) {
            return null;
        }
        if (key != null && !key.isEmpty()) {
            Pattern pattern = gift.patternByKey.get(key);
            if (pattern == null && key.indexOf('/') < 0) {
                pattern = gift.patternByKey.get(kind + "/" + key);
            }
            if (pattern == null) {
                for (Pattern item : gift.patterns) {
                    if (key.equalsIgnoreCase(item.slug) || key.equalsIgnoreCase(item.name)
                            || key.equalsIgnoreCase(fileName(item.file))) {
                        pattern = item;
                        break;
                    }
                }
            }
            if (pattern != null) {
                return pattern;
            }
        }
        return gift.patterns.get(0);
    }

    public static BackdropEntry resolveBackdrop(String kind, String key) {
        final Gift gift = gift(kind);
        final Backdrop found = findBackdrop(key);
        if (found != null) {
            BackdropEntry entry = null;
            if (gift != null) {
                entry = gift.backdropByKey.get(found.key);
            }
            if (entry == null) {
                entry = new BackdropEntry(found, 10);
            }
            return entry;
        }
        if (gift != null && !gift.backdrops.isEmpty()) {
            return gift.backdrops.get(0);
        }
        final Backdrop fallback = BACKDROPS.get("midnight-blue");
        return fallback == null ? null : new BackdropEntry(fallback, 10);
    }

    public static int backdropPermille(String kind, String key) {
        final Gift gift = gift(kind);
        final Backdrop found = findBackdrop(key);
        if (gift != null && found != null) {
            final BackdropEntry entry = gift.backdropByKey.get(found.key);
            if (entry != null) {
                return entry.rarityPermille;
            }
        }
        if (gift != null && !gift.backdrops.isEmpty()) {
            return gift.backdrops.get(0).rarityPermille;
        }
        return 10;
    }

    public static String defaultModelKey(String kind) {
        final Gift gift = gift(kind);
        if (gift == null || gift.models.isEmpty()) {
            return null;
        }
        return gift.models.get(0).key;
    }

    public static String defaultPatternKey(String kind) {
        final Gift gift = gift(kind);
        if (gift == null || gift.patterns.isEmpty()) {
            return null;
        }
        return gift.patterns.get(0).key;
    }

    public static String defaultBackdropKey(String kind) {
        final Gift gift = gift(kind);
        if (gift == null || gift.backdrops.isEmpty()) {
            return null;
        }
        return gift.backdrops.get(0).backdrop.key;
    }

    public static String percent(float value) {
        if (value <= 0f) {
            return "<0.1%";
        }
        if (value < 0.1f) {
            return String.format(Locale.US, "%.2f%%", value);
        }
        if (value < 10f) {
            final float rounded = Math.round(value * 10f) / 10f;
            if (Math.abs(rounded - Math.round(rounded)) < 0.01f) {
                return String.format(Locale.US, "%.0f%%", rounded);
            }
            return String.format(Locale.US, "%.1f%%", rounded);
        }
        return String.format(Locale.US, "%.0f%%", value);
    }

    public static String percentPermille(int permille) {
        return percent(permille / 10f);
    }

    public static String formatNumber(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    private static File cacheDir(String name) {
        final Context context = app();
        if (context == null) {
            return null;
        }
        File dir = new File(context.getFilesDir(), name);
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        return dir;
    }

    private static String cacheName(String path, String extension) {
        final String safe = path == null ? "unknown" : path.replace('/', '_').replace('\\', '_');
        final String trimmed = safe.length() > 100 ? safe.substring(0, 100) + "_" + Integer.toHexString(safe.hashCode()) : safe;
        return trimmed + extension;
    }

    private static byte[] readAsset(String path) {
        final AssetManager manager = assets();
        if (manager == null || path == null || path.isEmpty()) {
            return null;
        }
        InputStream in = null;
        try {
            in = manager.open(ASSET_ROOT + path);
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] chunk = new byte[8192];
            int read;
            while ((read = in.read(chunk)) > 0) {
                out.write(chunk, 0, read);
            }
            return out.toByteArray();
        } catch (Throwable e) {
            return null;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Throwable ignore) {
            }
        }
    }

    private static byte[] download(String relativePath) {
        if (relativePath == null || relativePath.isEmpty()) {
            return null;
        }
        final String[] bases = {RAW_BASE, JSD_BASE};
        for (String base : bases) {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(base + relativePath).openConnection();
                connection.setInstanceFollowRedirects(true);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(20000);
                connection.setRequestProperty("User-Agent", "Nocta/1.0");
                final int code = connection.getResponseCode();
                if (code < 200 || code >= 300) {
                    continue;
                }
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final BufferedInputStream in = new BufferedInputStream(connection.getInputStream());
                final byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) > 0) {
                    out.write(chunk, 0, read);
                    if (out.size() > 16 * 1024 * 1024) {
                        break;
                    }
                }
                in.close();
                return out.size() > 0 ? out.toByteArray() : null;
            } catch (Throwable e) {
                FileLog.d("Nocta assets: download failed " + relativePath + " " + e);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        return null;
    }

    /** Returns a real, cached .tgs file for this model (bundled or from the dump). */
    public static File modelFile(Model model) {
        if (model == null) {
            return null;
        }
        final File dir = cacheDir("nocta_gifts/models");
        if (dir == null) {
            return null;
        }
        final File out = new File(dir, cacheName(model.file.isEmpty() ? model.bundled : model.file, ".tgs"));
        if (out.exists() && out.length() > 0) {
            return out;
        }
        synchronized (LOCK) {
            if (out.exists() && out.length() > 0) {
                return out;
            }
            byte[] data = null;
            if (model.bundled != null && !model.bundled.isEmpty()) {
                data = readAsset(model.bundled);
            }
            if (data == null) {
                data = download(model.file);
            }
            if (data == null || data.length == 0) {
                return null;
            }
            FileOutputStream fos = null;
            try {
                fos = new FileOutputStream(out);
                fos.write(data);
                fos.flush();
                return out;
            } catch (Throwable e) {
                FileLog.e(e);
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                return null;
            } finally {
                try {
                    if (fos != null) fos.close();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    /** Legacy helper kept for older callers. */
    public static File modelFile(String relativePath) {
        return modelFile(new Model(relativePath, relativePath, "", 10, relativePath, relativePath));
    }

    private static LruCache<String, Bitmap> patternCache() {
        synchronized (LOCK) {
            if (patternCache == null) {
                patternCache = new LruCache<String, Bitmap>(CACHE_KB) {
                    @Override
                    protected int sizeOf(String key, Bitmap value) {
                        return Math.max(1, value.getByteCount() / 1024);
                    }
                };
            }
            return patternCache;
        }
    }

    /** Returns a small, cached real pattern bitmap (downscaled from the 1024px PNG). */
    public static Bitmap patternBitmap(Pattern pattern) {
        if (pattern == null) {
            return null;
        }
        final String identity = pattern.file.isEmpty() ? pattern.bundled : pattern.file;
        if (identity == null || identity.isEmpty()) {
            return null;
        }
        final LruCache<String, Bitmap> cache = patternCache();
        Bitmap cached = cache.get(identity);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        synchronized (LOCK) {
            cached = cache.get(identity);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            byte[] data = readAsset(pattern.bundled);
            if (data == null) {
                data = download(pattern.file);
            }
            if (data == null) {
                return null;
            }
            try {
                final BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = PATTERN_SAMPLE;
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                final Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
                if (bitmap != null) {
                    cache.put(identity, bitmap);
                }
                return bitmap;
            } catch (Throwable e) {
                FileLog.e(e);
                return null;
            }
        }
    }

    /** Legacy helper kept for older callers. */
    public static Bitmap patternBitmap(String relativePath) {
        return patternBitmap(new Pattern(relativePath, relativePath, "", 2, relativePath, relativePath));
    }

    public static void clearCache() {
        synchronized (LOCK) {
            if (patternCache != null) {
                patternCache.evictAll();
            }
        }
        final File models = cacheDir("nocta_gifts/models");
        if (models != null) {
            final File[] files = models.listFiles();
            if (files != null) {
                for (File file : files) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
        }
    }
}
