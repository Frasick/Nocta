package com.exteragram.messenger.nocta;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

/** Small building blocks for the Nocta settings design. */
public final class NoctaUi {

    public static final int ACCENT = 0xFF6C8CFF;
    public static final int ACCENT_SOFT = 0xFF9DB8FF;
    public static final int CARD_COLOR = 0xCC0B1226;
    public static final int CARD_STROKE = 0x1FFFFFFF;
    public static final int TEXT_PRIMARY = 0xFFFFFFFF;
    public static final int TEXT_SECONDARY = 0xFFE4ECFF;

    private NoctaUi() {
    }

    public static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    public static GradientDrawable rounded(int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0 && strokeDp > 0f) {
            drawable.setStroke(dp(strokeDp), strokeColor);
        }
        return drawable;
    }

    public static GradientDrawable circle(int color, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        if (strokeColor != 0) {
            drawable.setStroke(dp(1f), strokeColor);
        }
        return drawable;
    }

    public static GradientDrawable gradient(int start, int end, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    public static LinearLayout makeCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10f), dp(10f), dp(10f), dp(10f));
        card.setBackground(rounded(CARD_COLOR, 30f, CARD_STROKE, 1f));
        return card;
    }

    public static View makeRow(Context context, CharSequence title, int iconRes, boolean highlighted, Runnable onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12f), 0, dp(14f), 0);
        row.setMinimumHeight(dp(64f));

        GradientDrawable content = highlighted
                ? gradient(0xFF2E4CD8, 0xFF6C8CFF, 22f)
                : rounded(0x14FFFFFF, 22f, 0x12FFFFFF, 1f);
        RippleDrawable ripple = new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, null);
        row.setBackground(ripple);
        row.setClickable(true);

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(dp(10f), dp(10f), dp(10f), dp(10f));
        icon.setBackground(highlighted ? circle(0x33FFFFFF, 0x33FFFFFF) : circle(0x332C49C8, 0x222C49C8));
        icon.setColorFilter(highlighted ? 0xFFFFFFFF : 0xFFC2D2FF);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(42f), dp(42f));
        row.addView(icon, iconLp);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(highlighted ? TEXT_PRIMARY : TEXT_SECONDARY);
        titleView.setSingleLine(true);
        titleView.setGravity(Gravity.CENTER_VERTICAL);
        titleView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(14f);
        row.addView(titleView, titleLp);

        TextView chevron = new TextView(context);
        chevron.setText("\u203A");
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 26f);
        chevron.setTypeface(AndroidUtilities.bold());
        chevron.setTextColor(highlighted ? 0xFFFFFFFF : 0xFF9DB6FF);
        chevron.setGravity(Gravity.CENTER);
        chevron.setIncludeFontPadding(false);
        LinearLayout.LayoutParams chevronLp = new LinearLayout.LayoutParams(dp(24f), dp(24f));
        row.addView(chevron, chevronLp);

        row.setOnClickListener(v -> {
            if (onClick != null) {
                onClick.run();
            }
        });
        return row;
    }

    public static View makeSectionLabel(Context context, CharSequence text) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f);
        label.setTypeface(AndroidUtilities.bold());
        label.setTextColor(0xFF7EA2FF);
        label.setIncludeFontPadding(false);
        label.setGravity(Gravity.CENTER_VERTICAL);
        return label;
    }

    public static LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64f));
        lp.topMargin = dp(4f);
        lp.bottomMargin = dp(4f);
        return lp;
    }
}
