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

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Real Telegram Star Gift assets bundled with Nocta.
 *
 * <p>All models (.tgs Lottie animations), patterns (.png) and backdrop palettes
 * come from the open dump https://github.com/CoreEase/tg-gifts and are listed
 * in assets/nocta/gifts/manifest.json. Nothing here is synthesised: the
 * gradient uses the official center/edge colors, the pattern layer uses the
 * official pattern color and the model is played through Telegram's RLottie.</p>
 */
public final class NoctaGiftAssets {

    private static final String MANIFEST_PATH = "nocta/gifts/manifest.json";
    private static final String ASSET_ROOT = "nocta/gifts/";
    private static final int PATTERN_SAMPLE = 4;

    public static final class Model {
        public final String key;
        public final String name;
        public final float rarity;
        public final String file;

        Model(String key, String name, float rarity, String file) {
            this.key = key;
            this.name = name == null ? "" : name;
            this.rarity = rarity;
            this.file = file;
        }
    }

    public static final class Pattern {
        public final String key;
        public final String name;
        public final float rarity;
        public final String file;

        Pattern(String key, String name, float rarity, String file) {
            this.key = key;
            this.name = name == null ? "" : name;
            this.rarity = rarity;
            this.file = file;
        }
    }

    public static final class Backdrop {
        public final String key;
        public final String name;
        public final int center;
        public final int edge;
        public final int patternColor;
        public final int text;

        Backdrop(String key, String name, int center, int edge, int patternColor, int text) {
            this.key = key;
            this.name = name == null ? "" : name;
            this.center = center;
            this.edge = edge;
            this.patternColor = patternColor;
            this.text = text;
        }
    }

    public static final class BackdropEntry {
        public final Backdrop backdrop;
        public final float rarity;

        BackdropEntry(Backdrop backdrop, float rarity) {
            this.backdrop = backdrop;
            this.rarity = rarity;
        }
    }

    public static final class Gift {
        public final String kind;
        public final String slug;
        public final String name;
        public final List<Model> models = new ArrayList<>();
        public final List<Pattern> patterns = new ArrayList<>();
        public final List<BackdropEntry> backdrops = new ArrayList<>();
        private final Map<String, Model> modelByKey = new HashMap<>();
        private final Map<String, Pattern> patternByKey = new HashMap<>();
        private final Map<String, BackdropEntry> backdropByKey = new HashMap<>();

        Gift(String kind, String slug, String name) {
            this.kind = kind;
            this.slug = slug;
            this.name = name == null ? "" : name;
        }
    }

    private static final Object LOCK = new Object();
    private static final Map<String, Backdrop> BACKDROPS = new HashMap<>();
    private static final Map<String, Gift> GIFTS = new HashMap<>();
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
                final InputStream stream = manager.open(MANIFEST_PATH);
                final java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                final byte[] chunk = new byte[8192];
                int read;
                while ((read = stream.read(chunk)) > 0) {
                    buffer.write(chunk, 0, read);
                }
                stream.close();
                final JSONObject root = new JSONObject(new String(buffer.toByteArray(), "UTF-8"));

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
                                color(item.optString("t", ""), 0xFFFFFFFF)
                        );
                        BACKDROPS.put(slug, backdrop);
                    }
                }

                final JSONObject giftsObj = root.optJSONObject("gifts");
                if (giftsObj != null) {
                    final Iterator<String> kinds = giftsObj.keys();
                    while (kinds.hasNext()) {
                        final String kind = kinds.next();
                        final JSONObject item = giftsObj.optJSONObject(kind);
                        if (item == null) {
                            continue;
                        }
                        final Gift gift = new Gift(kind, item.optString("slug", ""), item.optString("name", ""));
                        final JSONArray models = item.optJSONArray("models");
                        if (models != null) {
                            for (int a = 0; a < models.length(); a++) {
                                final JSONObject obj = models.optJSONObject(a);
                                if (obj == null) {
                                    continue;
                                }
                                final Model model = new Model(
                                        obj.optString("k", kind + "/" + obj.optString("f", "model" + a)),
                                        obj.optString("n", ""),
                                        (float) obj.optDouble("r", 1.0),
                                        obj.optString("f", "")
                                );
                                gift.models.add(model);
                                gift.modelByKey.put(model.key, model);
                                MODELS.put(model.key, model);
                            }
                        }
                        final JSONArray patterns = item.optJSONArray("patterns");
                        if (patterns != null) {
                            for (int a = 0; a < patterns.length(); a++) {
                                final JSONObject obj = patterns.optJSONObject(a);
                                if (obj == null) {
                                    continue;
                                }
                                final Pattern pattern = new Pattern(
                                        obj.optString("k", kind + "/" + obj.optString("f", "pattern" + a)),
                                        obj.optString("n", ""),
                                        (float) obj.optDouble("r", 0.5),
                                        obj.optString("f", "")
                                );
                                gift.patterns.add(pattern);
                                gift.patternByKey.put(pattern.key, pattern);
                                PATTERNS.put(pattern.key, pattern);
                            }
                        }
                        final JSONArray backdrops = item.optJSONArray("backdrops");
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
                                final BackdropEntry entry = new BackdropEntry(backdrop, (float) pair.optDouble(1, 1.0));
                                gift.backdrops.add(entry);
                                gift.backdropByKey.put(slug, entry);
                            }
                        }
                        GIFTS.put(kind, gift);
                    }
                }
                loaded = true;
                FileLog.d("Nocta gifts assets: loaded " + GIFTS.size() + " gifts, "
                        + BACKDROPS.size() + " backdrops, " + MODELS.size() + " models, "
                        + PATTERNS.size() + " patterns");
            } catch (Throwable e) {
                loadFailed = true;
                FileLog.e(e);
            }
        }
    }

    public static boolean isLoaded() {
        ensureLoaded();
        return loaded;
    }

    public static Gift gift(String kind) {
        ensureLoaded();
        return kind == null ? null : GIFTS.get(kind);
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
            if (key.equals(model.key) || key.equals(model.file)) {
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
            if (key.equals(pattern.file)) {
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
                    final int slash = item.key.indexOf('/');
                    final String slug = slash >= 0 ? item.key.substring(slash + 1) : item.key;
                    if (key.equalsIgnoreCase(slug) || key.equalsIgnoreCase(item.name)) {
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
                    final int slash = item.key.indexOf('/');
                    final String slug = slash >= 0 ? item.key.substring(slash + 1) : item.key;
                    if (key.equalsIgnoreCase(slug) || key.equalsIgnoreCase(item.name)) {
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
                entry = new BackdropEntry(found, 1.0f);
            }
            return entry;
        }
        if (gift != null && !gift.backdrops.isEmpty()) {
            return gift.backdrops.get(0);
        }
        final Backdrop fallback = BACKDROPS.get("midnight-blue");
        return fallback == null ? null : new BackdropEntry(fallback, 1.0f);
    }

    public static float backdropRarity(String kind, String key) {
        final Gift gift = gift(kind);
        final Backdrop found = findBackdrop(key);
        if (gift != null && found != null) {
            final BackdropEntry entry = gift.backdropByKey.get(found.key);
            if (entry != null) {
                return entry.rarity;
            }
        }
        if (gift != null && !gift.backdrops.isEmpty()) {
            return gift.backdrops.get(0).rarity;
        }
        return 1.0f;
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

    public static String patternForDisplay(String kind, String key) {
        final Pattern pattern = resolvePattern(kind, key);
        return pattern == null ? key : pattern.key;
    }

    public static String percent(float value) {
        if (value <= 0f) {
            return "0%";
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

    /** Extracts a bundled .tgs model to app files and returns the real file. */
    public static File modelFile(String relativePath) {
        if (relativePath == null || relativePath.isEmpty()) {
            return null;
        }
        final File dir = cacheDir("nocta_gifts/models");
        final AssetManager manager = assets();
        if (dir == null || manager == null) {
            return null;
        }
        final String safe = relativePath.replace('/', '_').replace('\\', '_');
        final File out = new File(dir, safe);
        if (out.exists() && out.length() > 0) {
            return out;
        }
        synchronized (LOCK) {
            if (out.exists() && out.length() > 0) {
                return out;
            }
            InputStream in = null;
            FileOutputStream fos = null;
            try {
                in = manager.open(ASSET_ROOT + relativePath);
                fos = new FileOutputStream(out);
                final byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    fos.write(buffer, 0, read);
                }
                fos.flush();
                return out.length() > 0 ? out : null;
            } catch (Throwable e) {
                FileLog.e(e);
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                return null;
            } finally {
                try {
                    if (in != null) in.close();
                } catch (Throwable ignore) {
                }
                try {
                    if (fos != null) fos.close();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private static LruCache<String, Bitmap> patternCache() {
        synchronized (LOCK) {
            if (patternCache == null) {
                patternCache = new LruCache<String, Bitmap>(8 * 1024) {
                    @Override
                    protected int sizeOf(String key, Bitmap value) {
                        return Math.max(1, value.getByteCount() / 1024);
                    }
                };
            }
            return patternCache;
        }
    }

    /** Decodes and caches a downscaled real pattern bitmap. */
    public static Bitmap patternBitmap(String relativePath) {
        if (relativePath == null || relativePath.isEmpty()) {
            return null;
        }
        final LruCache<String, Bitmap> cache = patternCache();
        Bitmap cached = cache.get(relativePath);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        final AssetManager manager = assets();
        if (manager == null) {
            return null;
        }
        synchronized (LOCK) {
            cached = cache.get(relativePath);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            InputStream in = null;
            try {
                in = manager.open(ASSET_ROOT + relativePath);
                final BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = PATTERN_SAMPLE;
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                final Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                if (bitmap != null) {
                    cache.put(relativePath, bitmap);
                }
                return bitmap;
            } catch (Throwable e) {
                FileLog.e(e);
                return null;
            } finally {
                try {
                    if (in != null) in.close();
                } catch (Throwable ignore) {
                }
            }
        }
    }
}
