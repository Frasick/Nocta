/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.Context;
import android.util.Base64;

import com.exteragram.messenger.ExteraConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NoctaGiftMessages;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.Stars.StarsController;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Nocta visual features: real Telegram collectible-style NFT gifts with
 * customisable backdrop/pattern/model/attribute, Nocta Stars and fake Premium.
 * Regular users write through the mini proxy (no GitHub token needed); the
 * shared state lives in nocta_gifts.json and is refreshed through mirrors.
 */
public final class NoctaGifts {

    private static final String FILE_NAME = "nocta_gifts.json";
    private static final String REPO = "Frasick/Nocta";
    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json",
            "https://fastly.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json",
            "https://gcore.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json",
            "https://raw.githack.com/Frasick/Nocta/main/nocta_gifts.json",
            "https://cdn.statically.io/gh/Frasick/Nocta/main/nocta_gifts.json",
            "https://ghproxy.net/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_gifts.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_gifts.json",
            "https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_gifts.json"
    };
    private static final String[] PURGES = {
            "https://purge.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json"
    };
    private static final String API_BASE = "https://api.github.com/repos/" + REPO + "/contents/";
    private static final long REFRESH_INTERVAL = 15L * 1000L;
    private static final int MAX_GIFTS_PER_USER = 60;
    private static final long SYNTHETIC_ID_BASE = -7000000000000000000L;
    private static final Object LOCK = new Object();
    private static final String PENDING_PREFS = "nocta_pending_gifts";
    private static final String PENDING_KEY = "items";
    private static final Object PENDING_LOCK = new Object();
    private static volatile boolean pendingFlushing;

    public static final class GiftType {
        public final String kind;
        public final String emoji;
        public final String name;
        public final int price;
        public final long catalogId;

        GiftType(String kind, String emoji, String name, int price) {
            this(kind, emoji, name, price, 0L);
        }

        GiftType(String kind, String emoji, String name, int price, long catalogId) {
            this.kind = kind;
            this.emoji = emoji;
            this.name = name;
            this.price = price;
            this.catalogId = catalogId;
        }
    }

    /** Real Telegram collectible gift names, with emoji fallback artwork. */
    public static final GiftType[] CATALOG = {
            new GiftType("plush_pepe", "🐸", "Plush Pepe", 250, 5936013938331222567L),
            new GiftType("durovs_cap", "🧢", "Durov's Cap", 300, 5915521180483191380L),
            new GiftType("heart_locket", "💝", "Heart Locket", 400, 5868455043362980631L),
            new GiftType("signet_ring", "💍", "Signet Ring", 500, 5936085638515261992L),
            new GiftType("swiss_watch", "⌚", "Swiss Watch", 600, 5936043693864651359L),
            new GiftType("toy_bear", "🧸", "Toy Bear", 700, 5868220813026526561L),
            new GiftType("bunny_muffin", "🐰", "Bunny Muffin", 800, 5935936766358847989L),
            new GiftType("nail_bracelet", "💅", "Nail Bracelet", 900, 5870720080265871962L),
            new GiftType("diamond_ring", "💎", "Diamond Ring", 1200, 5868503709637411929L),
            new GiftType("crystal_ball", "🔮", "Crystal Ball", 1400, 5841336413697606412L),
            new GiftType("santa_hat", "🎅", "Santa Hat", 1600, 5983471780763796287L),
            new GiftType("electric_skull", "💀", "Electric Skull", 1800, 5846192273657692751L),
            new GiftType("skull_flower", "🌺", "Skull Flower", 2000, 5839038009193792264L),
            new GiftType("jack_in_the_box", "🃏", "Jack-in-the-Box", 2200, 6005659564635063386L),
            new GiftType("spiced_wine", "🍷", "Spiced Wine", 2500, 5913442287462908725L),
            new GiftType("desk_calendar", "📅", "Desk Calendar", 2800, 5782988952268964995L),
            new GiftType("jester_hat", "🎭", "Jester Hat", 3000, 5933590374185435592L),
            new GiftType("cupid_charm", "🏹", "Cupid Charm", 3500, 5868561433997870501L),
            new GiftType("kissed_frog", "🐸", "Kissed Frog", 4000, 5845776576658015084L),
            new GiftType("astral_shard", "🌌", "Astral Shard", 4500, 5933629604416717361L),
            new GiftType("hypno_lollipop", "🍭", "Hypno Lollipop", 5000, 5825895989088617224L),
            new GiftType("snow_globe", "❄️", "Snow Globe", 5500, 5981132629905245483L),
            new GiftType("witch_hat", "🧙", "Witch Hat", 6000, 5821384757304362229L),
            new GiftType("mad_pumpkins", "🎃", "Mad Pumpkin", 6500, 5841632504448025405L),
            new GiftType("perfume_bottle", "🧴", "Perfume Bottle", 7000, 5913517067138499193L),
            new GiftType("eternal_candle", "🕯️", "Eternal Candle", 7500, 5821205665758053411L),
            new GiftType("berries", "🍓", "Berry Box", 8000, 5882252952218894938L),
            new GiftType("ginger_cookie", "🍪", "Ginger Cookie", 8500, 5983484377902875708L),
            new GiftType("star_notepad", "📒", "Star Notepad", 9000, 5936017773737018241L),
            new GiftType("candy_cane", "🍬", "Candy Cane", 9500, 6003373314888696650L),
    };

    public static final class Backdrop {
        public final String key;
        public final String name;
        public final int center;
        public final int edge;
        public final int patternColor;
        public final int text;

        Backdrop(String key, String name, int center, int edge, int patternColor, int text) {
            this.key = key;
            this.name = name;
            this.center = center;
            this.edge = edge;
            this.patternColor = patternColor;
            this.text = text;
        }
    }

    public static final class Pattern {
        public final String key;
        public final String name;
        public final String glyph;

        Pattern(String key, String name, String glyph) {
            this.key = key;
            this.name = name;
            this.glyph = glyph;
        }
    }

    public static final class Trait {
        public final String key;
        public final String name;

        Trait(String key, String name) {
            this.key = key;
            this.name = name;
        }
    }

    public static final Backdrop[] BACKDROPS = {
            new Backdrop("midnight", "Midnight", 0xFF1B2A4A, 0xFF070B18, 0xFF8FB4FF, 0xFFFFFFFF),
            new Backdrop("ocean", "Ocean", 0xFF1E6F9F, 0xFF06283D, 0xFF7FDBFF, 0xFFFFFFFF),
            new Backdrop("sunset", "Sunset", 0xFFE86A3A, 0xFF5A1E3C, 0xFFFFC857, 0xFFFFFFFF),
            new Backdrop("candy", "Candy", 0xFFFF8FB8, 0xFF7A2150, 0xFFFFFFFF, 0xFFFFFFFF),
            new Backdrop("forest", "Forest", 0xFF237A57, 0xFF0B2E21, 0xFF8FE3B0, 0xFFFFFFFF),
            new Backdrop("royal", "Royal", 0xFF6A3FD1, 0xFF231046, 0xFFFFD166, 0xFFFFFFFF),
            new Backdrop("snow", "Snow", 0xFFDDEBFF, 0xFF7A9CC6, 0xFFFFFFFF, 0xFF1B2A4A),
            new Backdrop("ember", "Ember", 0xFFB33A1F, 0xFF2B0C08, 0xFFFFB703, 0xFFFFFFFF),
            new Backdrop("lavender", "Lavender", 0xFF9B7EDE, 0xFF3A2466, 0xFFE0C3FC, 0xFFFFFFFF),
            new Backdrop("gold", "Golden", 0xFFD4A017, 0xFF5C3D00, 0xFFFFE08A, 0xFF2B1D00)
    };

    public static final Pattern[] PATTERNS = {
            new Pattern("plain", "Plain", ""),
            new Pattern("stars", "Stars", "✦"),
            new Pattern("hearts", "Hearts", "♥"),
            new Pattern("ribbon", "Ribbon", "〰"),
            new Pattern("confetti", "Confetti", "✧"),
            new Pattern("holo", "Holo", "◇"),
            new Pattern("dots", "Dots", "•"),
            new Pattern("snow", "Snow", "❄")
    };

    public static final Trait[] MODELS = {
            new Trait("classic", "Classic"),
            new Trait("rare", "Rare"),
            new Trait("epic", "Epic"),
            new Trait("legendary", "Legendary"),
            new Trait("golden", "Golden"),
            new Trait("crafted", "Crafted")
    };

    public static final Trait[] ATTRS = {
            new Trait("original", "Original"),
            new Trait("lucky", "Lucky"),
            new Trait("signed", "Signed"),
            new Trait("glow", "Glow"),
            new Trait("mythic", "Mythic")
    };

    public static final class GiftRecord {
        public final String kind;
        public final String backdrop;
        public final String pattern;
        public final String model;
        public final String attr;
        public final long from;
        public final long ts;
        public final String fromName;
        public final String fromUsername;
        /** How many roulette upgrades this gift already received. */
        public final int level;
        /** Dropped traits, "type:key:rarity" separated by commas. */
        public final String traits;
        /** True once this gift was upgraded into a unique collectible. */
        public final boolean isUpgraded;
        /** Stable collectible number shown on the card as #N. */
        public final long collectibleNumber;

        public GiftRecord(String kind, String backdrop, String pattern, String model, String attr, long from, long ts) {
            this(kind, backdrop, pattern, model, attr, from, ts, "", "", 0, "", false, 0L);
        }

        public GiftRecord(String kind, String backdrop, String pattern, String model, String attr, long from, long ts, String fromName, String fromUsername) {
            this(kind, backdrop, pattern, model, attr, from, ts, fromName, fromUsername, 0, "", false, 0L);
        }

        public GiftRecord(String kind, String backdrop, String pattern, String model, String attr, long from, long ts, String fromName, String fromUsername, int level, String traits) {
            this(kind, backdrop, pattern, model, attr, from, ts, fromName, fromUsername, level, traits, level > 0, 0L);
        }

        public GiftRecord(String kind, String backdrop, String pattern, String model, String attr, long from, long ts, String fromName, String fromUsername, int level, String traits, boolean isUpgraded, long collectibleNumber) {
            this.kind = kind;
            this.backdrop = backdrop;
            this.pattern = pattern;
            this.model = model;
            this.attr = attr;
            this.from = from;
            this.ts = ts;
            this.fromName = fromName == null ? "" : fromName;
            this.fromUsername = fromUsername == null ? "" : fromUsername;
            this.level = Math.max(0, level);
            this.traits = traits == null ? "" : traits;
            this.isUpgraded = isUpgraded || this.level > 0;
            this.collectibleNumber = collectibleNumber > 0 ? collectibleNumber : fallbackNumber(kind, backdrop, pattern, model, from, ts, this.level);
        }

        private static long fallbackNumber(String kind, String backdrop, String pattern, String model, long from, long ts, int level) {
            final String seed = (kind == null ? "gift" : kind) + "|" + (backdrop == null ? "" : backdrop)
                    + "|" + (pattern == null ? "" : pattern) + "|" + (model == null ? "" : model)
                    + "|" + from + "|" + ts + "|" + level;
            long hash = 0xcbf29ce484222325L;
            for (int a = 0; a < seed.length(); a++) {
                hash ^= seed.charAt(a);
                hash *= 0x100000001b3L;
            }
            return 1000000L + Math.abs(hash % 9000000L);
        }

        /** Same gift with sender name/username filled in, keeping its identity and traits. */
        public GiftRecord withSenderInfo(String name, String username) {
            return new GiftRecord(
                    kind,
                    backdrop,
                    pattern,
                    model,
                    attr,
                    from,
                    ts,
                    name,
                    username,
                    level,
                    traits,
                    isUpgraded,
                    collectibleNumber
            );
        }

        /** Copy of this gift with a new sender, keeping every upgrade trait and number. */
        public GiftRecord withSender(long newFrom, String name, String username) {
            return new GiftRecord(
                    kind,
                    backdrop,
                    pattern,
                    model,
                    attr,
                    newFrom,
                    ts,
                    name,
                    username,
                    level,
                    traits,
                    isUpgraded,
                    collectibleNumber
            );
        }

        /** Copy of this record with new traits after a roulette drop. */
        public GiftRecord withUpgrade(int level, String backdrop, String pattern, String model, String attr, String traits) {
            return new GiftRecord(
                    kind,
                    resolveBackdropKey(kind, backdrop),
                    resolvePatternKey(kind, pattern),
                    resolveModelKey(kind, model),
                    attrByKey(attr).key,
                    from,
                    ts,
                    fromName,
                    fromUsername,
                    Math.max(0, level),
                    traits,
                    true,
                    collectibleNumber
            );
        }

        public String key() {
            return kind + "|" + backdrop + "|" + pattern + "|" + model + "|" + attr + "|" + from + "|" + ts;
        }

        /** Stable collectible identity that survives upgrades, trait changes and sender repair. */
        public String identityKey() {
            if (ts > 0) {
                return kind + "|" + ts;
            }
            return kind + "|0|" + collectibleNumber;
        }

        /** True when both records describe the same collectible before/after an upgrade or sender repair. */
        public boolean sameIdentity(GiftRecord other) {
            if (other == null || kind == null || !kind.equals(other.kind)) {
                return false;
            }
            if (ts != other.ts) {
                return false;
            }
            if (ts <= 0 && collectibleNumber != other.collectibleNumber) {
                return false;
            }
            if (from > 0 && other.from > 0 && from != other.from) {
                return false;
            }
            return true;
        }

        private int quality() {
            int score = 0;
            if (isUpgraded || level > 0) {
                score += 100000;
            }
            score += Math.min(999, level) * 1000;
            if (hasSenderInfo()) {
                score += 300;
            }
            if (!fromName.isEmpty()) {
                score += 60;
            }
            if (!fromUsername.isEmpty()) {
                score += 40;
            }
            if (from > 0) {
                score += 30;
            }
            if (ts > 0) {
                score += 20;
            }
            if (traits != null && !traits.isEmpty()) {
                score += 10;
            }
            return score;
        }

        /** Picks the upgraded/higher-level copy and merges the sender identity from the other copy. */
        public static GiftRecord prefer(GiftRecord a, GiftRecord b) {
            if (a == null) {
                return b;
            }
            if (b == null) {
                return a;
            }
            GiftRecord winner;
            GiftRecord loser;
            if (b.quality() > a.quality()) {
                winner = b;
                loser = a;
            } else {
                winner = a;
                loser = b;
            }
            if (winner.from <= 0 && loser.from > 0) {
                winner = winner.withSender(loser.from,
                        winner.fromName.isEmpty() ? loser.fromName : winner.fromName,
                        winner.fromUsername.isEmpty() ? loser.fromUsername : winner.fromUsername);
            } else if (winner.fromName.isEmpty() && !loser.fromName.isEmpty()
                    || winner.fromUsername.isEmpty() && !loser.fromUsername.isEmpty()) {
                winner = winner.withSenderInfo(
                        winner.fromName.isEmpty() ? loser.fromName : winner.fromName,
                        winner.fromUsername.isEmpty() ? loser.fromUsername : winner.fromUsername);
            }
            return winner;
        }

        boolean hasSenderInfo() {
            return !fromName.isEmpty() || !fromUsername.isEmpty();
        }

        public JSONObject toJson() {
            final JSONObject object = new JSONObject();
            try {
                object.put("kind", kind);
                object.put("backdrop", backdrop);
                object.put("pattern", pattern);
                object.put("model", model);
                object.put("attr", attr);
                object.put("from", from);
                object.put("ts", ts);
                if (level > 0) {
                    object.put("level", level);
                }
                if (traits != null && !traits.isEmpty()) {
                    object.put("traits", traits);
                }
                if (isUpgraded) {
                    object.put("isUpgraded", true);
                }
                if (collectibleNumber > 0) {
                    object.put("number", collectibleNumber);
                }
                if (!fromName.isEmpty()) {
                    object.put("fromName", fromName);
                }
                if (!fromUsername.isEmpty()) {
                    object.put("fromUsername", fromUsername);
                }
            } catch (Throwable ignore) {
            }
            return object;
        }

        static GiftRecord fromJson(JSONObject object) {
            if (object == null) {
                return null;
            }
            final String kind = object.optString("kind", "");
            final GiftType type = byKind(kind);
            if (type == null) {
                return null;
            }
            return new GiftRecord(
                    type.kind,
                    resolveBackdropKey(type.kind, object.optString("backdrop", "")),
                    resolvePatternKey(type.kind, object.optString("pattern", "")),
                    resolveModelKey(type.kind, object.optString("model", "")),
                    attrByKey(object.optString("attr", "")).key,
                    Math.max(0L, object.optLong("from", 0)),
                    Math.max(0L, object.optLong("ts", 0)),
                    object.optString("fromName", ""),
                    object.optString("fromUsername", ""),
                    Math.max(0, object.optInt("level", 0)),
                    object.optString("traits", ""),
                    object.optBoolean("isUpgraded", false),
                    object.optLong("number", 0L)
            );
        }
    }

    private static final class RemoteData {
        final Set<Long> premium = new HashSet<>();
        final HashMap<Long, List<GiftRecord>> owners = new HashMap<>();
        final HashMap<Long, Long> stars = new HashMap<>();
        long updated;
        int totalGifts;
    }

    private static final class RemoteFile {
        JSONObject root;
        String sha;
    }

    private static String cacheKey;
    private static RemoteData cacheData;

    private NoctaGifts() {
    }

    private static volatile GiftType[] allCatalog;

    public static GiftType[] catalog() {
        GiftType[] cached = allCatalog;
        if (cached != null) {
            return cached;
        }
        synchronized (NoctaGifts.class) {
            if (allCatalog != null) {
                return allCatalog;
            }
            final ArrayList<GiftType> full = new ArrayList<>();
            Collections.addAll(full, CATALOG);
            final HashSet<String> known = new HashSet<>();
            for (int a = 0; a < CATALOG.length; a++) {
                known.add(CATALOG[a].kind);
            }
            for (NoctaGiftAssets.Gift asset : NoctaGiftAssets.allGifts()) {
                if (asset == null || asset.id == null || asset.id.isEmpty() || known.contains(asset.kind)) {
                    continue;
                }
                long id = 0L;
                try {
                    id = Long.parseLong(asset.id);
                } catch (Throwable ignore) {
                    continue;
                }
                if (id == 0L) {
                    continue;
                }
                final String name = asset.name.isEmpty() ? asset.kind : asset.name;
                final int price = Math.max(250, Math.min(10000, 250 + Math.abs(asset.kind.hashCode()) % 40 * 250));
                full.add(new GiftType(asset.kind, "🎁", name, price, id));
                known.add(asset.kind);
            }
            cached = full.toArray(new GiftType[0]);
            allCatalog = cached;
            return cached;
        }
    }
    /** Plain catalog records used by the real-looking gift picker. */
    public static List<GiftRecord> sendCatalog() {
        final ArrayList<GiftRecord> list = new ArrayList<>();
        final GiftType[] all = catalog();
        for (int a = 0; a < all.length; a++) {
            final GiftType type = all[a];
            final String backdrop = NoctaGiftAssets.defaultBackdropKey(type.kind);
            final String pattern = NoctaGiftAssets.defaultPatternKey(type.kind);
            final String model = NoctaGiftAssets.defaultModelKey(type.kind);
            list.add(new GiftRecord(
                    type.kind,
                    backdrop == null ? backdropByKey(null).key : backdrop,
                    pattern == null ? patternByKey(null).key : pattern,
                    model == null ? modelByKey(null).key : model,
                    "original",
                    0,
                    0
            ));
        }
        return list;
    }

    public static GiftType byKind(String kind) {
        if (kind == null) {
            return null;
        }
        final GiftType[] all = catalog();
        for (int a = 0; a < all.length; a++) {
            if (all[a].kind.equals(kind)) {
                return all[a];
            }
        }
        return null;
    }

    public static Backdrop backdropByKey(String key) {
        final NoctaGiftAssets.Backdrop real = NoctaGiftAssets.findBackdrop(key);
        if (real != null) {
            return new Backdrop(real.key, real.name, real.center, real.edge, real.patternColor, real.text);
        }
        if (key != null) {
            for (int a = 0; a < BACKDROPS.length; a++) {
                if (BACKDROPS[a].key.equals(key)) {
                    return BACKDROPS[a];
                }
            }
        }
        return BACKDROPS[0];
    }

    public static Pattern patternByKey(String key) {
        final NoctaGiftAssets.Pattern real = NoctaGiftAssets.findPattern(key);
        if (real != null) {
            return new Pattern(real.key, real.name, "");
        }
        if (key != null) {
            for (int a = 0; a < PATTERNS.length; a++) {
                if (PATTERNS[a].key.equals(key)) {
                    return PATTERNS[a];
                }
            }
        }
        return PATTERNS[0];
    }

    public static Trait modelByKey(String key) {
        final NoctaGiftAssets.Model real = NoctaGiftAssets.findModel(key);
        if (real != null) {
            return new Trait(real.key, real.name);
        }
        if (key != null) {
            for (int a = 0; a < MODELS.length; a++) {
                if (MODELS[a].key.equals(key)) {
                    return MODELS[a];
                }
            }
        }
        return MODELS[0];
    }

    private static String resolveBackdropKey(String kind, String key) {
        final NoctaGiftAssets.BackdropEntry entry = NoctaGiftAssets.resolveBackdrop(kind, key);
        if (entry != null && entry.backdrop != null) {
            return entry.backdrop.key;
        }
        return backdropByKey(key).key;
    }

    private static String resolvePatternKey(String kind, String key) {
        final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(kind, key);
        if (pattern != null) {
            return pattern.key;
        }
        return patternByKey(key).key;
    }

    private static String resolveModelKey(String kind, String key) {
        final NoctaGiftAssets.Model model = NoctaGiftAssets.resolveModel(kind, key);
        if (model != null) {
            return model.key;
        }
        return modelByKey(key).key;
    }

    public static Trait attrByKey(String key) {
        if (key != null) {
            for (int a = 0; a < ATTRS.length; a++) {
                if (ATTRS[a].key.equals(key)) {
                    return ATTRS[a];
                }
            }
        }
        return ATTRS[0];
    }

    public static String giftName(GiftType type) {
        return type == null ? "" : type.name;
    }

    public static String displayName(GiftType type) {
        return type == null ? "" : type.emoji + " " + type.name;
    }

    public static String backdropName(String key) {
        return backdropByKey(key).name;
    }

    public static String patternName(String key) {
        return patternByKey(key).name;
    }

    public static String modelName(String key) {
        return modelByKey(key).name;
    }

    public static String attrName(String key) {
        return attrByKey(key).name;
    }

    public static String shortTraits(GiftRecord record) {
        if (record == null) {
            return "";
        }
        return backdropName(record.backdrop) + " · " + patternName(record.pattern);
    }

    public static String describe(GiftRecord record) {
        if (record == null) {
            return "";
        }
        final GiftType type = byKind(record.kind);
        final String name = type == null ? "Gift" : displayName(type);
        return name + " · " + shortTraits(record);
    }

    public static String detailsText(GiftRecord record) {
        if (record == null) {
            return "";
        }
        final StringBuilder builder = new StringBuilder();
        final GiftType type = byKind(record.kind);
        builder.append(type == null ? "Gift" : displayName(type));
        final NoctaGiftAssets.BackdropEntry backdrop = NoctaGiftAssets.resolveBackdrop(record.kind, record.backdrop);
        final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(record.kind, record.pattern);
        final NoctaGiftAssets.Model model = NoctaGiftAssets.resolveModel(record.kind, record.model);
        builder.append("\nBackdrop: ").append(backdropName(record.backdrop));
        if (backdrop != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(backdrop.rarity()));
        }
        builder.append("\nPattern: ").append(patternName(record.pattern));
        if (pattern != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(pattern.rarity()));
        }
        builder.append("\nModel: ").append(modelName(record.model));
        if (model != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(model.rarity()));
        }
        builder.append("\nAttribute: ").append(attrName(record.attr));
        builder.append("\nCollectible: #").append(record.collectibleNumber);
        if (record.from > 0) {
            builder.append("\n").append(LocaleController.formatString(R.string.NoctaGiftsFrom, String.valueOf(record.from)));
        }
        return builder.toString();
    }

    public static TL_stars.starGiftAttributeBackdrop backdropAttribute(Backdrop backdrop) {
        if (backdrop == null) {
            backdrop = BACKDROPS[0];
        }
        final TL_stars.starGiftAttributeBackdrop attr = new TL_stars.starGiftAttributeBackdrop();
        attr.name = backdrop.name;
        attr.backdrop_id = Math.abs(backdrop.key.hashCode());
        attr.center_color = backdrop.center;
        attr.edge_color = backdrop.edge;
        attr.pattern_color = backdrop.patternColor;
        attr.text_color = backdrop.text;
        attr.rarity = new TL_stars.TL_starGiftAttributeRarity();
        return attr;
    }

    public static GiftRecord createRecord(String kind, String backdrop, String pattern, String model, String attr, long from) {
        final GiftType type = byKind(kind);
        if (type == null) {
            return null;
        }
        return new GiftRecord(
                type.kind,
                resolveBackdropKey(type.kind, backdrop),
                resolvePatternKey(type.kind, pattern),
                resolveModelKey(type.kind, model),
                attrByKey(attr).key,
                Math.max(0L, from),
                System.currentTimeMillis()
        );
    }

    public static long stars() {
        return ExteraConfig.getNoctaStars();
    }

    public static void addStars(long amount) {
        final long next = ExteraConfig.getNoctaStars() + amount;
        ExteraConfig.setNoctaStars(Math.max(0L, next));
        notifyChanged();
    }

    private static void addMerged(List<GiftRecord> list, GiftRecord record) {
        if (list == null || record == null) {
            return;
        }
        for (int a = 0; a < list.size(); a++) {
            final GiftRecord existing = list.get(a);
            if (existing != null && existing.sameIdentity(record)) {
                list.set(a, GiftRecord.prefer(existing, record));
                return;
            }
        }
        list.add(record);
    }

    private static List<GiftRecord> normalizeRecords(List<GiftRecord> input) {
        final ArrayList<GiftRecord> out = new ArrayList<>();
        if (input != null) {
            for (int a = 0; a < input.size(); a++) {
                addMerged(out, input.get(a));
            }
        }
        return out;
    }

    private static JSONArray mergeRecordArray(JSONArray oldList, GiftRecord record) throws Exception {
        final ArrayList<GiftRecord> out = new ArrayList<>();
        int insertAt = -1;
        GiftRecord chosen = record;
        if (oldList != null) {
            for (int a = 0; a < oldList.length(); a++) {
                final GiftRecord item = GiftRecord.fromJson(oldList.optJSONObject(a));
                if (item == null) {
                    continue;
                }
                if (item.sameIdentity(record)) {
                    if (insertAt < 0) {
                        insertAt = out.size();
                    }
                    chosen = GiftRecord.prefer(item, chosen);
                } else {
                    out.add(item);
                }
            }
        }
        if (insertAt >= 0 && insertAt <= out.size()) {
            out.add(insertAt, chosen);
        } else {
            out.add(chosen);
        }
        final JSONArray array = new JSONArray();
        for (int a = 0; a < out.size(); a++) {
            array.put(out.get(a).toJson());
        }
        return array;
    }

    public static List<GiftRecord> ownedRecords() {
        final ArrayList<GiftRecord> list = new ArrayList<>();
        final String raw = ExteraConfig.getNoctaOwnedGifts();
        if (raw == null || raw.trim().isEmpty()) {
            return list;
        }
        try {
            final JSONArray array = new JSONArray(raw);
            for (int a = 0; a < array.length(); a++) {
                final Object item = array.opt(a);
                if (item instanceof JSONObject) {
                    final GiftRecord record = GiftRecord.fromJson((JSONObject) item);
                    if (record != null) {
                        list.add(record);
                    }
                } else if (item instanceof String) {
                    final GiftType type = byKind((String) item);
                    if (type != null) {
                        list.add(new GiftRecord(
                                type.kind,
                                resolveBackdropKey(type.kind, null),
                                resolvePatternKey(type.kind, null),
                                resolveModelKey(type.kind, null),
                                "original",
                                0,
                                0
                        ));
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.d("Nocta gifts: bad owned json, " + e);
        }
        return normalizeRecords(list);
    }

    private static void saveOwned(List<GiftRecord> list) {
        final JSONArray array = new JSONArray();
        if (list != null) {
            for (int a = 0; a < list.size(); a++) {
                final GiftRecord record = list.get(a);
                if (record != null) {
                    array.put(record.toJson());
                }
            }
        }
        ExteraConfig.setNoctaOwnedGifts(array.toString());
    }

    public static void appendOwned(GiftRecord record) {
        if (record == null) {
            return;
        }
        synchronized (LOCK) {
            final List<GiftRecord> list = ownedRecords();
            addMerged(list, record);
            if (list.size() > MAX_GIFTS_PER_USER) {
                while (list.size() > MAX_GIFTS_PER_USER) {
                    list.remove(0);
                }
            }
            saveOwned(list);
        }
        notifyChanged();
    }

    public static boolean consumeOwnedRecord(GiftRecord record) {
        if (record == null) {
            return false;
        }
        synchronized (LOCK) {
            final List<GiftRecord> list = ownedRecords();
            boolean removed = false;
            for (int a = list.size() - 1; a >= 0; a--) {
                final GiftRecord item = list.get(a);
                if (item != null && item.sameIdentity(record)) {
                    list.remove(a);
                    removed = true;
                }
            }
            if (removed) {
                saveOwned(list);
                notifyChanged();
                return true;
            }
        }
        return false;
    }

    /** Replaces an owned record in place (used by the upgrade roulette), collapsing old duplicates. */
    public static boolean replaceOwned(GiftRecord oldRecord, GiftRecord newRecord) {
        if (oldRecord == null || newRecord == null) {
            return false;
        }
        synchronized (LOCK) {
            final List<GiftRecord> list = ownedRecords();
            final ArrayList<GiftRecord> out = new ArrayList<>();
            boolean replaced = false;
            for (int a = 0; a < list.size(); a++) {
                final GiftRecord item = list.get(a);
                if (item == null || item.sameIdentity(oldRecord) || item.sameIdentity(newRecord)) {
                    if (!replaced) {
                        out.add(newRecord);
                        replaced = true;
                    }
                } else {
                    out.add(item);
                }
            }
            if (replaced) {
                saveOwned(out);
                notifyChanged();
                NoctaUpgrades.log("owned record updated: " + newRecord.kind + " level=" + newRecord.level);
                return true;
            }
        }
        return false;
    }

    /** Stores an upgraded gift locally even when it only arrived from the shared list. */
    public static void storeUpgraded(GiftRecord oldRecord, GiftRecord newRecord) {
        if (newRecord == null) {
            return;
        }
        if (!replaceOwned(oldRecord, newRecord)) {
            appendOwned(newRecord);
            NoctaUpgrades.log("owned record added after upgrade: " + newRecord.kind);
        }
        NoctaGiftMessages.updateUpgraded(oldRecord, newRecord);
    }

    /** Replaces the shared entry so every Nocta user sees the new traits. */
    public static void applyUpgradedRecord(long toId, GiftRecord record) {
        if (toId <= 0 || record == null) {
            return;
        }
        synchronized (LOCK) {
            try {
                final String raw = ExteraConfig.getNoctaRemoteGifts();
                JSONObject root = null;
                if (raw != null && !raw.trim().isEmpty()) {
                    try {
                        root = new JSONObject(raw);
                    } catch (Throwable ignore) {
                        root = null;
                    }
                }
                if (root == null) {
                    root = new JSONObject();
                    root.put("updated", 0);
                    root.put("premium", new JSONArray());
                    root.put("owners", new JSONObject());
                    root.put("stars", new JSONObject());
                }
                JSONObject owners = root.optJSONObject("owners");
                if (owners == null) {
                    owners = new JSONObject();
                    root.put("owners", owners);
                }
                final String key = String.valueOf(toId);
                final JSONArray list = mergeRecordArray(owners.optJSONArray(key), record);
                while (list.length() > MAX_GIFTS_PER_USER) {
                    list.remove(0);
                }
                owners.put(key, list);
                root.put("owners", owners);
                root.put("updated", System.currentTimeMillis());
                ExteraConfig.setNoctaRemoteGifts(root.toString());
                cacheKey = null;
                cacheData = null;
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        try {
            NoctaGiftMessages.syncRemote();
        } catch (Throwable ignore) {
        }
        notifyChanged();
    }

    public static int ownedCount(String kind) {
        if (kind == null) {
            return 0;
        }
        int count = 0;
        final List<GiftRecord> list = ownedRecords();
        for (int a = 0; a < list.size(); a++) {
            if (kind.equals(list.get(a).kind)) {
                count++;
            }
        }
        return count;
    }

    public static boolean buy(String kind) {
        final GiftType type = byKind(kind);
        if (type == null) {
            return false;
        }
        final long balance = ExteraConfig.getNoctaStars();
        if (balance < type.price) {
            return false;
        }
        ExteraConfig.setNoctaStars(balance - type.price);
        final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        final GiftRecord record = createRecord(type.kind, null, null, null, null, selfId);
        if (record == null) {
            return false;
        }
        final GiftRecord owned = record.withSender(selfId, currentUserName(), currentUserUsername());
        appendOwned(owned);
        return true;
    }

    public static boolean isFakePremium(long userId) {
        return isFakePremium(UserConfig.selectedAccount, userId);
    }

    public static boolean isFakePremium(int account, long userId) {
        if (userId <= 0) {
            return false;
        }
        try {
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            if (userId == selfId) {
                return ExteraConfig.getNoctaFakePremium();
            }
        } catch (Throwable ignore) {
        }
        return remote().premium.contains(userId);
    }

    private static RemoteData remote() {
        final String raw = ExteraConfig.getNoctaRemoteGifts();
        if (cacheData != null && raw.equals(cacheKey)) {
            return cacheData;
        }
        final RemoteData parsed = parseRemote(raw);
        cacheKey = raw;
        cacheData = parsed;
        return parsed;
    }

    private static RemoteData parseRemote(String raw) {
        final RemoteData data = new RemoteData();
        if (raw == null || raw.trim().isEmpty()) {
            return data;
        }
        try {
            final JSONObject root = new JSONObject(raw);
            data.updated = root.optLong("updated", 0);
            final JSONArray premium = root.optJSONArray("premium");
            if (premium != null) {
                for (int a = 0; a < premium.length(); a++) {
                    final long id = premium.optLong(a, 0);
                    if (id > 0) {
                        data.premium.add(id);
                    }
                }
            }
            final JSONObject owners = root.optJSONObject("owners");
            if (owners != null) {
                final Iterator<String> keys = owners.keys();
                while (keys.hasNext()) {
                    final String key = keys.next();
                    long ownerId;
                    try {
                        ownerId = Long.parseLong(key);
                    } catch (Throwable ignore) {
                        continue;
                    }
                    if (ownerId <= 0) {
                        continue;
                    }
                    final JSONArray gifts = owners.optJSONArray(key);
                    if (gifts == null) {
                        continue;
                    }
                    final ArrayList<GiftRecord> list = new ArrayList<>();
                    for (int a = 0; a < gifts.length(); a++) {
                        final GiftRecord record = GiftRecord.fromJson(gifts.optJSONObject(a));
                        if (record != null) {
                            addMerged(list, record);
                        }
                    }
                    if (!list.isEmpty()) {
                        data.owners.put(ownerId, list);
                        data.totalGifts += list.size();
                    }
                }
            }
            final JSONObject starsObj = root.optJSONObject("stars");
            if (starsObj != null) {
                final Iterator<String> starKeys = starsObj.keys();
                while (starKeys.hasNext()) {
                    final String key = starKeys.next();
                    long id;
                    try {
                        id = Long.parseLong(key);
                    } catch (Throwable ignore) {
                        continue;
                    }
                    if (id <= 0) {
                        continue;
                    }
                    data.stars.put(id, Math.max(0L, starsObj.optLong(key, 0)));
                    data.totalGifts++;
                }
            }
        } catch (Throwable e) {
            FileLog.d("Nocta gifts: bad remote json, " + e);
        }
        return data;
    }

    public static void applyRemoteRecord(long toId, GiftRecord record) {
        if (toId <= 0 || record == null) {
            return;
        }
        synchronized (LOCK) {
            try {
                final String raw = ExteraConfig.getNoctaRemoteGifts();
                JSONObject root = null;
                if (raw != null && !raw.trim().isEmpty()) {
                    try {
                        root = new JSONObject(raw);
                    } catch (Throwable ignore) {
                        root = null;
                    }
                }
                if (root == null) {
                    root = new JSONObject();
                    root.put("updated", 0);
                    root.put("premium", new JSONArray());
                    root.put("owners", new JSONObject());
                    root.put("stars", new JSONObject());
                }
                JSONObject owners = root.optJSONObject("owners");
                if (owners == null) {
                    owners = new JSONObject();
                    root.put("owners", owners);
                }
                final String key = String.valueOf(toId);
                final JSONArray list = mergeRecordArray(owners.optJSONArray(key), record);
                while (list.length() > MAX_GIFTS_PER_USER) {
                    list.remove(0);
                }
                owners.put(key, list);
                root.put("owners", owners);
                if (!root.has("premium")) {
                    root.put("premium", new JSONArray());
                }
                if (!root.has("stars")) {
                    root.put("stars", new JSONObject());
                }
                root.put("updated", System.currentTimeMillis());
                ExteraConfig.setNoctaRemoteGifts(root.toString());
                cacheKey = null;
                cacheData = null;
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        try {
            NoctaGiftMessages.syncRemote();
        } catch (Throwable ignore) {
        }
        notifyChanged();
    }

    public static int giftCount(long userId) {
        if (userId <= 0) {
            return 0;
        }
        return recordsFor(userId).size();
    }

    public static String summary(long userId) {
        if (userId <= 0) {
            return "";
        }
        final List<GiftRecord> list = recordsFor(userId);
        if (list == null || list.isEmpty()) {
            return "";
        }
        final LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();
        for (int a = 0; a < list.size(); a++) {
            final String kind = list.get(a).kind;
            final Integer old = counts.get(kind);
            counts.put(kind, old == null ? 1 : old + 1);
        }
        final StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            final GiftType type = byKind(entry.getKey());
            if (type == null) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append("  ");
            }
            builder.append(type.emoji);
            if (entry.getValue() > 1) {
                builder.append("x").append(entry.getValue());
            }
        }
        return builder.toString();
    }

    public static String listText(long userId) {
        final List<GiftRecord> list = userId > 0 ? recordsFor(userId) : null;
        if (list == null || list.isEmpty()) {
            return LocaleController.getString(R.string.NoctaGiftsOwnedEmpty);
        }
        final StringBuilder builder = new StringBuilder();
        for (int a = 0; a < list.size(); a++) {
            final GiftRecord record = list.get(a);
            final GiftType type = byKind(record.kind);
            if (type == null) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(type.emoji).append(' ').append(type.name)
                    .append(" · ").append(shortTraits(record));
            if (record.from > 0) {
                builder.append(" — ")
                        .append(LocaleController.formatString(R.string.NoctaGiftsFrom, senderName(record)));
            }
        }
        return builder.toString();
    }

    public static List<GiftRecord> recordsFor(long userId) {
        final ArrayList<GiftRecord> result = new ArrayList<>();
        if (userId <= 0) {
            return result;
        }
        final List<GiftRecord> remoteList = remote().owners.get(userId);
        if (remoteList != null) {
            for (int a = 0; a < remoteList.size(); a++) {
                addMerged(result, remoteList.get(a));
            }
        }
        try {
            final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            if (userId == selfId) {
                final List<GiftRecord> owned = ownedRecords();
                for (int a = 0; a < owned.size(); a++) {
                    addMerged(result, owned.get(a));
                }
            }
        } catch (Throwable ignore) {
        }
        return result;
    }

    public static boolean isSyntheticGift(TL_stars.SavedStarGift saved) {
        return saved != null && saved.gift != null && saved.gift.id <= SYNTHETIC_ID_BASE;
    }

    public static boolean isSyntheticGift(TL_stars.StarGift gift) {
        return gift != null && gift.id <= SYNTHETIC_ID_BASE;
    }

    public static GiftType syntheticKind(TL_stars.StarGift gift) {
        if (!isSyntheticGift(gift) || gift.slug == null) {
            return null;
        }
        String slug = gift.slug;
        final int cut = slug.indexOf('|');
        if (cut >= 0) {
            slug = slug.substring(0, cut);
        }
        return byKind(slug);
    }

    /** Rebuilds a sendable record from a synthetic catalog gift shown in the picker. */
    public static GiftRecord recordFromSyntheticGift(TL_stars.StarGift gift, long from) {
        if (!isSyntheticGift(gift) || gift.slug == null) {
            return null;
        }
        String kind = gift.slug;
        String backdrop = null;
        String pattern = null;
        String model = null;
        String attr = "original";
        int level = 0;
        String traits = "";
        boolean upgraded = false;
        long number = 0L;
        String fromName = "";
        String fromUsername = "";
        long ts = 0L;
        final String[] parts = gift.slug.split("\\|", -1);
        if (parts.length > 0) kind = parts[0];
        if (parts.length > 1) backdrop = parts[1];
        if (parts.length > 2) pattern = parts[2];
        if (parts.length > 3) model = parts[3];
        if (parts.length > 4) attr = parts[4];
        if (parts.length > 5) {
            try {
                level = Math.max(0, Integer.parseInt(parts[5]));
            } catch (Throwable ignore) {
            }
        }
        if (parts.length > 6) traits = parts[6];
        if (parts.length > 7) {
            try {
                number = Math.max(0L, Long.parseLong(parts[7]));
            } catch (Throwable ignore) {
            }
        }
        if (parts.length > 8) upgraded = "1".equals(parts[8]);
        if (parts.length > 9) fromName = parts[9];
        if (parts.length > 10) fromUsername = parts[10];
        if (parts.length > 11) {
            try {
                ts = Math.max(0L, Long.parseLong(parts[11]));
            } catch (Throwable ignore) {
            }
        }
        final GiftType type = byKind(kind);
        if (type == null) {
            return null;
        }
        return new GiftRecord(
                type.kind,
                resolveBackdropKey(type.kind, backdrop),
                resolvePatternKey(type.kind, pattern),
                resolveModelKey(type.kind, model),
                attrByKey(attr).key,
                Math.max(0L, from),
                ts > 0 ? ts : System.currentTimeMillis(),
                fromName,
                fromUsername,
                level,
                traits,
                upgraded,
                number
        );
    }

    /** All shared gift records, grouped by recipient id. */
    public static HashMap<Long, List<GiftRecord>> remoteOwners() {
        return new HashMap<>(remote().owners);
    }

    public static GiftType syntheticKind(TL_stars.SavedStarGift saved) {
        if (!isSyntheticGift(saved) || saved.gift.slug == null) {
            return null;
        }
        String slug = saved.gift.slug;
        final int cut = slug.indexOf('|');
        if (cut >= 0) {
            slug = slug.substring(0, cut);
        }
        return byKind(slug);
    }

    public static GiftRecord syntheticRecord(TL_stars.SavedStarGift saved) {
        final GiftType type = syntheticKind(saved);
        if (type == null) {
            return null;
        }
        String backdrop = null;
        String pattern = null;
        String model = null;
        String attr = "original";
        int level = 0;
        String traits = "";
        boolean upgraded = false;
        long number = 0L;
        String fromName = "";
        String fromUsername = "";
        long ts = 0L;
        if (saved.gift.slug != null) {
            final String[] parts = saved.gift.slug.split("\\|", -1);
            if (parts.length > 1) backdrop = parts[1];
            if (parts.length > 2) pattern = parts[2];
            if (parts.length > 3) model = parts[3];
            if (parts.length > 4) attr = parts[4];
            if (parts.length > 5) {
                try {
                    level = Math.max(0, Integer.parseInt(parts[5]));
                } catch (Throwable ignore) {
                }
            }
            if (parts.length > 6) traits = parts[6];
            if (parts.length > 7) {
                try {
                    number = Math.max(0L, Long.parseLong(parts[7]));
                } catch (Throwable ignore) {
                }
            }
            if (parts.length > 8) upgraded = "1".equals(parts[8]);
            if (parts.length > 9) fromName = parts[9];
            if (parts.length > 10) fromUsername = parts[10];
            if (parts.length > 11) {
                try {
                    ts = Math.max(0L, Long.parseLong(parts[11]));
                } catch (Throwable ignore) {
                }
            }
        }
        final long senderId = saved.from_id instanceof TLRPC.TL_peerUser
                ? ((TLRPC.TL_peerUser) saved.from_id).user_id : 0L;
        if ((fromName == null || fromName.isEmpty()) && (fromUsername == null || fromUsername.isEmpty())) {
            try {
                final int account = UserConfig.selectedAccount;
                final long selfId = UserConfig.getInstance(account).getClientUserId();
                if (senderId > 0 && senderId == selfId) {
                    fromName = currentUserName();
                    fromUsername = currentUserUsername();
                } else if (senderId > 0) {
                    final TLRPC.User sender = MessagesController.getInstance(account).getUser(senderId);
                    if (sender != null) {
                        fromName = UserObject.getUserName(sender);
                        if (sender.username != null) {
                            fromUsername = sender.username;
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        return new GiftRecord(
                type.kind,
                resolveBackdropKey(type.kind, backdrop),
                resolvePatternKey(type.kind, pattern),
                resolveModelKey(type.kind, model),
                attrByKey(attr).key,
                Math.max(0L, senderId),
                ts > 0 ? ts : Math.max(0L, saved.date * 1000L),
                fromName,
                fromUsername,
                level,
                traits,
                upgraded,
                number
        );
    }

    private static long lastCatalogEnsure;
    private static long lastCatalogRetry;

    /** Requests Telegram's real star gift catalog when it has not been loaded yet. */
    public static void ensureCatalogLoaded() {
        try {
            final StarsController controller = StarsController.getInstance(UserConfig.selectedAccount);
            if (controller == null) {
                return;
            }
            if (!controller.giftsLoaded && !controller.giftsLoading) {
                final long now = System.currentTimeMillis();
                if (now - lastCatalogEnsure > 20000L) {
                    lastCatalogEnsure = now;
                    FileLog.d("NoctaGifts: requesting gift catalog");
                    controller.loadStarGifts();
                }
            }
        } catch (Throwable ignore) {
        }
    }

    /** Real Telegram sticker document for a catalog gift, or null to keep the emoji fallback. */
    public static TLRPC.Document catalogDocument(GiftType type) {
        if (type == null) {
            return null;
        }
        try {
            ensureCatalogLoaded();
            final StarsController controller = StarsController.getInstance(UserConfig.selectedAccount);
            if (controller == null) {
                return null;
            }
            TLRPC.Document document = findCatalogDocument(controller.gifts, type);
            if (document == null) {
                document = findCatalogDocument(controller.sortedGifts, type);
            }
            if (document == null) {
                document = findCatalogDocument(controller.birthdaySortedGifts, type);
            }
            if (document == null) {
                logCatalogMiss(type, controller);
                final long now = System.currentTimeMillis();
                if (controller.gifts.isEmpty() && now - lastCatalogRetry > 15000L) {
                    lastCatalogRetry = now;
                    FileLog.d("NoctaGifts: retrying empty gift catalog");
                    controller.invalidateStarGifts();
                }
            }
            return document;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static TLRPC.Document findCatalogDocument(List<TL_stars.StarGift> list, GiftType type) {
        if (list == null || list.isEmpty()) {
            return null;
        }
        if (type.catalogId != 0L) {
            for (int a = 0; a < list.size(); a++) {
                final TL_stars.StarGift item = list.get(a);
                if (item == null || item.id != type.catalogId) {
                    continue;
                }
                final TLRPC.Document document = item.getDocument();
                if (document != null) {
                    logCatalogResolved(type, item, "id");
                    return document;
                }
            }
        }
        final String wantedName = normalizeCatalogName(type.name);
        final String wantedKind = normalizeCatalogName(type.kind);
        for (int a = 0; a < list.size(); a++) {
            final TL_stars.StarGift item = list.get(a);
            if (item == null) {
                continue;
            }
            String candidate = item.title;
            if (candidate == null || candidate.isEmpty()) {
                candidate = item.slug;
            }
            final String normalized = normalizeCatalogName(candidate);
            if (!normalized.isEmpty() && (normalized.equals(wantedName) || normalized.equals(wantedKind))) {
                final TLRPC.Document document = item.getDocument();
                if (document != null) {
                    logCatalogResolved(type, item, "title");
                    return document;
                }
            }
        }
        return null;
    }

    private static final Set<String> catalogLogged = new HashSet<>();
    private static long lastCatalogLog;

    private static void logCatalogResolved(GiftType type, TL_stars.StarGift item, String via) {
        if (catalogLogged.add("hit:" + type.kind + ":" + via)) {
            FileLog.d("NoctaGifts: catalog hit kind=" + type.kind + " via=" + via
                    + " id=" + item.id + " title=" + item.title);
        }
    }

    private static void logCatalogMiss(GiftType type, StarsController controller) {
        final String key = "miss:" + type.kind + ":" + controller.giftsLoaded + ":" + controller.giftsLoading
                + ":" + controller.gifts.size() + ":" + controller.giftsHash;
        final long now = System.currentTimeMillis();
        if (!catalogLogged.add(key) && now - lastCatalogLog < 30000L) {
            return;
        }
        lastCatalogLog = now;
        final StringBuilder sample = new StringBuilder();
        for (int a = 0; a < controller.gifts.size() && a < 6; a++) {
            final TL_stars.StarGift item = controller.gifts.get(a);
            if (item == null) {
                continue;
            }
            if (sample.length() > 0) {
                sample.append("; ");
            }
            sample.append(item.id).append('=').append(item.title)
                    .append(" doc=").append(item.getDocument() != null);
        }
        FileLog.d("NoctaGifts: catalog miss kind=" + type.kind + " catalogId=" + type.catalogId
                + " loaded=" + controller.giftsLoaded + " loading=" + controller.giftsLoading
                + " size=" + controller.gifts.size() + " sample=[" + sample + "]");
    }

    private static String normalizeCatalogName(String value) {
        if (value == null) {
            return "";
        }
        final StringBuilder builder = new StringBuilder();
        for (int a = 0; a < value.length(); a++) {
            final char c = Character.toLowerCase(value.charAt(a));
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    public static TL_stars.SavedStarGift syntheticGift(int index, GiftRecord record) {
        final GiftType type = record == null ? null : byKind(record.kind);
        if (type == null) {
            return null;
        }
        final boolean upgraded = record.isUpgraded && record.level > 0;
        final String backdropKey = resolveBackdropKey(type.kind, record.backdrop);
        final String patternKey = resolvePatternKey(type.kind, record.pattern);
        final String modelKey = resolveModelKey(type.kind, record.model);
        final TL_stars.TL_starGift gift = new TL_stars.TL_starGift();
        gift.id = SYNTHETIC_ID_BASE - index;
        gift.gift_id = gift.id;
        gift.title = displayName(type);
        gift.slug = type.kind + "|" + backdropKey
                + "|" + patternKey
                + "|" + modelKey
                + "|" + attrByKey(record.attr).key
                + "|" + record.level
                + "|" + (record.traits == null ? "" : record.traits)
                + "|" + (upgraded ? record.collectibleNumber : 0L)
                + "|" + (upgraded ? "1" : "0")
                + "|" + (record.fromName == null ? "" : record.fromName.replace('|', ' '))
                + "|" + (record.fromUsername == null ? "" : record.fromUsername.replace('|', ' '))
                + "|" + record.ts;
        gift.num = upgraded && record.collectibleNumber > 0 && record.collectibleNumber < Integer.MAX_VALUE
                ? (int) record.collectibleNumber : index + 1;
        gift.stars = type.price;
        gift.sticker = catalogDocument(type);
        gift.limited = false;
        gift.attributes = new ArrayList<>();
        if (upgraded) {
            gift.attributes.add(backdropAttribute(backdropByKey(backdropKey)));
        }
        final TL_stars.TL_savedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.gift = gift;
        saved.saved_id = gift.id;
        saved.date = (int) Math.max(0L, record.ts / 1000L);
        // Nocta: native gift cards expect the sender and the collectible backdrop,
        // otherwise they draw just a bare picture.
        saved.name_hidden = false;
        long senderId = record.from;
        if (senderId <= 0) {
            try {
                senderId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            } catch (Throwable ignore) {
                senderId = 0;
            }
        }
        if (senderId > 0) {
            final TLRPC.TL_peerUser from = new TLRPC.TL_peerUser();
            from.user_id = senderId;
            saved.from_id = from;
            saved.flags |= 2;
            if (senderId == record.from) {
                ensureSenderLoaded(record);
            } else {
                final String selfName = (record.fromName == null || record.fromName.isEmpty())
                        ? currentUserName() : record.fromName;
                final String selfUsername = (record.fromUsername == null || record.fromUsername.isEmpty())
                        ? currentUserUsername() : record.fromUsername;
                ensureSenderLoaded(senderId, selfName, selfUsername);
            }
        }
        return saved;
    }

    private static final Set<Long> requestedSenders = new HashSet<>();

    /** Makes sure the sender is in Telegram's user cache so the native card can show the avatar and name. */
    public static void ensureSenderLoaded(GiftRecord record) {
        if (record == null) {
            return;
        }
        ensureSenderLoaded(record.from, record.fromName, record.fromUsername);
    }

    public static void ensureSenderLoaded(long userId) {
        ensureSenderLoaded(userId, null, null);
    }

    public static String currentUserName() {
        try {
            final TLRPC.User self = UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();
            return self == null ? "" : UserObject.getUserName(self);
        } catch (Throwable ignore) {
            return "";
        }
    }

    public static String currentUserUsername() {
        try {
            final TLRPC.User self = UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();
            return self == null || self.username == null ? "" : self.username.trim();
        } catch (Throwable ignore) {
            return "";
        }
    }

    /** Human-readable sender: saved name, then Telegram user cache, then @username, never a bare numeric ID when a name is known. */
    public static String senderName(GiftRecord record) {
        if (record == null) {
            return "Nocta";
        }
        String name = record.fromName == null ? "" : record.fromName.trim();
        long id = record.from;
        try {
            final int account = UserConfig.selectedAccount;
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            if (id <= 0) {
                id = selfId;
            }
            if (name.isEmpty() && id > 0) {
                final TLRPC.User user = MessagesController.getInstance(account).getUser(id);
                if (user != null) {
                    name = UserObject.getUserName(user);
                }
                if ((name == null || name.isEmpty() || name.equals("ID " + id)) && id == selfId) {
                    name = currentUserName();
                }
            }
        } catch (Throwable ignore) {
        }
        if ((name == null || name.isEmpty() || name.equals("ID " + id))
                && record.fromUsername != null && !record.fromUsername.trim().isEmpty()) {
            name = "@" + record.fromUsername.trim();
        }
        if (name == null || name.isEmpty()) {
            name = id > 0 ? "ID " + id : "Nocta";
        }
        return name;
    }

    public static void ensureSenderLoaded(long userId, String name, String username) {
        if (userId <= 0) {
            return;
        }
        try {
            final int account = UserConfig.selectedAccount;
            final MessagesController controller = MessagesController.getInstance(account);
            final String cleanName = name == null ? "" : name.trim();
            final String cleanUsername = username == null ? "" : username.trim();
            TLRPC.User user = controller.getUser(userId);
            if (user == null) {
                final TLRPC.User self = UserConfig.getInstance(account).getCurrentUser();
                if (self != null && self.id == userId) {
                    user = self;
                } else {
                    final TLRPC.User stub = new TLRPC.TL_user();
                    stub.id = userId;
                    if (!cleanName.isEmpty()) {
                        stub.first_name = cleanName;
                    } else if (!cleanUsername.isEmpty()) {
                        stub.first_name = "@" + cleanUsername;
                    } else {
                        stub.first_name = "ID " + userId;
                    }
                    if (!cleanUsername.isEmpty()) {
                        stub.username = cleanUsername;
                    }
                    user = stub;
                }
                final ArrayList<TLRPC.User> list = new ArrayList<>();
                list.add(user);
                controller.putUsers(list, true);
            } else {
                boolean changed = false;
                final String stubName = "ID " + userId;
                if (user.first_name != null && user.first_name.equals(stubName)
                        && (!cleanName.isEmpty() || !cleanUsername.isEmpty())) {
                    user.first_name = !cleanName.isEmpty() ? cleanName : "@" + cleanUsername;
                    user.last_name = "";
                    changed = true;
                } else if ((user.first_name == null || user.first_name.isEmpty())
                        && !cleanName.isEmpty()) {
                    user.first_name = cleanName;
                    changed = true;
                }
                if ((user.username == null || user.username.isEmpty()) && !cleanUsername.isEmpty()) {
                    user.username = cleanUsername;
                    changed = true;
                }
                if (changed) {
                    final ArrayList<TLRPC.User> updated = new ArrayList<>();
                    updated.add(user);
                    controller.putUsers(updated, true);
                }
            }
            if (!cleanUsername.isEmpty() && user.access_hash == 0) {
                synchronized (requestedSenders) {
                    if (!requestedSenders.add(userId)) {
                        return;
                    }
                    if (requestedSenders.size() > 256) {
                        requestedSenders.clear();
                        requestedSenders.add(userId);
                    }
                }
                final String query = cleanUsername.startsWith("@") ? cleanUsername.substring(1) : cleanUsername;
                final TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
                req.username = query;
                ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
                    try {
                        if (res instanceof TLRPC.TL_contacts_resolvedPeer) {
                            final TLRPC.TL_contacts_resolvedPeer peer = (TLRPC.TL_contacts_resolvedPeer) res;
                            if (peer.users != null && !peer.users.isEmpty()) {
                                controller.putUsers(peer.users, false);
                            }
                        }
                    } catch (Throwable ignore) {
                    }
                });
            }
        } catch (Throwable ignore) {
        }
    }

    public static int remoteTotalGifts() {
        return remote().totalGifts;
    }

    public static int remotePremiumCount() {
        return remote().premium.size();
    }

    public static String remoteError() {
        return ExteraConfig.getNoctaGiftsRemoteError();
    }

    public static void refreshRemote() {
        refreshRemote(false);
    }

    public static void refreshRemote(boolean force) {
        NoctaTheme.log("refreshRemote force=" + force + " lite=" + NoctaTheme.isLite()
                + " stars=" + stars() + " owned=" + ownedRecords().size());
        final long now = System.currentTimeMillis();
        if (!force && now - ExteraConfig.getNoctaGiftsRemoteAt() < NoctaTheme.giftsRefreshMs()) {
            return;
        }
        ExteraConfig.setNoctaGiftsRemoteAt(now);
        Utilities.globalQueue.postRunnable(new Runnable() {
            @Override
            public void run() {
                try {
                    flushPending();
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
                        ExteraConfig.setNoctaGiftsRemoteError("all mirrors failed");
                        FileLog.d("Nocta gifts: all mirrors failed");
                        return;
                    }
                    String best = null;
                    long bestUpdated = -1;
                    int bestCount = -1;
                    for (int a = 0; a < bodies.size(); a++) {
                        final String text = bodies.get(a);
                        final RemoteData candidate = parseRemote(text);
                        final int count = candidate.totalGifts + candidate.premium.size();
                        if (best == null || candidate.updated > bestUpdated
                                || (candidate.updated == bestUpdated && count > bestCount)) {
                            best = text;
                            bestUpdated = candidate.updated;
                            bestCount = count;
                        }
                    }
                    ExteraConfig.setNoctaGiftsRemoteError("");
                    ExteraConfig.setNoctaRemoteGifts(best);
                    cacheKey = null;
                    cacheData = null;
                    FileLog.d("Nocta gifts: remote loaded, updated=" + bestUpdated + ", items=" + bestCount);
                    try {
                        NoctaGiftMessages.syncRemote();
                    } catch (Throwable ignore) {
                    }
                    notifyChanged();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
    }

    private static String withCacheBuster(String url) {
        final String suffix = "_=" + System.currentTimeMillis();
        return url + (url.indexOf('?') >= 0 ? "&" : "?") + suffix;
    }

    public static String publishPremium(String token, long userId, boolean enabled) {
        final String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            return "no token";
        }
        if (userId <= 0) {
            return "bad user";
        }
        for (int attempt = 0; attempt < 4; attempt++) {
            final RemoteFile file = fetchRemoteFile(clean);
            if (file == null) {
                return "network";
            }
            try {
                final JSONObject root = file.root;
                final JSONArray old = root.optJSONArray("premium");
                final JSONArray next = new JSONArray();
                final Set<Long> seen = new HashSet<>();
                if (old != null) {
                    for (int a = 0; a < old.length(); a++) {
                        final long id = old.optLong(a, 0);
                        if (id > 0 && id != userId && seen.add(id)) {
                            next.put(id);
                        }
                    }
                }
                if (enabled && seen.add(userId)) {
                    next.put(userId);
                }
                root.put("premium", next);
                root.put("updated", System.currentTimeMillis());
                if (!root.has("owners")) {
                    root.put("owners", new JSONObject());
                }
                if (!root.has("stars")) {
                    root.put("stars", new JSONObject());
                }
                final String error = putRoot(clean, root, file.sha);
                if (error == null) {
                    return null;
                }
                if (!error.equals("http 409") && !error.equals("http 422")) {
                    return error;
                }
                Thread.sleep(300L * (attempt + 1));
            } catch (Throwable e) {
                FileLog.e(e);
                return "json";
            }
        }
        return "http 409";
    }

    public static String publishStars(String token, long userId, long amount) {
        final String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            return "no token";
        }
        if (userId <= 0) {
            return "bad user";
        }
        for (int attempt = 0; attempt < 4; attempt++) {
            final RemoteFile file = fetchRemoteFile(clean);
            if (file == null) {
                return "network";
            }
            try {
                final JSONObject root = file.root;
                JSONObject stars = root.optJSONObject("stars");
                if (stars == null) {
                    stars = new JSONObject();
                    root.put("stars", stars);
                }
                stars.put(String.valueOf(userId), Math.max(0L, amount));
                root.put("stars", stars);
                root.put("updated", System.currentTimeMillis());
                if (!root.has("premium")) {
                    root.put("premium", new JSONArray());
                }
                if (!root.has("owners")) {
                    root.put("owners", new JSONObject());
                }
                final String error = putRoot(clean, root, file.sha);
                if (error == null) {
                    return null;
                }
                if (!error.equals("http 409") && !error.equals("http 422")) {
                    return error;
                }
                Thread.sleep(300L * (attempt + 1));
            } catch (Throwable e) {
                FileLog.e(e);
                return "json";
            }
        }
        return "http 409";
    }

    public static String sendGiftDirect(String token, GiftRecord record, long fromId, long toId) {
        final String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            return "no token";
        }
        if (record == null || byKind(record.kind) == null) {
            return "bad gift";
        }
        if (toId <= 0) {
            return "bad user";
        }
        for (int attempt = 0; attempt < 4; attempt++) {
            final RemoteFile file = fetchRemoteFile(clean);
            if (file == null) {
                return "network";
            }
            try {
                final JSONObject root = file.root;
                JSONObject owners = root.optJSONObject("owners");
                if (owners == null) {
                    owners = new JSONObject();
                    root.put("owners", owners);
                }
                final String key = String.valueOf(toId);
                JSONArray list = owners.optJSONArray(key);
                if (list == null) {
                    list = new JSONArray();
                    owners.put(key, list);
                }
                GiftRecord outgoing = record;
                if (record.from <= 0 && fromId > 0) {
                    outgoing = record.withSender(fromId, record.fromName, record.fromUsername);
                }
                final JSONArray mergedList = mergeRecordArray(list, outgoing);
                while (mergedList.length() > MAX_GIFTS_PER_USER) {
                    mergedList.remove(0);
                }
                owners.put(key, mergedList);
                root.put("owners", owners);
                root.put("updated", System.currentTimeMillis());
                if (!root.has("premium")) {
                    root.put("premium", new JSONArray());
                }
                if (!root.has("stars")) {
                    root.put("stars", new JSONObject());
                }
                final String error = putRoot(clean, root, file.sha);
                if (error == null) {
                    return null;
                }
                if (!error.equals("http 409") && !error.equals("http 422")) {
                    return error;
                }
                Thread.sleep(300L * (attempt + 1));
            } catch (Throwable e) {
                FileLog.e(e);
                return "json";
            }
        }
        return "http 409";
    }

    private static volatile boolean senderBackfillRunning;

    /** Adds the owner's name and username to old shared records that were saved without sender info. */
    public static void backfillSenderIdentity() {
        if (senderBackfillRunning) {
            return;
        }
        final int account = UserConfig.selectedAccount;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId <= 0) {
            return;
        }
        final String token = ExteraConfig.getVipGithubToken();
        if (token == null || token.trim().isEmpty() || !NoctaRanks.isAdmin(selfId)) {
            return;
        }
        TLRPC.User selfUser = MessagesController.getInstance(account).getUser(selfId);
        if (selfUser == null) {
            selfUser = UserConfig.getInstance(account).getCurrentUser();
        }
        if (selfUser == null) {
            return;
        }
        final String selfName = UserObject.getUserName(selfUser);
        final String selfUsername = selfUser.username == null ? "" : selfUser.username.trim();
        if ((selfName == null || selfName.trim().isEmpty()) && selfUsername.isEmpty()) {
            return;
        }
        senderBackfillRunning = true;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final String clean = token.trim();
                final RemoteFile file = fetchRemoteFile(clean);
                if (file == null) {
                    return;
                }
                final JSONObject owners = file.root.optJSONObject("owners");
                if (owners == null) {
                    return;
                }
                boolean changed = false;
                final Iterator<String> keys = owners.keys();
                while (keys.hasNext()) {
                    final String key = keys.next();
                    final JSONArray list = owners.optJSONArray(key);
                    if (list == null) {
                        continue;
                    }
                    for (int a = 0; a < list.length(); a++) {
                        final JSONObject obj = list.optJSONObject(a);
                        if (obj == null || obj.optLong("from", 0) != selfId) {
                            continue;
                        }
                        if (selfName != null && !selfName.trim().isEmpty() && obj.optString("fromName", "").isEmpty()) {
                            obj.put("fromName", selfName.trim());
                            changed = true;
                        }
                        if (!selfUsername.isEmpty() && obj.optString("fromUsername", "").isEmpty()) {
                            obj.put("fromUsername", selfUsername);
                            changed = true;
                        }
                    }
                }
                if (changed) {
                    file.root.put("updated", System.currentTimeMillis());
                    final String error = putRoot(clean, file.root, file.sha);
                    FileLog.d("Nocta gifts: sender backfill " + (error == null ? "ok" : error));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                senderBackfillRunning = false;
            }
        });
    }

    public interface SendCallback {
        void onDone(String error);
    }

    private static JSONArray readPending() {
        try {
            final String raw = ApplicationLoader.applicationContext
                    .getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE)
                    .getString(PENDING_KEY, "[]");
            if (raw == null || raw.trim().isEmpty()) {
                return new JSONArray();
            }
            return new JSONArray(raw);
        } catch (Throwable e) {
            return new JSONArray();
        }
    }

    private static void writePending(JSONArray items) {
        try {
            ApplicationLoader.applicationContext
                    .getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(PENDING_KEY, items == null ? "[]" : items.toString())
                    .apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Remembers a gift that has not reached the relay yet, so a network blip cannot lose it. */
    private static void enqueuePending(long toId, GiftRecord record) {
        if (toId <= 0 || record == null) {
            return;
        }
        synchronized (PENDING_LOCK) {
            try {
                final JSONArray old = readPending();
                final JSONArray next = new JSONArray();
                for (int a = 0; a < old.length(); a++) {
                    final JSONObject item = old.optJSONObject(a);
                    if (item == null) {
                        continue;
                    }
                    final JSONObject gift = item.optJSONObject("gift");
                    if (item.optLong("to", 0) == toId && gift != null
                            && gift.optLong("ts", 0) == record.ts
                            && record.kind.equals(gift.optString("kind", ""))) {
                        continue;
                    }
                    next.put(item);
                }
                final JSONObject item = new JSONObject();
                item.put("to", toId);
                item.put("gift", record.toJson());
                next.put(item);
                JSONArray trimmed = next;
                if (next.length() > 50) {
                    trimmed = new JSONArray();
                    for (int a = next.length() - 50; a < next.length(); a++) {
                        trimmed.put(next.get(a));
                    }
                }
                writePending(trimmed);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    private static void removePending(long toId, long ts, String kind) {
        synchronized (PENDING_LOCK) {
            try {
                final JSONArray old = readPending();
                final JSONArray next = new JSONArray();
                for (int a = 0; a < old.length(); a++) {
                    final JSONObject item = old.optJSONObject(a);
                    if (item == null) {
                        continue;
                    }
                    final JSONObject gift = item.optJSONObject("gift");
                    final boolean same = item.optLong("to", 0) == toId && gift != null
                            && gift.optLong("ts", 0) == ts
                            && (kind == null || kind.equals(gift.optString("kind", "")));
                    if (!same) {
                        next.put(item);
                    }
                }
                writePending(next);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    public static int pendingCount() {
        synchronized (PENDING_LOCK) {
            return readPending().length();
        }
    }

    /** Re-posts gifts saved while the relay or the network was unavailable. */
    public static void flushPending() {
        if (pendingFlushing) {
            return;
        }
        pendingFlushing = true;
        Utilities.globalQueue.postRunnable(new Runnable() {
            @Override
            public void run() {
                try {
                    final JSONArray items = readPending();
                    if (items.length() == 0) {
                        return;
                    }
                    final JSONArray keep = new JSONArray();
                    final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
                    final String token = ExteraConfig.getVipGithubToken();
                    for (int a = 0; a < items.length(); a++) {
                        final JSONObject item = items.optJSONObject(a);
                        if (item == null) {
                            continue;
                        }
                        final long toId = item.optLong("to", 0);
                        final GiftRecord record = GiftRecord.fromJson(item.optJSONObject("gift"));
                        if (toId <= 0 || record == null) {
                            continue;
                        }
                        final long fromId = record.from > 0 ? record.from : selfId;
                        String error = NoctaProxy.sendGift(fromId, toId, record.toJson());
                        if (error != null && NoctaRanks.isAdmin(selfId)
                                && token != null && !token.trim().isEmpty()) {
                            error = sendGiftDirect(token.trim(), record, fromId, toId);
                        }
                        if (error == null) {
                            FileLog.d("Nocta pending gift delivered to " + toId);
                        } else {
                            keep.put(item);
                            FileLog.d("Nocta pending gift still waiting: " + error);
                        }
                    }
                    writePending(keep);
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    pendingFlushing = false;
                }
            }
        });
    }

    /**
     * Sends a synthetic gift without touching Telegram's real gift API:
     * it is stored locally as a chat service message, mirrored into the
     * shared gift file through the relay, and silently ignored by non-Nocta
     * clients because no real message is created on the server.
     */
    public static void sendSyntheticGift(final int account, final GiftRecord record, final long toId, final SendCallback callback) {
        if (record == null || byKind(record.kind) == null) {
            if (callback != null) callback.onDone("bad gift");
            return;
        }
        if (toId <= 0) {
            if (callback != null) callback.onDone("bad user");
            return;
        }
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId <= 0) {
            if (callback != null) callback.onDone("no account");
            return;
        }
        TLRPC.User selfUser = MessagesController.getInstance(account).getUser(selfId);
        if (selfUser == null) {
            selfUser = UserConfig.getInstance(account).getCurrentUser();
        }
        final String selfName = selfUser == null ? "" : UserObject.getUserName(selfUser);
        final String selfUsername = selfUser == null || selfUser.username == null ? "" : selfUser.username;
        final GiftRecord outgoing = new GiftRecord(
                record.kind,
                resolveBackdropKey(record.kind, record.backdrop),
                resolvePatternKey(record.kind, record.pattern),
                resolveModelKey(record.kind, record.model),
                attrByKey(record.attr).key,
                selfId,
                System.currentTimeMillis(),
                selfName,
                selfUsername,
                record.level,
                record.traits,
                record.isUpgraded,
                record.collectibleNumber
        );
        NoctaGiftMessages.add(toId, outgoing, true);
        applyRemoteRecord(toId, outgoing);
        enqueuePending(toId, outgoing);
        notifyChanged();
        Utilities.globalQueue.postRunnable(new Runnable() {
            @Override
            public void run() {
                String error = NoctaProxy.sendGift(selfId, toId, outgoing.toJson());
                if (error != null) {
                    final String token = ExteraConfig.getVipGithubToken();
                    if (token != null && !token.trim().isEmpty() && NoctaRanks.isAdmin(selfId)) {
                        error = sendGiftDirect(token.trim(), outgoing, selfId, toId);
                    }
                }
                if (error == null) {
                    removePending(toId, outgoing.ts, outgoing.kind);
                }
                final String result = error;
                if (callback != null) {
                    AndroidUtilities.runOnUIThread(new Runnable() {
                        @Override
                        public void run() {
                            callback.onDone(result);
                        }
                    });
                }
            }
        });
    }

    private static RemoteFile fetchRemoteFile(String token) {
        try {
            final String raw = readConnection(API_BASE + FILE_NAME + "?ref=main&_=" + System.currentTimeMillis(), token, 15000, 20000);
            if (raw == null) {
                return null;
            }
            final JSONObject response = new JSONObject(raw);
            final RemoteFile file = new RemoteFile();
            file.sha = response.optString("sha", null);
            String decoded = "";
            final String content = response.optString("content", "");
            if (content != null && !content.isEmpty()) {
                final byte[] bytes = Base64.decode(content.replace("\n", "").replace("\r", ""), Base64.DEFAULT);
                decoded = new String(bytes, "UTF-8");
            }
            if (decoded.trim().isEmpty()) {
                file.root = new JSONObject();
                file.root.put("updated", 0);
                file.root.put("premium", new JSONArray());
                file.root.put("owners", new JSONObject());
                file.root.put("stars", new JSONObject());
            } else {
                file.root = new JSONObject(decoded);
            }
            return file;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String putRoot(String token, JSONObject root, String sha) {
        try {
            final String json = root.toString(2);
            final JSONObject body = new JSONObject();
            body.put("message", "nocta: gifts");
            body.put("branch", "main");
            body.put("content", base64(json));
            if (sha != null && !sha.isEmpty()) {
                body.put("sha", sha);
            }
            final int code = httpPut(API_BASE + FILE_NAME, token, body.toString());
            if (code >= 200 && code < 300) {
                for (int a = 0; a < PURGES.length; a++) {
                    httpGet(PURGES[a]);
                }
                ExteraConfig.setNoctaRemoteGifts(json);
                cacheKey = null;
                cacheData = null;
                notifyChanged();
                NoctaProxy.pingUpdated("gifts");
                return null;
            }
            return "http " + code;
        } catch (Throwable e) {
            FileLog.e(e);
            return "json";
        }
    }

    public static void notifyMarksChanged() {
        notifyChanged();
    }

    public static void notifyGiftMessagesChanged() {
        notifyChanged();
    }

    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                try {
                    final int account = UserConfig.selectedAccount;
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                    NotificationCenter.getInstance(account)
                            .postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                    MessagesController.getInstance(account).updatePremium(UserConfig.getInstance(account).isPremium());
                    NotificationCenter.getInstance(account)
                            .postNotificationName(NotificationCenter.currentUserPremiumStatusChanged);
                    NotificationCenter.getGlobalInstance()
                            .postNotificationName(NotificationCenter.premiumStatusChangedGlobal);
                    for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                        try {
                            if (UserConfig.getInstance(a).isClientActivated()) {
                                StarsController.getInstance(a).updateBalance(
                                        TL_stars.StarsAmount.ofStars(ExteraConfig.getNoctaStars()));
                            }
                        } catch (Throwable ignore) {
                        }
                    }
                    NotificationCenter.getInstance(account)
                            .postNotificationName(NotificationCenter.starBalanceUpdated);
                } catch (Throwable ignore) {
                }
            }
        });
    }

    private static String httpGet(String url) {
        return readConnection(url, null, 6000, 8000);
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
        return Base64.encodeToString(text.getBytes(), Base64.NO_WRAP);
    }
}
