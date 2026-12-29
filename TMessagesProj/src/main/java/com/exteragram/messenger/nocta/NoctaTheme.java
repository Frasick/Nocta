/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.graphics.drawable.GradientDrawable;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SharedConfig;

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

    public static final String[] INCOMING_GRADIENT_NAMES = {"Slate", "Moonlight", "Emerald", "Violet", "AMOLED"};
    public static final String[] OUTGOING_GRADIENT_NAMES = {"Azure", "Cyan", "Purple", "Magenta", "Neon Green"};
    public static final String[] FAB_STYLE_NAMES = {"Classic", "Glass", "Cyber", "Neon"};
    private static final int[][] INCOMING_GRADIENTS = {{0xFF303B51, 0xFF202A3D}, {0xFF48576D, 0xFF303C50}, {0xFF1F5C4B, 0xFF173C36}, {0xFF553A7F, 0xFF34234F}, {0xFF252525, 0xFF101010}};
    private static final int[][] OUTGOING_GRADIENTS = {{0xFF4E75C8, 0xFF294786}, {0xFF0BA5B5, 0xFF12617F}, {0xFF984DEB, 0xFF5C2DAB}, {0xFFD04E9C, 0xFF82306B}, {0xFF20A879, 0xFF12684E}};
    public static final class BuiltInPreset {
        public final String name;
        public final int accent, card, background, headerOpacity, headerBlur, composerOpacity, composerBlur, incomingGradient, outgoingGradient, bubbleRadius, fabStyle;
        private BuiltInPreset(String name, int accent, int card, int background, int headerOpacity, int headerBlur, int composerOpacity, int composerBlur, int incomingGradient, int outgoingGradient, int bubbleRadius, int fabStyle) {
            this.name = name; this.accent = accent; this.card = card; this.background = background; this.headerOpacity = headerOpacity; this.headerBlur = headerBlur; this.composerOpacity = composerOpacity; this.composerBlur = composerBlur; this.incomingGradient = incomingGradient; this.outgoingGradient = outgoingGradient; this.bubbleRadius = bubbleRadius; this.fabStyle = fabStyle;
        }
    }
    public static final BuiltInPreset[] BUILT_IN_PRESETS = {
        new BuiltInPreset("Midnight", 0, 0, 0, 88, 10, 92, 8, 0, 0, 18, 0),
        new BuiltInPreset("Obsidian Neon", 5, 6, 5, 75, 16, 78, 16, 4, 1, 20, 3),
        new BuiltInPreset("Moonlight Glass", 1, 0, 6, 82, 18, 90, 12, 1, 0, 24, 1),
        new BuiltInPreset("AMOLED Pure", 6, 3, 5, 100, 0, 100, 0, 4, 2, 16, 2),
        new BuiltInPreset("Cyber Purple", 7, 1, 1, 78, 18, 82, 18, 3, 2, 22, 2)
    };
    private static SharedPreferences studioPrefs() { return ApplicationLoader.applicationContext.getSharedPreferences("nocta_studio", 0); }
    private static int clampValue(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    public static int selectedBuiltInPreset() { int v = studioPrefs().getInt("builtin_preset", -1); return (v < 0 || v >= BUILT_IN_PRESETS.length) ? -1 : v; }
    public static boolean isBuiltInPresetSelected(int index) { return selectedBuiltInPreset() == index; }
    public static void applyBuiltInPreset(int index) {
        if (index < 0 || index >= BUILT_IN_PRESETS.length) return;
        BuiltInPreset p = BUILT_IN_PRESETS[index];
        setAccent(p.accent); setCard(p.card); setBackground(p.background);
        studioPrefs().edit().putInt("builtin_preset", index).putInt("header_opacity", p.headerOpacity).putInt("header_blur", p.headerBlur).putInt("composer_opacity", p.composerOpacity).putInt("composer_blur", p.composerBlur).putInt("incoming_gradient", p.incomingGradient).putInt("outgoing_gradient", p.outgoingGradient).putInt("bubble_radius", p.bubbleRadius).putInt("fab_style", p.fabStyle).apply();
        SharedConfig.bubbleRadius = p.bubbleRadius;
        MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", p.bubbleRadius).apply();
        log("built-in preset applied: " + p.name);
    }
    public static int headerOpacity() { return clampValue(studioPrefs().getInt("header_opacity", 100), 0, 100); }
    public static void setHeaderOpacity(int v) { studioPrefs().edit().putInt("header_opacity", clampValue(v, 0, 100)).apply(); }
    public static int headerBlur() { return clampValue(studioPrefs().getInt("header_blur", 0), 0, 32); }
    public static void setHeaderBlur(int v) { studioPrefs().edit().putInt("header_blur", clampValue(v, 0, 32)).apply(); }
    public static int composerOpacity() { return clampValue(studioPrefs().getInt("composer_opacity", 100), 0, 100); }
    public static void setComposerOpacity(int v) { studioPrefs().edit().putInt("composer_opacity", clampValue(v, 0, 100)).apply(); }
    public static int composerBlur() { return clampValue(studioPrefs().getInt("composer_blur", 0), 0, 32); }
    public static void setComposerBlur(int v) { studioPrefs().edit().putInt("composer_blur", clampValue(v, 0, 32)).apply(); }
    public static int incomingGradientIndex() { return clamp(studioPrefs().getInt("incoming_gradient", 0), INCOMING_GRADIENTS.length); }
    public static void setIncomingGradient(int i) { studioPrefs().edit().putInt("incoming_gradient", clamp(i, INCOMING_GRADIENTS.length)).apply(); }
    public static int outgoingGradientIndex() { return clamp(studioPrefs().getInt("outgoing_gradient", 0), OUTGOING_GRADIENTS.length); }
    public static void setOutgoingGradient(int i) { studioPrefs().edit().putInt("outgoing_gradient", clamp(i, OUTGOING_GRADIENTS.length)).apply(); }
    public static int fabStyle() { return clamp(studioPrefs().getInt("fab_style", 0), FAB_STYLE_NAMES.length); }
    public static void setFabStyle(int i) { studioPrefs().edit().putInt("fab_style", clamp(i, FAB_STYLE_NAMES.length)).apply(); }
    public static int bubbleRadius() { return clampValue(studioPrefs().getInt("bubble_radius", SharedConfig.bubbleRadius), 0, 40); }
    public static GradientDrawable incomingBubbleBackground(float r) { int[] c = INCOMING_GRADIENTS[incomingGradientIndex()]; return gradient(c[0], c[1], r); }
    public static GradientDrawable outgoingBubbleBackground(float r) { int[] c = OUTGOING_GRADIENTS[outgoingGradientIndex()]; return gradient(c[0], c[1], r); }
    public static GradientDrawable fabBackground(float r) {
        switch (fabStyle()) {
            case 1: return gradient(0xCC303746, 0xCC171C28, r);
            case 2: return gradient(0xFF984DEB, 0xFF4B218F, r);
            case 3: return gradient(0xFF00D6C9, 0xFF007C91, r);
            default: return accentPill(r);
        }
    }
    public static int surfaceColor(int baseColor, int opacity) { int a = clampValue(opacity, 0, 100) * 255 / 100; return (a << 24) | (baseColor & 0x00FFFFFF); }
    public static int[] incomingGradientColors() { return INCOMING_GRADIENTS[incomingGradientIndex()].clone(); }
    public static int[] outgoingGradientColors() { return OUTGOING_GRADIENTS[outgoingGradientIndex()].clone(); }

    public static void applyGlassSurface(View view, int baseColor, int opacity, float cornerRadiusPx) {
        if (view == null) return;
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(surfaceColor(baseColor, opacity));
        surface.setCornerRadius(Math.max(0f, cornerRadiusPx));
        view.setBackground(surface);
        view.invalidate();
    }

    public static void applyFabStyle(View view, float cornerRadiusPx) {
        if (view == null) return;
        GradientDrawable content = fabBackground(Math.max(0f, cornerRadiusPx));
        RippleDrawable ripple = new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), content, null);
        view.setBackground(ripple);
        view.invalidate();
    }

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
