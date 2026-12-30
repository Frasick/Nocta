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
            new Background("gold", "Gold", 0xFF5A4210, 0xFF1C1404),
            new Background("white", "White", 0xFFFFFFFF, 0xFFF1F3F7),
            new Background("pearl", "Pearl", 0xFFF7F3FF, 0xFFE8E1F5),
            new Background("cream", "Cream", 0xFFFFF8E7, 0xFFF3E2B8),
            new Background("sky", "Sky", 0xFFE8F5FF, 0xFFB8DDF7),
            new Background("rose", "Rose", 0xFFFFEAF2, 0xFFF7C2D8),
            new Background("mint", "Mint", 0xFFE8FFF4, 0xFFB8F0D6)
    };

    public static final String[] TINT_NAMES = {
            "Акцент", "Белый", "Чёрный", "Синий", "Бирюзовый", "Зелёный",
            "Оранжевый", "Красный", "Фиолетовый", "Розовый", "Золотой", "Серый"
    };
    public static final int[] TINT_COLORS = {
            0, 0xFFFFFFFF, 0xFF000000, 0xFF5B7CFF, 0xFF00D6C9, 0xFF19C37D,
            0xFFFF9F1C, 0xFFFF4D6D, 0xFFB86BFF, 0xFFFF7AD9, 0xFFF1C453, 0xFF607D8B
    };

    public static final String[] BOTTOM_STYLE_NAMES = {"По умолчанию", "Стекло", "Плотная", "Градиент", "Неон", "Контур", "Минимал"};
    public static final String[] BOTTOM_INDICATOR_NAMES = {"По умолчанию", "Акцентная плашка", "Мягкое свечение", "Без индикатора"};
    public static final String[] BOTTOM_ICON_TINT_NAMES = {"По умолчанию", "Акцент", "Свой цвет", "Белый", "Чёрный"};
    public static final String[] BG_WASH_NAMES = {"Выключено", "Однотонный оттенок", "Вертикальный градиент", "Диагональный градиент"};
    public static final String[] EFFECT_NAMES = {
            "Выключено", "Снег", "Звёзды", "Гирлянды", "Лепестки", "Сакура",
            "Пузырьки", "Светлячки", "Конфетти", "Дождь", "Сердечки", "Микс (снег + звёзды + гирлянды)"
    };
    public static final String[] CAR_STYLE_NAMES = {"Точки", "Полосы"};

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

    // ===== Nocta customization 2.0 =====

    public static int withAlpha(int color, int alpha) {
        return ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    public static int blendColor(int from, int to, float factor) {
        float f = Math.max(0f, Math.min(1f, factor));
        int ar = (from >>> 24) & 0xFF, ag = (from >>> 16) & 0xFF, ab = (from >>> 8) & 0xFF, aa = from & 0xFF;
        int br = (to >>> 24) & 0xFF, bg = (to >>> 16) & 0xFF, bb = (to >>> 8) & 0xFF, ba = to & 0xFF;
        int r = (int) (ar + (br - ar) * f);
        int g = (int) (ag + (bg - ag) * f);
        int b = (int) (ab + (bb - ab) * f);
        int a = (int) (aa + (ba - aa) * f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int tintColor(int index) {
        int i = clampValue(index, 0, TINT_NAMES.length - 1);
        return i == 0 ? accent() : TINT_COLORS[i];
    }

    public static int backgroundCustomColor() {
        return studioPrefs().getInt("bg_custom", -1);
    }

    public static void setBackgroundCustomColor(int tintIndex) {
        studioPrefs().edit().putInt("bg_custom", tintIndex).apply();
        log("custom background=" + (tintIndex < 0 ? "auto" : TINT_NAMES[clampValue(tintIndex, 0, TINT_NAMES.length - 1)]));
    }

    public static int bgWashMode() {
        return clampValue(studioPrefs().getInt("bg_wash_mode", 0), 0, BG_WASH_NAMES.length - 1);
    }

    public static void setBgWashMode(int mode) {
        studioPrefs().edit().putInt("bg_wash_mode", clampValue(mode, 0, BG_WASH_NAMES.length - 1)).apply();
    }

    public static int bgWashColor1() {
        return clampValue(studioPrefs().getInt("bg_wash_color1", 1), 0, TINT_NAMES.length - 1);
    }

    public static void setBgWashColor1(int index) {
        studioPrefs().edit().putInt("bg_wash_color1", clampValue(index, 0, TINT_NAMES.length - 1)).apply();
    }

    public static int bgWashColor2() {
        return clampValue(studioPrefs().getInt("bg_wash_color2", 8), 0, TINT_NAMES.length - 1);
    }

    public static void setBgWashColor2(int index) {
        studioPrefs().edit().putInt("bg_wash_color2", clampValue(index, 0, TINT_NAMES.length - 1)).apply();
    }

    public static int bgWashAlpha() {
        return clampValue(studioPrefs().getInt("bg_wash_alpha", 8), 0, 45);
    }

    public static void setBgWashAlpha(int alpha) {
        studioPrefs().edit().putInt("bg_wash_alpha", clampValue(alpha, 0, 45)).apply();
    }

    public static int bottomStyle() {
        return clampValue(studioPrefs().getInt("bottom_style", 0), 0, BOTTOM_STYLE_NAMES.length - 1);
    }

    public static void setBottomStyle(int style) {
        studioPrefs().edit().putInt("bottom_style", clampValue(style, 0, BOTTOM_STYLE_NAMES.length - 1)).apply();
    }

    public static int bottomOpacity() {
        return clampValue(studioPrefs().getInt("bottom_opacity", 90), 0, 100);
    }

    public static void setBottomOpacity(int opacity) {
        studioPrefs().edit().putInt("bottom_opacity", clampValue(opacity, 0, 100)).apply();
    }

    public static int bottomRadiusDp() {
        return clampValue(studioPrefs().getInt("bottom_radius", 28), 0, 48);
    }

    public static void setBottomRadiusDp(int radius) {
        studioPrefs().edit().putInt("bottom_radius", clampValue(radius, 0, 48)).apply();
    }

    public static int bottomAccentIndex() {
        return clampValue(studioPrefs().getInt("bottom_accent", 0), 0, TINT_NAMES.length - 1);
    }

    public static void setBottomAccentIndex(int index) {
        studioPrefs().edit().putInt("bottom_accent", clampValue(index, 0, TINT_NAMES.length - 1)).apply();
    }

    public static int bottomAccentColor() {
        return tintColor(bottomAccentIndex());
    }

    public static int bottomIconTint() {
        return clampValue(studioPrefs().getInt("bottom_icon_tint", 0), 0, BOTTOM_ICON_TINT_NAMES.length - 1);
    }

    public static void setBottomIconTint(int mode) {
        studioPrefs().edit().putInt("bottom_icon_tint", clampValue(mode, 0, BOTTOM_ICON_TINT_NAMES.length - 1)).apply();
    }

    public static int bottomIconScale() {
        return clampValue(studioPrefs().getInt("bottom_icon_scale", 100), 70, 140);
    }

    public static void setBottomIconScale(int scale) {
        studioPrefs().edit().putInt("bottom_icon_scale", clampValue(scale, 70, 140)).apply();
    }

    public static int bottomIconOffsetY() {
        return clampValue(studioPrefs().getInt("bottom_icon_offset", 0), -8, 8);
    }

    public static void setBottomIconOffsetY(int offset) {
        studioPrefs().edit().putInt("bottom_icon_offset", clampValue(offset, -8, 8)).apply();
    }

    public static int bottomIndicator() {
        return clampValue(studioPrefs().getInt("bottom_indicator", 0), 0, BOTTOM_INDICATOR_NAMES.length - 1);
    }

    public static void setBottomIndicator(int mode) {
        studioPrefs().edit().putInt("bottom_indicator", clampValue(mode, 0, BOTTOM_INDICATOR_NAMES.length - 1)).apply();
    }

    public static boolean bottomHideDivider() {
        return studioPrefs().getBoolean("bottom_hide_divider", false);
    }

    public static void setBottomHideDivider(boolean hide) {
        studioPrefs().edit().putBoolean("bottom_hide_divider", hide).apply();
    }

    public static int bottomTabColor(int defaultColor, boolean selected) {
        int mode = bottomIconTint();
        if (mode == 0) return defaultColor;
        if (mode == 1) return selected ? accent() : defaultColor;
        int color = mode == 2 ? bottomAccentColor() : (mode == 3 ? 0xFFFFFFFF : 0xFF000000);
        return selected ? color : blendColor(color, defaultColor, 0.45f);
    }

    public static int bottomIndicatorColor(int defaultColor, float alpha) {
        int mode = bottomIndicator();
        if (mode == 0) return defaultColor;
        if (mode == 3) return 0;
        int base = bottomAccentColor();
        float a = mode == 2 ? 0.22f : 0.30f;
        return withAlpha(base, (int) (Math.max(0f, Math.min(1f, alpha)) * a * 255f));
    }

    public static GradientDrawable bottomBackground(int defaultColor, float radiusPx) {
        int style = bottomStyle();
        if (style == 0) return null;
        int opacity = bottomOpacity();
        int accent = bottomAccentColor();
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(Math.max(0f, radiusPx));
        switch (style) {
            case 1: // glass
                d.setColor(withAlpha(0xFF1B2030, opacity * 255 / 100));
                d.setStroke(Math.max(1, (int) (1.2f * ApplicationLoader.applicationContext.getResources().getDisplayMetrics().density)), withAlpha(0xFFFFFFFF, 40));
                break;
            case 2: // solid
                d.setColor(withAlpha(accent, opacity * 255 / 100));
                break;
            case 3: { // gradient
                int end = blendColor(accent, 0xFF000000, 0.55f);
                d.setColors(new int[]{withAlpha(accent, opacity * 255 / 100), withAlpha(end, opacity * 255 / 100)});
                d.setOrientation(GradientDrawable.Orientation.TL_BR);
                break;
            }
            case 4: // neon
                d.setColor(withAlpha(0xFF0B0E16, Math.max(opacity, 72) * 255 / 100));
                d.setStroke(Math.max(2, (int) (1.8f * ApplicationLoader.applicationContext.getResources().getDisplayMetrics().density)), accent);
                break;
            case 5: // outline
                d.setColor(withAlpha(0xFF10141F, 0));
                d.setStroke(Math.max(2, (int) (1.4f * ApplicationLoader.applicationContext.getResources().getDisplayMetrics().density)), withAlpha(accent, opacity * 255 / 100));
                break;
            case 6: // minimal
            default:
                d.setColor(withAlpha(defaultColor, opacity * 255 / 100));
                break;
        }
        return d;
    }

    public static int effectMode() {
        SharedPreferences p = studioPrefs();
        if (p.contains("effect_mode")) {
            return clampValue(p.getInt("effect_mode", 0), 0, EFFECT_NAMES.length - 1);
        }
        int global = NoctaGlobal.effectMode();
        return global >= 0 ? clampValue(global, 0, EFFECT_NAMES.length - 1) : 0;
    }

    public static void setEffectMode(int mode) {
        studioPrefs().edit().putInt("effect_mode", clampValue(mode, 0, EFFECT_NAMES.length - 1)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static void clearEffectMode() {
        studioPrefs().edit().remove("effect_mode").apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int effectDensity() {
        SharedPreferences p = studioPrefs();
        if (p.contains("effect_density")) {
            return clampValue(p.getInt("effect_density", 55), 10, 100);
        }
        int g = NoctaGlobal.effectDensity();
        return g >= 0 ? clampValue(g, 10, 100) : 55;
    }

    public static void setEffectDensity(int density) {
        studioPrefs().edit().putInt("effect_density", clampValue(density, 10, 100)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int effectSpeed() {
        SharedPreferences p = studioPrefs();
        if (p.contains("effect_speed")) {
            return clampValue(p.getInt("effect_speed", 50), 10, 100);
        }
        int g = NoctaGlobal.effectSpeed();
        return g >= 0 ? clampValue(g, 10, 100) : 50;
    }

    public static void setEffectSpeed(int speed) {
        studioPrefs().edit().putInt("effect_speed", clampValue(speed, 10, 100)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int effectSize() {
        return clampValue(studioPrefs().getInt("effect_size", 100), 50, 160);
    }

    public static void setEffectSize(int size) {
        studioPrefs().edit().putInt("effect_size", clampValue(size, 50, 160)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int effectTintIndex() {
        SharedPreferences p = studioPrefs();
        if (p.contains("effect_tint")) {
            return clampValue(p.getInt("effect_tint", 0), 0, TINT_NAMES.length - 1);
        }
        int g = NoctaGlobal.effectTint();
        return g >= 0 ? clampValue(g, 0, TINT_NAMES.length - 1) : 0;
    }

    public static void setEffectTintIndex(int index) {
        studioPrefs().edit().putInt("effect_tint", clampValue(index, 0, TINT_NAMES.length - 1)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int effectColor() {
        return tintColor(effectTintIndex());
    }

    public static boolean carMode() {
        return studioPrefs().getBoolean("car_mode", false);
    }

    public static void setCarMode(boolean enabled) {
        studioPrefs().edit().putBoolean("car_mode", enabled).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int carStyle() {
        return clampValue(studioPrefs().getInt("car_style", 0), 0, CAR_STYLE_NAMES.length - 1);
    }

    public static void setCarStyle(int style) {
        studioPrefs().edit().putInt("car_style", clampValue(style, 0, CAR_STYLE_NAMES.length - 1)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int carSpeed() {
        return clampValue(studioPrefs().getInt("car_speed", 50), 10, 100);
    }

    public static void setCarSpeed(int speed) {
        studioPrefs().edit().putInt("car_speed", clampValue(speed, 10, 100)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static int carIntensity() {
        return clampValue(studioPrefs().getInt("car_intensity", 60), 10, 100);
    }

    public static void setCarIntensity(int intensity) {
        studioPrefs().edit().putInt("car_intensity", clampValue(intensity, 10, 100)).apply();
        NoctaOverlayView.notifyChanged();
    }

    public static boolean hideSponsored() {
        return studioPrefs().getBoolean("hide_sponsored", false);
    }

    public static void setHideSponsored(boolean hide) {
        studioPrefs().edit().putBoolean("hide_sponsored", hide).apply();
    }

    public static boolean hideFeedAds() {
        return studioPrefs().getBoolean("hide_feed_ads", false);
    }

    public static void setHideFeedAds(boolean hide) {
        studioPrefs().edit().putBoolean("hide_feed_ads", hide).apply();
    }

    public static boolean screamerButtons() {
        return studioPrefs().getBoolean("screamer_buttons", false);
    }

    public static void setScreamerButtons(boolean enabled) {
        studioPrefs().edit().putBoolean("screamer_buttons", enabled).apply();
    }

    public static boolean isPhoneHidden(long userId) {
        if (userId == 0) return false;
        return studioPrefs().getStringSet("hidden_phones", java.util.Collections.emptySet())
                .contains(String.valueOf(userId));
    }

    public static void setPhoneHidden(long userId, boolean hidden) {
        if (userId == 0) return;
        android.content.SharedPreferences prefs = studioPrefs();
        java.util.HashSet<String> set = new java.util.HashSet<>(
                prefs.getStringSet("hidden_phones", java.util.Collections.emptySet()));
        if (hidden) {
            set.add(String.valueOf(userId));
        } else {
            set.remove(String.valueOf(userId));
        }
        prefs.edit().putStringSet("hidden_phones", set).apply();
    }

    public static boolean fixIcons() {
        return studioPrefs().getBoolean("fix_icons", true);
    }

    public static void setFixIcons(boolean fix) {
        studioPrefs().edit().putBoolean("fix_icons", fix).apply();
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
        final int custom = backgroundCustomColor();
        if (custom >= 0) {
            final int color = tintColor(custom);
            final String name = "Свой: " + TINT_NAMES[clampValue(custom, 0, TINT_NAMES.length - 1)];
            return new Background("custom", name, withAlpha(color, 255), blendColor(color, 0xFF000000, 0.35f));
        }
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
