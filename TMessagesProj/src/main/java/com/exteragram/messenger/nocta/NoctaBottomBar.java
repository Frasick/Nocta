/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.drawable.Drawable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.glass.GlassTabView;
import org.telegram.ui.MainTabsLayout;

import java.util.WeakHashMap;

/**
 * Applies Nocta Studio customizations to the main bottom navigation panel.
 */
public final class NoctaBottomBar {

    private static final WeakHashMap<MainTabsLayout, Drawable> ORIGINAL = new WeakHashMap<>();

    private NoctaBottomBar() {
    }

    public static void apply(Context context, MainTabsLayout tabsView, GlassTabView[] tabs) {
        if (tabsView == null) {
            return;
        }
        if (!ORIGINAL.containsKey(tabsView)) {
            try {
                ORIGINAL.put(tabsView, tabsView.getBackground());
            } catch (Throwable ignore) {
                ORIGINAL.put(tabsView, null);
            }
        }
        final Drawable custom = NoctaTheme.bottomBackground(
                Theme.getColor(Theme.key_windowBackgroundWhite),
                AndroidUtilities.dp((float) NoctaTheme.bottomRadiusDp()));
        if (custom == null) {
            final Drawable original = ORIGINAL.get(tabsView);
            if (original != null && tabsView.getBackground() != original) {
                tabsView.setBackground(original);
            }
        } else {
            tabsView.setBackground(custom);
        }
        tabsView.invalidate();
        if (tabs != null) {
            for (GlassTabView tab : tabs) {
                if (tab != null) {
                    tab.applyNoctaTweaks();
                }
            }
        }
    }
}
