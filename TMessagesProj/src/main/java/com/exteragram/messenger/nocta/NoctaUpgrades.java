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
import java.util.List;
import java.util.Random;

/**
 * Telegram-style upgrades for Nocta NFT gifts backed by the real Star Gift
 * assets bundled in assets/nocta/gifts.
 *
 * <p>Every drop is a real model, pattern or official backdrop of the gift with
 * its real rarity percentage from the manifest. A spin costs Nocta Stars, the
 * dropped trait is written into the gift record and published through the
 * mini proxy so other Nocta users see the upgraded collectible.</p>
 */
public final class NoctaUpgrades {

    public static final int COMMON = 0;
    public static final int RARE = 1;
    public static final int EPIC = 2;
    public static final int LEGENDARY = 3;
    public static final int MYTHIC = 4;

    public static final String[] RARITY = {"Common", "Rare", "Epic", "Legendary", "Mythic"};
    public static final String[] RARITY_RU = {"Обычный", "Редкий", "Эпический", "Легендарный", "Мифический"};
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
        /** Real rarity percentage from the Telegram catalog manifest. */
        public final float chance;

        Drop(String type, String key, String name, int rarity, float chance) {
            this.type = type;
            this.key = key;
            this.name = name == null ? "" : name;
            this.rarity = Math.max(COMMON, Math.min(MYTHIC, rarity));
            this.chance = Math.max(0f, chance);
        }

        public float weight() {
            return (float) Math.sqrt(Math.max(0.05f, chance));
        }

        public String token() {
            return type + ":" + key + ":" + rarity;
        }

        public String typeName() {
            if (TYPE_MODEL.equals(type)) {
                return "Модель";
            }
            if (TYPE_PATTERN.equals(type)) {
                return "Узор";
            }
            if (TYPE_BACKDROP.equals(type)) {
                return "Фон";
            }
            return "Атрибут";
        }

        public String rarityName() {
            return RARITY_RU[rarity];
        }

        public String chanceLabel() {
            return NoctaGiftAssets.percent(chance);
        }

        public int color() {
            return RARITY_COLOR[rarity];
        }
    }

    private NoctaUpgrades() {
    }

    public static int tierForChance(float chance) {
        if (chance <= 0.2f) {
            return MYTHIC;
        }
        if (chance <= 0.5f) {
            return LEGENDARY;
        }
        if (chance <= 1.5f) {
            return EPIC;
        }
        if (chance <= 3.0f) {
            return RARE;
        }
        return COMMON;
    }

    /**
     * The real upgrade pool of one gift: its bundled models, patterns and the
     * official backdrops assigned to this gift, each with its real rarity.
     */
    public static List<Drop> drops(String kind) {
        final ArrayList<Drop> list = new ArrayList<>();
        if (kind == null || NoctaGifts.byKind(kind) == null) {
            return list;
        }
        final NoctaGiftAssets.Gift gift = NoctaGiftAssets.gift(kind);
        if (gift != null) {
            for (int a = 0; a < gift.models.size(); a++) {
                final NoctaGiftAssets.Model model = gift.models.get(a);
                list.add(new Drop(TYPE_MODEL, model.key, model.name, tierForChance(model.rarity), model.rarity));
            }
            for (int a = 0; a < gift.patterns.size(); a++) {
                final NoctaGiftAssets.Pattern pattern = gift.patterns.get(a);
                list.add(new Drop(TYPE_PATTERN, pattern.key, pattern.name, tierForChance(pattern.rarity), pattern.rarity));
            }
            for (int a = 0; a < gift.backdrops.size(); a++) {
                final NoctaGiftAssets.BackdropEntry entry = gift.backdrops.get(a);
                list.add(new Drop(TYPE_BACKDROP, entry.backdrop.key, entry.backdrop.name,
                        tierForChance(entry.rarity), entry.rarity));
            }
        }
        if (list.isEmpty()) {
            // Fallback for old data if the bundled manifest could not be read.
            final NoctaGifts.Trait[] models = NoctaGifts.MODELS;
            for (int a = 0; a < models.length; a++) {
                list.add(new Drop(TYPE_MODEL, models[a].key, models[a].name, a == 0 ? COMMON : RARE, 2f));
            }
            final NoctaGifts.Pattern[] patterns = NoctaGifts.PATTERNS;
            for (int a = 1; a < patterns.length; a++) {
                list.add(new Drop(TYPE_PATTERN, patterns[a].key, patterns[a].name, RARE, 1f));
            }
            final NoctaGifts.Backdrop[] backdrops = NoctaGifts.BACKDROPS;
            for (int a = 0; a < backdrops.length; a++) {
                list.add(new Drop(TYPE_BACKDROP, backdrops[a].key, backdrops[a].name, a == 0 ? COMMON : RARE, 1.5f));
            }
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

    /** Weighted roulette spin over the real attributes of this gift. */
    public static Drop spin(String kind, int level) {
        final List<Drop> all = drops(kind);
        if (all.isEmpty()) {
            return null;
        }
        float total = 0f;
        for (int a = 0; a < all.size(); a++) {
            total += all.get(a).weight();
        }
        if (total <= 0f) {
            return all.get(0);
        }
        final Random random = new Random();
        float roll = random.nextFloat() * total;
        Drop picked = all.get(all.size() - 1);
        for (int a = 0; a < all.size(); a++) {
            final Drop drop = all.get(a);
            roll -= drop.weight();
            if (roll <= 0f) {
                picked = drop;
                break;
            }
        }
        log("spin " + kind + " level=" + level + " -> " + picked.type + ":" + picked.key
                + " (" + picked.rarityName() + " " + picked.chanceLabel() + ")");
        return picked;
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

    private static Drop withKindChance(String kind, Drop drop) {
        if (drop == null) {
            return null;
        }
        if (TYPE_MODEL.equals(drop.type)) {
            final NoctaGiftAssets.Model model = NoctaGiftAssets.resolveModel(kind, drop.key);
            if (model != null) {
                return new Drop(drop.type, model.key, model.name, tierForChance(model.rarity), model.rarity);
            }
        } else if (TYPE_PATTERN.equals(drop.type)) {
            final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(kind, drop.key);
            if (pattern != null) {
                return new Drop(drop.type, pattern.key, pattern.name, tierForChance(pattern.rarity), pattern.rarity);
            }
        } else if (TYPE_BACKDROP.equals(drop.type)) {
            final NoctaGiftAssets.BackdropEntry entry = NoctaGiftAssets.resolveBackdrop(kind, drop.key);
            if (entry != null && entry.backdrop != null) {
                return new Drop(drop.type, entry.backdrop.key, entry.backdrop.name,
                        tierForChance(entry.rarity), entry.rarity);
            }
        }
        return drop;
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
            final Drop drop = withKindChance(record.kind, resolve(parts[0], parts[1], rarity));
            if (drop != null) {
                list.add(drop);
            }
        }
        return list;
    }

    public static Drop resolve(String type, String key, int rarity) {
        if (TYPE_MODEL.equals(type)) {
            final NoctaGiftAssets.Model model = NoctaGiftAssets.findModel(key);
            if (model != null) {
                return new Drop(type, model.key, model.name, tierForChance(model.rarity), model.rarity);
            }
            final NoctaGifts.Trait trait = NoctaGifts.modelByKey(key);
            return new Drop(type, trait.key, trait.name, rarity, 1f);
        }
        if (TYPE_PATTERN.equals(type)) {
            final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.findPattern(key);
            if (pattern != null) {
                return new Drop(type, pattern.key, pattern.name, tierForChance(pattern.rarity), pattern.rarity);
            }
            final NoctaGifts.Pattern patternLegacy = NoctaGifts.patternByKey(key);
            return new Drop(type, patternLegacy.key, patternLegacy.name, rarity, 1f);
        }
        if (TYPE_BACKDROP.equals(type)) {
            final NoctaGiftAssets.Backdrop backdrop = NoctaGiftAssets.findBackdrop(key);
            if (backdrop != null) {
                return new Drop(type, backdrop.key, backdrop.name, rarity, 1f);
            }
            final NoctaGifts.Backdrop backdropLegacy = NoctaGifts.backdropByKey(key);
            return new Drop(type, backdropLegacy.key, backdropLegacy.name, rarity, 1f);
        }
        if (TYPE_ATTR.equals(type)) {
            final NoctaGifts.Trait trait = NoctaGifts.attrByKey(key);
            return new Drop(type, trait.key, trait.name, rarity, 1f);
        }
        return null;
    }

    public static int bestRarity(NoctaGifts.GiftRecord record) {
        int best = COMMON;
        if (record == null) {
            return best;
        }
        final NoctaGiftAssets.Model model = NoctaGiftAssets.resolveModel(record.kind, record.model);
        if (model != null) {
            best = Math.max(best, tierForChance(model.rarity));
        }
        final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(record.kind, record.pattern);
        if (pattern != null) {
            best = Math.max(best, tierForChance(pattern.rarity));
        }
        final float backdropRarity = NoctaGiftAssets.backdropRarity(record.kind, record.backdrop);
        best = Math.max(best, tierForChance(backdropRarity));
        final List<Drop> list = parseTraits(record);
        for (int a = 0; a < list.size(); a++) {
            best = Math.max(best, list.get(a).rarity);
        }
        return best;
    }

    public static String rarityLabel(NoctaGifts.GiftRecord record) {
        return RARITY_RU[bestRarity(record)];
    }

    /** Human readable trait card used by the upgrade dialog and the logs. */
    public static String summary(NoctaGifts.GiftRecord record) {
        if (record == null) {
            return "";
        }
        final NoctaGiftAssets.Model model = NoctaGiftAssets.resolveModel(record.kind, record.model);
        final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(record.kind, record.pattern);
        final NoctaGiftAssets.BackdropEntry backdrop = NoctaGiftAssets.resolveBackdrop(record.kind, record.backdrop);
        final StringBuilder builder = new StringBuilder();
        builder.append("Модель: ").append(NoctaGifts.modelName(record.model));
        if (model != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(model.rarity));
        }
        builder.append("\nУзор: ").append(NoctaGifts.patternName(record.pattern));
        if (pattern != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(pattern.rarity));
        }
        builder.append("\nФон: ").append(NoctaGifts.backdropName(record.backdrop));
        if (backdrop != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(backdrop.rarity));
        }
        builder.append("\nАтрибут: ").append(NoctaGifts.attrName(record.attr));
        builder.append("\nУровень: ").append(record.level);
        final List<Drop> drops = parseTraits(record);
        if (!drops.isEmpty()) {
            builder.append("\n\nВыпавшие улучшения:");
            for (int a = 0; a < drops.size(); a++) {
                final Drop drop = drops.get(a);
                builder.append("\n• ").append(drop.typeName()).append(": ").append(drop.name)
                        .append(" (").append(drop.rarityName()).append(", ").append(drop.chanceLabel()).append(")");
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
