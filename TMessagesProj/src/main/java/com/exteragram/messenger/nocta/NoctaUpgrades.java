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
 * Upgrades backed by the complete real Star Gift catalog.
 *
 * <p>Every model, pattern and backdrop is a real Telegram attribute with its
 * real rarity_permille. An already upgraded NFT is never offered another spin.</p>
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

    public static final String TYPE_MODEL = "model";
    public static final String TYPE_PATTERN = "pattern";
    public static final String TYPE_BACKDROP = "backdrop";
    public static final String TYPE_ATTR = "attr";
    public static final String TYPE_COMBO = "combo";

    public static final class Drop {
        public final String type;
        public final String key;
        public final String name;
        public final int rarity;
        /** Rarity percentage (permille / 10). */
        public final float chance;
        /** Full-combo fields; empty for single-attribute legacy drops. */
        public final String modelKey;
        public final String patternKey;
        public final String backdropKey;
        public final String attrKey;

        Drop(String type, String key, String name, int rarity, float chance) {
            this(type, key, name, rarity, chance, null, null, null, null);
        }

        Drop(String type, String key, String name, int rarity, float chance,
             String modelKey, String patternKey, String backdropKey, String attrKey) {
            this.type = type;
            this.key = key;
            this.name = name == null ? "" : name;
            this.rarity = Math.max(COMMON, Math.min(MYTHIC, rarity));
            this.chance = Math.max(0f, chance);
            this.modelKey = modelKey == null ? "" : modelKey;
            this.patternKey = patternKey == null ? "" : patternKey;
            this.backdropKey = backdropKey == null ? "" : backdropKey;
            this.attrKey = attrKey == null ? "" : attrKey;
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
            if (TYPE_COMBO.equals(type)) {
                return "Комбинация";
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

    private static Drop drop(String type, String key, String name, float chance) {
        return new Drop(type, key, name, tierForChance(chance), chance);
    }

    /** Full real upgrade pool of one gift: models, patterns and official backdrops. */
    public static List<Drop> drops(String kind) {
        final ArrayList<Drop> list = new ArrayList<>();
        if (kind == null || NoctaGifts.byKind(kind) == null) {
            return list;
        }
        final NoctaGiftAssets.Gift gift = NoctaGiftAssets.gift(kind);
        if (gift != null) {
            for (NoctaGiftAssets.Model model : gift.models) {
                list.add(drop(TYPE_MODEL, model.key, model.name, model.rarity()));
            }
            for (NoctaGiftAssets.Pattern pattern : gift.patterns) {
                list.add(drop(TYPE_PATTERN, pattern.key, pattern.name, pattern.rarity()));
            }
            for (NoctaGiftAssets.BackdropEntry entry : NoctaGiftAssets.allBackdrops(kind)) {
                list.add(drop(TYPE_BACKDROP, entry.backdrop.key, entry.backdrop.name, entry.rarity()));
            }
        }
        if (list.isEmpty()) {
            // Only used if the manifest itself could not be read.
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

    /** Total number of real model x pattern x backdrop combinations for a gift. */
    public static long variantCount(String kind) {
        final NoctaGiftAssets.Gift gift = NoctaGiftAssets.gift(kind);
        if (gift == null || gift.models.isEmpty() || gift.patterns.isEmpty()) {
            return 0L;
        }
        final int backdrops = Math.max(0, NoctaGiftAssets.backdropCount());
        if (backdrops <= 0) {
            return 0L;
        }
        long count = (long) gift.models.size() * (long) gift.patterns.size();
        if (count > 100000000L) {
            count = 100000000L;
        }
        count *= (long) backdrops;
        return Math.max(0L, count);
    }

    /** Human summary of the real catalog pools used by the upgrade roulette. */
    public static String variantSummary(String kind) {
        final NoctaGiftAssets.Gift gift = NoctaGiftAssets.gift(kind);
        final int backdrops = NoctaGiftAssets.backdropCount();
        if (gift == null || gift.models.isEmpty() || gift.patterns.isEmpty() || backdrops <= 0) {
            return "Реальный каталог вариантов недоступен";
        }
        return "Модели " + gift.models.size() + " · Узоры " + gift.patterns.size()
                + " · Фоны " + backdrops + " · Вариантов "
                + NoctaGiftAssets.formatNumber(variantCount(kind));
    }

    /** One full combination: weighted model + weighted pattern + weighted official backdrop. */
    private static Drop randomComboFromGift(NoctaGiftAssets.Gift gift, String attrKey) {
        if (gift == null || gift.models.isEmpty() || gift.patterns.isEmpty()) {
            return null;
        }
        final List<NoctaGiftAssets.BackdropEntry> backdrops = NoctaGiftAssets.allBackdrops(gift.kind);
        if (backdrops.isEmpty()) {
            return null;
        }
        final Random random = new Random();
        int total = 0;
        for (NoctaGiftAssets.Model item : gift.models) {
            total += Math.max(1, item.rarityPermille);
        }
        int roll = random.nextInt(Math.max(1, total));
        NoctaGiftAssets.Model model = gift.models.get(gift.models.size() - 1);
        for (NoctaGiftAssets.Model item : gift.models) {
            roll -= Math.max(1, item.rarityPermille);
            if (roll < 0) {
                model = item;
                break;
            }
        }
        total = 0;
        for (NoctaGiftAssets.Pattern item : gift.patterns) {
            total += Math.max(1, item.rarityPermille);
        }
        roll = random.nextInt(Math.max(1, total));
        NoctaGiftAssets.Pattern pattern = gift.patterns.get(gift.patterns.size() - 1);
        for (NoctaGiftAssets.Pattern item : gift.patterns) {
            roll -= Math.max(1, item.rarityPermille);
            if (roll < 0) {
                pattern = item;
                break;
            }
        }
        total = 0;
        for (NoctaGiftAssets.BackdropEntry item : backdrops) {
            total += Math.max(1, item.rarityPermille);
        }
        roll = random.nextInt(Math.max(1, total));
        NoctaGiftAssets.BackdropEntry entry = backdrops.get(backdrops.size() - 1);
        for (NoctaGiftAssets.BackdropEntry item : backdrops) {
            roll -= Math.max(1, item.rarityPermille);
            if (roll < 0) {
                entry = item;
                break;
            }
        }
        final NoctaGiftAssets.Backdrop backdrop = entry.backdrop;
        if (backdrop == null) {
            return null;
        }
        final int rarity = Math.max(tierForChance(model.rarity()),
                Math.max(tierForChance(pattern.rarity()), tierForChance(entry.rarity())));
        final float chance = (model.rarity() * pattern.rarity() * entry.rarity()) / 10000f;
        final String name = model.name + " · " + pattern.name + " · " + backdrop.name;
        final String key = model.key + "|" + pattern.key + "|" + backdrop.key;
        return new Drop(TYPE_COMBO, key, name, rarity, chance,
                model.key, pattern.key, backdrop.key, attrKey);
    }

    public static Drop randomCombo(String kind) {
        return randomComboFromGift(NoctaGiftAssets.gift(kind), null);
    }

    public static int cost(String kind, int level) {
        final NoctaGifts.GiftType type = NoctaGifts.byKind(kind);
        final int base = type == null ? 250 : type.price;
        return Math.max(75, (base * (Math.max(0, level) + 2)) / 3);
    }

    public static int cost(NoctaGifts.GiftRecord record) {
        return cost(record == null ? null : record.kind, record == null ? 0 : record.level);
    }

    /** Upgraded NFTs can never enter the roulette again. */
    public static boolean canUpgrade(NoctaGifts.GiftRecord record) {
        return record != null && !record.isUpgraded && record.level <= 0;
    }

    public static Drop spin(String kind, int level) {
        final NoctaGiftAssets.Gift gift = NoctaGiftAssets.gift(kind);
        if (gift != null) {
            final Drop combo = randomComboFromGift(gift, null);
            if (combo != null) {
                log("spin combo " + kind + " level=" + level + " -> " + combo.name
                        + " (" + combo.rarityName() + " " + combo.chanceLabel() + ")");
                return combo;
            }
        }
        final List<Drop> all = drops(kind);
        if (all.isEmpty()) {
            return null;
        }
        float total = 0f;
        for (Drop item : all) {
            total += item.weight();
        }
        if (total <= 0f) {
            return all.get(0);
        }
        final Random random = new Random();
        float roll = random.nextFloat() * total;
        Drop picked = all.get(all.size() - 1);
        for (Drop item : all) {
            roll -= item.weight();
            if (roll <= 0f) {
                picked = item;
                break;
            }
        }
        log("spin " + kind + " level=" + level + " -> " + picked.type + ":" + picked.key
                + " (" + picked.rarityName() + " " + picked.chanceLabel() + ")");
        return picked;
    }

    /** Spins a complete new model+pattern+backdrop combination that differs from the current card. */
    public static Drop spin(NoctaGifts.GiftRecord record) {
        if (record == null) {
            return null;
        }
        final NoctaGiftAssets.Gift gift = NoctaGiftAssets.gift(record.kind);
        if (gift != null) {
            for (int attempt = 0; attempt < 14; attempt++) {
                final Drop combo = randomComboFromGift(gift, null);
                if (combo == null) {
                    break;
                }
                if (!combo.modelKey.equals(record.model) || !combo.patternKey.equals(record.pattern)
                        || !combo.backdropKey.equals(record.backdrop)) {
                    log("spin combo " + record.kind + " level=" + record.level + " -> " + combo.name
                            + " (" + combo.rarityName() + " " + combo.chanceLabel() + ")");
                    return combo;
                }
            }
        }
        return spin(record.kind, record.level);
    }

    public static NoctaGifts.GiftRecord apply(NoctaGifts.GiftRecord record, Drop drop) {
        if (record == null || drop == null || !canUpgrade(record)) {
            return record;
        }
        String backdrop = record.backdrop;
        String pattern = record.pattern;
        String model = record.model;
        String attr = record.attr;
        if (TYPE_COMBO.equals(drop.type)) {
            if (drop.backdropKey != null && !drop.backdropKey.isEmpty()) {
                backdrop = drop.backdropKey;
            }
            if (drop.patternKey != null && !drop.patternKey.isEmpty()) {
                pattern = drop.patternKey;
            }
            if (drop.modelKey != null && !drop.modelKey.isEmpty()) {
                model = drop.modelKey;
            }
            if (drop.attrKey != null && !drop.attrKey.isEmpty()) {
                attr = drop.attrKey;
            }
        } else if (TYPE_MODEL.equals(drop.type)) {
            model = drop.key;
        } else if (TYPE_PATTERN.equals(drop.type)) {
            pattern = drop.key;
        } else if (TYPE_BACKDROP.equals(drop.type)) {
            backdrop = drop.key;
        } else if (TYPE_ATTR.equals(drop.type)) {
            attr = drop.key;
        }
        // A roulette drop replaces the old attribute instead of piling up new ones,
        // so the card always shows the model/pattern/backdrop that actually won.
        final StringBuilder traits = new StringBuilder();
        final NoctaGiftAssets.Model wonModel = NoctaGiftAssets.resolveModel(record.kind, model);
        if (wonModel != null) {
            appendTrait(traits, TYPE_MODEL, wonModel.key, tierForChance(wonModel.rarity()));
        }
        final NoctaGiftAssets.Pattern wonPattern = NoctaGiftAssets.resolvePattern(record.kind, pattern);
        if (wonPattern != null) {
            appendTrait(traits, TYPE_PATTERN, wonPattern.key, tierForChance(wonPattern.rarity()));
        }
        final NoctaGiftAssets.BackdropEntry wonBackdrop = NoctaGiftAssets.resolveBackdrop(record.kind, backdrop);
        if (wonBackdrop != null && wonBackdrop.backdrop != null) {
            appendTrait(traits, TYPE_BACKDROP, wonBackdrop.backdrop.key, tierForChance(wonBackdrop.rarity()));
        }
        final NoctaGifts.Trait wonAttr = NoctaGifts.attrByKey(attr);
        if (wonAttr != null) {
            appendTrait(traits, TYPE_ATTR, wonAttr.key, COMMON);
        }
        return record.withUpgrade(record.level + 1, backdrop, pattern, model, attr, traits.toString());
    }

    private static void appendTrait(StringBuilder builder, String type, String key, int rarity) {
        if (builder == null || type == null || key == null) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(',');
        }
        builder.append(type).append(':').append(key).append(':').append(rarity);
    }

    private static Drop withKindChance(String kind, Drop drop) {
        if (drop == null) {
            return null;
        }
        if (TYPE_MODEL.equals(drop.type)) {
            final NoctaGiftAssets.Model model = NoctaGiftAssets.resolveModel(kind, drop.key);
            if (model != null) {
                return drop(TYPE_MODEL, model.key, model.name, model.rarity());
            }
        } else if (TYPE_PATTERN.equals(drop.type)) {
            final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(kind, drop.key);
            if (pattern != null) {
                return drop(TYPE_PATTERN, pattern.key, pattern.name, pattern.rarity());
            }
        } else if (TYPE_BACKDROP.equals(drop.type)) {
            final NoctaGiftAssets.BackdropEntry entry = NoctaGiftAssets.resolveBackdrop(kind, drop.key);
            if (entry != null && entry.backdrop != null) {
                return drop(TYPE_BACKDROP, entry.backdrop.key, entry.backdrop.name, entry.rarity());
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
        for (String token : tokens) {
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
            final Drop resolved = withKindChance(record.kind, resolve(parts[0], parts[1], rarity));
            if (resolved != null) {
                list.add(resolved);
            }
        }
        return list;
    }

    public static Drop resolve(String type, String key, int rarity) {
        if (TYPE_MODEL.equals(type)) {
            final NoctaGiftAssets.Model model = NoctaGiftAssets.findModel(key);
            if (model != null) {
                return drop(type, model.key, model.name, model.rarity());
            }
            final NoctaGifts.Trait trait = NoctaGifts.modelByKey(key);
            return new Drop(type, trait.key, trait.name, rarity, 1f);
        }
        if (TYPE_PATTERN.equals(type)) {
            final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.findPattern(key);
            if (pattern != null) {
                return drop(type, pattern.key, pattern.name, pattern.rarity());
            }
            final NoctaGifts.Pattern legacy = NoctaGifts.patternByKey(key);
            return new Drop(type, legacy.key, legacy.name, rarity, 1f);
        }
        if (TYPE_BACKDROP.equals(type)) {
            final NoctaGiftAssets.Backdrop backdrop = NoctaGiftAssets.findBackdrop(key);
            if (backdrop != null) {
                return new Drop(type, backdrop.key, backdrop.name, rarity, 1f);
            }
            final NoctaGifts.Backdrop legacy = NoctaGifts.backdropByKey(key);
            return new Drop(type, legacy.key, legacy.name, rarity, 1f);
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
            best = Math.max(best, tierForChance(model.rarity()));
        }
        final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(record.kind, record.pattern);
        if (pattern != null) {
            best = Math.max(best, tierForChance(pattern.rarity()));
        }
        final int backdropPermille = NoctaGiftAssets.backdropPermille(record.kind, record.backdrop);
        best = Math.max(best, tierForChance(backdropPermille / 10f));
        for (Drop item : parseTraits(record)) {
            best = Math.max(best, item.rarity);
        }
        return best;
    }

    public static String rarityLabel(NoctaGifts.GiftRecord record) {
        return RARITY_RU[bestRarity(record)];
    }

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
            builder.append(" · ").append(NoctaGiftAssets.percent(model.rarity()));
        }
        builder.append("\nУзор: ").append(NoctaGifts.patternName(record.pattern));
        if (pattern != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(pattern.rarity()));
        }
        builder.append("\nФон: ").append(NoctaGifts.backdropName(record.backdrop));
        if (backdrop != null) {
            builder.append(" · ").append(NoctaGiftAssets.percent(backdrop.rarity()));
        }
        builder.append("\nАтрибут: ").append(NoctaGifts.attrName(record.attr));
        builder.append("\nУровень: ").append(record.level);
        final List<Drop> drops = parseTraits(record);
        if (!drops.isEmpty()) {
            builder.append("\n\nВыпавшие улучшения:");
            for (Drop drop : drops) {
                builder.append("\n• ").append(drop.typeName()).append(": ").append(drop.name)
                        .append(" (").append(drop.rarityName()).append(", ").append(drop.chanceLabel()).append(")");
            }
        }
        return builder.toString();
    }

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
