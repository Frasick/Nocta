/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.graphics.drawable.GradientDrawable;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.FileLog;

/**
 * Nocta look and feel: the accent colour, the card tint and the menu background
 * are all picked by the user. Lite mode lives here too, so every heavy feature
 * can ask one place whether it is allowed to animate or poll.
 */
public final class NoctaTheme {

    public static final int[] ACCENTS = {
            0xFF5B7CFF, 0xFF3AA0FF, 0xFF19C37D, 0xFFFF9F1C,
            0xFFFF4D6D, 0xFF00C2C7, 0xFFF1C453, 0xFFB86BFF
    };
    public static final String[] ACCENT_NAMES = {
            "Nocta", "Azure", "Mint", "Amber", "Coral", "Cyan", "Gold", "Violet"
    };

    public static final int[] CARDS = {
            0x33FFFFFF, 0x337E6BFF, 0x333AA0FF, 0x3319C37D,
            0x33FF9F1C, 0x33FF4D6D, 0x3300C2C7, 0x33F1C453
    };
    public static final String[] CARD_NAMES = {
            "Glass", "Nocta", "Azure", "Mint", "Amber", "Coral", "Cyan", "Gold"
    };

    public static final class Background {
        public final String key;
        public final String name;
        public final int start;
        public final int end;

        Background(String key, String name, int start, int end) {
            this.key = key;
            this.name = name;
            this.start = start;
            this.end = end;
        }
    }

    public static final Background[] BACKGROUNDS = {
            new Background("night", "Night", 0xFF161C31, 0xFF07080F),
            new Background("nebula", "Nebula", 0xFF3B1E63, 0xFF12081F),
            new Background("ocean", "Ocean", 0xFF0B3D5C, 0xFF03121C),
            new Background("forest", "Forest", 0xFF0F3B2A, 0xFF04150E),
            new Background("sunset", "Sunset", 0xFF6A2233, 0xFF1A0810),
            new Background("graphite", "Graphite", 0xFF2A2D33, 0xFF101114),
            new Background("ice", "Ice", 0xFFDCE7F5, 0xFF9FB3C8),
            new Background("gold", "Gold", 0xFF5A4210, 0xFF1C1404)
    };

    private NoctaTheme() {
    }

    private static int clamp(int index, int size) {
        return index < 0 || index >= size ? 0 : index;
    }

    public static int accentIndex() {
        return clamp(ExteraConfig.getNoctaAccentColor(), ACCENTS.length);
    }

    public static int cardIndex() {
        return clamp(ExteraConfig.getNoctaCardColor(), CARDS.length);
    }

    public static int backgroundIndex() {
        return clamp(ExteraConfig.getNoctaMenuBackground(), BACKGROUNDS.length);
    }

    public static int accent() {
        return ACCENTS[accentIndex()];
    }

    public static int card() {
        return CARDS[cardIndex()];
    }

    public static Background background() {
        return BACKGROUNDS[backgroundIndex()];
    }

    public static String accentName() {
        return ACCENT_NAMES[accentIndex()];
    }

    public static String cardName() {
        return CARD_NAMES[cardIndex()];
    }

    public static void setAccent(int index) {
        ExteraConfig.setNoctaAccentColor(clamp(index, ACCENTS.length));
        log("accent=" + accentName());
    }

    public static void setCard(int index) {
        ExteraConfig.setNoctaCardColor(clamp(index, CARDS.length));
        log("card=" + cardName());
    }

    public static void setBackground(int index) {
        ExteraConfig.setNoctaMenuBackground(clamp(index, BACKGROUNDS.length));
        log("menu background=" + background().name);
    }

    public static GradientDrawable gradient(int start, int end, float radius) {
        final GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        drawable.setCornerRadius(radius);
        return drawable;
    }

    public static GradientDrawable heroBackground(float radius) {
        final Background background = background();
        return gradient(background.start, background.end, radius);
    }

    public static GradientDrawable accentPill(float radius) {
        final int accent = accent();
        return gradient(accent, accent & 0x33FFFFFF, radius);
    }

    public static boolean isLite() {
        return ExteraConfig.getNoctaLiteMode();
    }

    public static void setLite(boolean enabled) {
        ExteraConfig.setNoctaLiteMode(enabled);
        log("lite mode " + (enabled ? "on" : "off")
                + ", animations=" + animations()
                + ", giftsRefresh=" + giftsRefreshMs() + "ms");
    }

    /** Heavy Nocta animations (roulette, camera flip extras, gift sparkles). */
    public static boolean animations() {
        return !isLite();
    }

    /** How often shared gifts are pulled; weak phones do not need 15s polling. */
    public static long giftsRefreshMs() {
        return isLite() ? 60000L : 15000L;
    }

    /** Larger cells are cheaper to decode and draw on weak GPUs. */
    public static int giftCellLimit() {
        return isLite() ? 24 : 60;
    }

    public static void log(String message) {
        try {
            FileLog.d("Nocta theme: " + message);
        } catch (Throwable ignore) {
        }
    }

    private static final java.util.ArrayDeque<String> TRACE = new java.util.ArrayDeque<>();

    /** Always-on in-memory trace (last 200 lines); the log export prints it even when file logging is off. */
    public static void trace(String message) {
        synchronized (TRACE) {
            if (TRACE.size() >= 200) {
                TRACE.pollFirst();
            }
            TRACE.addLast(new java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US)
                    .format(new java.util.Date()) + " " + message);
        }
        log(message);
    }

    public static String traceDump() {
        synchronized (TRACE) {
            final StringBuilder sb = new StringBuilder();
            for (String line : TRACE) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }
    }
}
