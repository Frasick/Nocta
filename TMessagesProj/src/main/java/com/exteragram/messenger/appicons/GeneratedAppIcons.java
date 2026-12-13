/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.appicons;

import org.telegram.messenger.R;

/** Nocta launcher icons. Kept in sync with AndroidManifest-appicons.xml by hand. */
public final class GeneratedAppIcons {

    private GeneratedAppIcons() {
    }

    public static AppIcon[] create() {
        return new AppIcon[]{
            AppIcon.of("default", "com.exteragram.messenger.DefaultIcon", "always", R.string.AppIconDefault, null, R.string.AppIconDefaultInfo, null, 0, "Nocta", null, R.color.ic_nocta_background, true, R.drawable.ic_nocta_foreground, R.drawable.ic_nocta_foreground),
            AppIcon.of("midnight", "com.exteragram.messenger.NoctaMidnightIcon", "always", 0, "Полночь", 0, null, 0, "Nocta", null, R.color.ic_nocta_midnight, true, R.drawable.ic_nocta_eclipse, R.drawable.ic_nocta_eclipse),
            AppIcon.of("violet", "com.exteragram.messenger.NoctaVioletIcon", "always", 0, "Аметист", 0, null, 0, "Nocta", null, R.color.ic_nocta_violet, true, R.drawable.ic_nocta_orbit, R.drawable.ic_nocta_orbit),
            AppIcon.of("indigo", "com.exteragram.messenger.NoctaIndigoIcon", "always", 0, "Индиго", 0, null, 0, "Nocta", null, R.color.ic_nocta_indigo, true, R.drawable.ic_nocta_comet, R.drawable.ic_nocta_comet),
            AppIcon.of("obsidian", "com.exteragram.messenger.NoctaObsidianIcon", "always", 0, "Обсидиан", 0, null, 0, "Nocta", null, R.color.ic_nocta_obsidian, true, R.drawable.ic_nocta_half, R.drawable.ic_nocta_half),
            AppIcon.of("teal", "com.exteragram.messenger.NoctaTealIcon", "always", 0, "Тиль", 0, null, 0, "Nocta", null, R.color.ic_nocta_teal, true, R.drawable.ic_nocta_foreground, R.drawable.ic_nocta_foreground),
            AppIcon.of("ember", "com.exteragram.messenger.NoctaEmberIcon", "always", 0, "Уголёк", 0, null, 0, "Nocta", null, R.color.ic_nocta_ember, true, R.drawable.ic_nocta_comet, R.drawable.ic_nocta_comet),
            AppIcon.of("silver", "com.exteragram.messenger.NoctaSilverIcon", "always", 0, "Серебро", 0, null, 0, "Nocta", null, R.color.ic_nocta_silver, true, R.drawable.ic_nocta_eclipse, R.drawable.ic_nocta_eclipse),
            AppIcon.of("sapphire", "com.exteragram.messenger.NoctaSapphireIcon", "always", 0, "Сапфир", 0, null, 0, "Nocta", null, R.color.ic_nocta_sapphire, true, R.drawable.ic_nocta_orbit, R.drawable.ic_nocta_orbit),
            AppIcon.of("ash", "com.exteragram.messenger.NoctaAshIcon", "always", 0, "Пепел", 0, null, 0, "Nocta", null, R.color.ic_nocta_ash, true, R.drawable.ic_nocta_half, R.drawable.ic_nocta_half),
            AppIcon.of("editor", "com.exteragram.messenger.EditorIcon", "always", R.string.AppIconEditor, null, R.string.AppIconEditorInfo, null, 0, "exteraGram", null, R.mipmap.ic_launcher_editor_background, false, R.mipmap.ic_launcher_editor_foreground, R.drawable.ic_monochrome)
        };
    }

    public static AppIcon[] createAvailable() {
        final AppIcon[] all = create();
        java.util.ArrayList<AppIcon> list = new java.util.ArrayList<>(all.length);
        for (AppIcon icon : all) {
            if (icon.isAvailable()) {
                list.add(icon);
            }
        }
        return list.toArray(new AppIcon[0]);
    }
}
