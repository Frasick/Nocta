/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Telegram-style upgrades for Nocta NFT gifts.
 *
 * <p>Every gift kind has its own upgrade set: its own models, patterns,
 * backdrops and attributes, each with a rarity. A spin costs Nocta Stars, the
 * dropped trait is written into the gift record (so it survives restarts) and
 * published to the shared nocta_gifts.json through the mini proxy, which is why
 * only Nocta users ever see it.</p>
 */
public final class NoctaUpgrades {

    public static final int COMMON = 0;
    public static final int RARE = 1;
    public static final int EPIC = 2;
    public static final int LEGENDARY = 3;
    public static final int MYTHIC = 4;

    public static final String[] RARITY = {"Common", "Rare", "Epic", "Legendary", "Mythic"};
    public static final int[] RARITY_COLOR = {
            0xFF9AA4B2, 0xFF4FA3FF, 0xFFB86BFF, 0xFFF1C453, 0xFFFF4D6D
    };
    public static final int[] RARITY_WEIGHT = {60, 24, 11, 4, 1};

    public static final String TYPE_MODEL = "model";
    public static final String TYPE_PATTERN = "pattern";
    public static final String TYPE_BACKDROP = "backdrop";
    public static final String TYPE_ATTR = "attr";

    public static final class Drop {
        public final String type;
        public final String key;
        public final String name;
        public final int rarity;

        Drop(String type, String key, String name, int rarity) {
            this.type = type;
            this.key = key;
            this.name = name;
            this.rarity = rarity;
        }

        public int weight() {
            return RARITY_WEIGHT[Math.max(0, Math.min(RARITY_WEIGHT.length - 1, rarity))];
        }

        public String token() {
            return type + ":" + key + ":" + rarity;
        }

        public String typeName() {
            if (TYPE_MODEL.equals(type)) {
                return "Model";
            }
            if (TYPE_PATTERN.equals(type)) {
                return "Pattern";
            }
            if (TYPE_BACKDROP.equals(type)) {
                return "Backdrop";
            }
            return "Attribute";
        }
    }

    private NoctaUpgrades() {
    }

    /**
     * The upgrade set of one gift. The subsets are derived from the gift kind,
     * so two different gifts never share the exact same set of drops.
     */
    public static List<Drop> drops(String kind) {
        final ArrayList<Drop> list = new ArrayList<>();
        if (kind == null || NoctaGifts.byKind(kind) == null) {
            return list;
        }
        final Random random = new Random(kind.hashCode() * 2654435761L + 17L);

        final NoctaGifts.Trait[] models = NoctaGifts.MODELS;
        list.add(new Drop(TYPE_MODEL, models[0].key, models[0].name, COMMON));
        final ArrayList<Integer> modelPool = new ArrayList<>();
        for (int a = 1; a < models.length; a++) {
            modelPool.add(a);
        }
        Collections.shuffle(modelPool, random);
        for (int a = 0; a < 3 && a < modelPool.size(); a++) {
            final int index = modelPool.get(a);
            final int rarity = a == 0 ? RARE : (a == 1 ? EPIC : LEGENDARY);
            list.add(new Drop(TYPE_MODEL, models[index].key, models[index].name, rarity));
        }

        final NoctaGifts.Pattern[] patterns = NoctaGifts.PATTERNS;
        final ArrayList<Integer> patternPool = new ArrayList<>();
        for (int a = 1; a < patterns.length; a++) {
            patternPool.add(a);
        }
        Collections.shuffle(patternPool, random);
        for (int a = 0; a < 3 && a < patternPool.size(); a++) {
            final int index = patternPool.get(a);
            final int rarity = a == 0 ? RARE : (a == 1 ? EPIC : LEGENDARY);
            list.add(new Drop(TYPE_PATTERN, patterns[index].key, patterns[index].name, rarity));
        }

        final NoctaGifts.Backdrop[] backdrops = NoctaGifts.BACKDROPS;
        final ArrayList<Integer> backdropPool = new ArrayList<>();
        for (int a = 1; a < backdrops.length; a++) {
            backdropPool.add(a);
        }
        Collections.shuffle(backdropPool, random);
        for (int a = 0; a < 4 && a < backdropPool.size(); a++) {
            final int index = backdropPool.get(a);
            final int rarity = a == 0 ? RARE : (a == 1 ? EPIC : (a == 2 ? LEGENDARY : MYTHIC));
            list.add(new Drop(TYPE_BACKDROP, backdrops[index].key, backdrops[index].name, rarity));
        }

        final NoctaGifts.Trait[] attrs = NoctaGifts.ATTRS;
        final ArrayList<Integer> attrPool = new ArrayList<>();
        for (int a = 1; a < attrs.length; a++) {
            attrPool.add(a);
        }
        Collections.shuffle(attrPool, random);
        for (int a = 0; a < 2 && a < attrPool.size(); a++) {
            final int index = attrPool.get(a);
            final int rarity = a == 0 ? EPIC : MYTHIC;
            list.add(new Drop(TYPE_ATTR, attrs[index].key, attrs[index].name, rarity));
        }
        return list;
    }

    /** Stars needed for the next spin of this gift at its current level. */
    public static int cost(String kind, int level) {
        final NoctaGifts.GiftType type = NoctaGifts.byKind(kind);
        final int base = type == null ? 250 : type.price;
        return Math.max(75, (base * (Math.max(0, level) + 2)) / 3);
    }

    public static int cost(NoctaGifts.GiftRecord record) {
        return cost(record == null ? null : record.kind, record == null ? 0 : record.level);
    }

    /** Weighted roulette spin. Mythic drops only appear once the gift was upgraded. */
    public static Drop spin(String kind, int level) {
        final List<Drop> all = drops(kind);
        final ArrayList<Drop> pool = new ArrayList<>();
        int total = 0;
        for (int a = 0; a < all.size(); a++) {
            final Drop drop = all.get(a);
            if (level <= 0 && drop.rarity >= MYTHIC) {
                continue;
            }
            int weight = drop.weight();
            if (level > 0) {
                weight += Math.min(level, 4) * (drop.rarity >= EPIC ? 3 : 1);
            }
            total += weight;
            pool.add(drop);
        }
        if (pool.isEmpty() || total <= 0) {
            return null;
        }
        int roll = new Random().nextInt(total);
        for (int a = 0; a < pool.size(); a++) {
            final Drop drop = pool.get(a);
            int weight = drop.weight();
            if (level > 0) {
                weight += Math.min(level, 4) * (drop.rarity >= EPIC ? 3 : 1);
            }
            roll -= weight;
            if (roll < 0) {
                log("spin " + kind + " level=" + level + " -> " + drop.type + ":" + drop.key
                        + " (" + RARITY[drop.rarity] + ")");
                return drop;
            }
        }
        return pool.get(pool.size() - 1);
    }

    /** Applies a drop to a record and returns the upgraded copy. */
    public static NoctaGifts.GiftRecord apply(NoctaGifts.GiftRecord record, Drop drop) {
        if (record == null || drop == null) {
            return record;
        }
        String backdrop = record.backdrop;
        String pattern = record.pattern;
        String model = record.model;
        String attr = record.attr;
        if (TYPE_MODEL.equals(drop.type)) {
            model = drop.key;
        } else if (TYPE_PATTERN.equals(drop.type)) {
            pattern = drop.key;
        } else if (TYPE_BACKDROP.equals(drop.type)) {
            backdrop = drop.key;
        } else if (TYPE_ATTR.equals(drop.type)) {
            attr = drop.key;
        }
        final String traits = record.traits == null || record.traits.isEmpty()
                ? drop.token()
                : record.traits + "," + drop.token();
        return record.withUpgrade(record.level + 1, backdrop, pattern, model, attr, traits);
    }

    public static List<Drop> parseTraits(NoctaGifts.GiftRecord record) {
        final ArrayList<Drop> list = new ArrayList<>();
        if (record == null || record.traits == null || record.traits.isEmpty()) {
            return list;
        }
        final String[] tokens = record.traits.split(",");
        for (int a = 0; a < tokens.length; a++) {
            final String token = tokens[a];
            if (token == null || token.isEmpty()) {
                continue;
            }
            final String[] parts = token.split(":");
            if (parts.length < 2) {
                continue;
            }
            int rarity = COMMON;
            if (parts.length > 2) {
                try {
                    rarity = Math.max(0, Math.min(MYTHIC, Integer.parseInt(parts[2])));
                } catch (Throwable ignore) {
                }
            }
            final Drop drop = resolve(parts[0], parts[1], rarity);
            if (drop != null) {
                list.add(drop);
            }
        }
        return list;
    }

    public static Drop resolve(String type, String key, int rarity) {
        if (TYPE_MODEL.equals(type)) {
            final NoctaGifts.Trait trait = NoctaGifts.modelByKey(key);
            return new Drop(type, trait.key, trait.name, rarity);
        }
        if (TYPE_PATTERN.equals(type)) {
            final NoctaGifts.Pattern pattern = NoctaGifts.patternByKey(key);
            return new Drop(type, pattern.key, pattern.name, rarity);
        }
        if (TYPE_BACKDROP.equals(type)) {
            final NoctaGifts.Backdrop backdrop = NoctaGifts.backdropByKey(key);
            return new Drop(type, backdrop.key, backdrop.name, rarity);
        }
        if (TYPE_ATTR.equals(type)) {
            final NoctaGifts.Trait trait = NoctaGifts.attrByKey(key);
            return new Drop(type, trait.key, trait.name, rarity);
        }
        return null;
    }

    public static int bestRarity(NoctaGifts.GiftRecord record) {
        int best = COMMON;
        final List<Drop> list = parseTraits(record);
        for (int a = 0; a < list.size(); a++) {
            best = Math.max(best, list.get(a).rarity);
        }
        return best;
    }

    /** Human readable trait card used by the upgrade dialog and the logs. */
    public static String summary(NoctaGifts.GiftRecord record) {
        if (record == null) {
            return "";
        }
        final StringBuilder builder = new StringBuilder();
        builder.append("Model: ").append(NoctaGifts.modelName(record.model));
        builder.append("\nPattern: ").append(NoctaGifts.patternName(record.pattern));
        builder.append("\nBackdrop: ").append(NoctaGifts.backdropName(record.backdrop));
        builder.append("\nAttribute: ").append(NoctaGifts.attrName(record.attr));
        builder.append("\nLevel: ").append(record.level);
        final List<Drop> drops = parseTraits(record);
        if (!drops.isEmpty()) {
            builder.append("\n\nDropped upgrades:");
            for (int a = 0; a < drops.size(); a++) {
                final Drop drop = drops.get(a);
                builder.append("\n• ").append(drop.typeName()).append(": ").append(drop.name)
                        .append(" (").append(RARITY[drop.rarity]).append(")");
            }
        }
        return builder.toString();
    }

    /** Appends one line to the upgrade history kept for the exported logs. */
    public static void remember(String line) {
        try {
            final String old = ExteraConfig.getNoctaUpgradeLog();
            String next = line + "\n" + (old == null ? "" : old);
            if (next.length() > 12000) {
                next = next.substring(0, 12000);
            }
            ExteraConfig.setNoctaUpgradeLog(next);
        } catch (Throwable ignore) {
        }
        log(line);
    }

    public static void log(String message) {
        try {
            FileLog.d("Nocta upgrades: " + message);
        } catch (Throwable ignore) {
        }
    }
}
