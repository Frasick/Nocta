/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

/**
 * Small «😱» button on the round-video recording screen and its chooser bar
 * (Off / 1 / 2 / 3). Selecting a screamer starts it inside the circle.
 */
public final class NoctaScreamerUi {

    private final Context context;
    private final TextView toggle;
    private LinearLayout chooser;
    private final TextView[] options = new TextView[4];
    private boolean expanded;
    private boolean enabled;
    private Runnable onScreamerFinished;

    public NoctaScreamerUi(Context context) {
        this.context = context;
        toggle = new TextView(context);
        toggle.setText("😱");
        toggle.setTextSize(20);
        toggle.setGravity(Gravity.CENTER);
        toggle.setContentDescription("Скример");
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x66000000);
        bg.setCornerRadius(AndroidUtilities.dp(22));
        toggle.setBackground(bg);
        toggle.setOnClickListener(v -> {
            if (!enabled) return;
            expanded = !expanded;
            chooser.setVisibility(expanded ? View.VISIBLE : View.GONE);
            refresh();
            haptic(v);
        });

        chooser = new LinearLayout(context);
        chooser.setOrientation(LinearLayout.HORIZONTAL);
        chooser.setGravity(Gravity.CENTER);
        chooser.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(4),
                AndroidUtilities.dp(4), AndroidUtilities.dp(4));
        GradientDrawable chooserBg = new GradientDrawable();
        chooserBg.setColor(0x66000000);
        chooserBg.setCornerRadius(AndroidUtilities.dp(22));
        chooser.setBackground(chooserBg);
        String[] labels = {"Выкл", "1", "2", "3"};
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            TextView option = new TextView(context);
            option.setText(labels[i]);
            option.setTextSize(i == 0 ? 13 : 17);
            option.setGravity(Gravity.CENTER);
            option.setPadding(AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10), 0);
            option.setOnClickListener(v -> {
                if (index == 0) {
                    NoctaScreamer.clearSelection();
                } else {
                    NoctaScreamer.select(context, index, onScreamerFinished);
                }
                expanded = false;
                chooser.setVisibility(View.GONE);
                refresh();
                haptic(v);
            });
            options[i] = option;
            chooser.addView(option, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    AndroidUtilities.dp(36)
            ));
        }
        chooser.setVisibility(View.GONE);
        refresh();
    }

    private void haptic(View v) {
        try {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Throwable ignore) {
        }
    }

    public View getToggleView() {
        return toggle;
    }

    public View getChooserView() {
        return chooser;
    }

    public void setOnScreamerFinished(Runnable callback) {
        onScreamerFinished = callback;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        toggle.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (!enabled) {
            expanded = false;
            chooser.setVisibility(View.GONE);
        }
        refresh();
    }

    public void refresh() {
        if (!enabled) {
            return;
        }
        int selected = NoctaScreamer.getSelectedIndex();
        if (selected >= 1 && selected <= NoctaScreamer.COUNT) {
            toggle.setText("😱" + selected);
        } else {
            toggle.setText("😱");
        }
        for (int i = 0; i < options.length; i++) {
            boolean active = i == selected;
            options[i].setTextColor(active ? NoctaTheme.accent() : 0xCCFFFFFF);
            options[i].setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
    }

    public void closeChooser() {
        expanded = false;
        chooser.setVisibility(View.GONE);
        refresh();
    }
}
