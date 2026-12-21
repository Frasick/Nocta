/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ProfileActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Telegram-style bottom sheet for an already upgraded Nocta NFT gift.
 *
 * <p>Top: real gradient, pattern, animated model and the gift name. Below:
 * sender (avatar and clickable name), date, model, backdrop and pattern with
 * their real rarity percentages.</p>
 */
public final class NoctaNftSheet {

    private NoctaNftSheet() {
    }

    public static void show(Context context, int account, NoctaGifts.GiftRecord record, BaseFragment fragment) {
        if (context == null || record == null) {
            return;
        }
        try {
            new Session(context, account, record, fragment).show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    private static GradientDrawable rounded(int color, float radius) {
        final GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private static final class Session {
        final Context context;
        final int account;
        final NoctaGifts.GiftRecord record;
        final BaseFragment fragment;

        Dialog dialog;
        NoctaGiftCardView cardView;

        Session(Context context, int account, NoctaGifts.GiftRecord record, BaseFragment fragment) {
            this.context = context;
            this.account = account;
            this.record = record;
            this.fragment = fragment;
        }

        void show() {
            dialog = new Dialog(context, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
            final FrameLayout root = new FrameLayout(context);
            root.setClickable(true);
            root.setOnClickListener(v -> dialog.dismiss());
            if (Build.VERSION.SDK_INT >= 21) {
                root.setOnApplyWindowInsetsListener((v, insets) -> {
                    final int bottomInset = Math.max(0, insets.getSystemWindowInsetBottom());
                    // Apply once per inset value: calling setPadding on every dispatch
                    // relayouts the whole sheet and makes it visibly jump/flicker.
                    if (v.getPaddingBottom() != bottomInset) {
                        v.setPadding(0, 0, 0, bottomInset);
                    }
                    return insets;
                });
            }

            final View dim = new View(context);
            dim.setBackgroundColor(0x99030610);
            root.addView(dim,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
            final int sheetHeight = Math.min((int) (screenHeight * 0.90f), dp(720));
            final LinearLayout sheet = new LinearLayout(context);
            sheet.setOrientation(LinearLayout.VERTICAL);
            final GradientDrawable sheetBg = rounded(0xFF0A1024, dp(24));
            sheet.setBackground(sheetBg);
            sheet.setClickable(true);
            sheet.setClipChildren(false);
            sheet.setClipToPadding(false);
            final FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, sheetHeight, Gravity.BOTTOM);
            root.addView(sheet, sheetLp);

            final View handle = new View(context);
            handle.setBackground(rounded(0x44FFFFFF, dp(3)));
            sheet.addView(handle, new LinearLayout.LayoutParams(dp(40), dp(5), Gravity.CENTER_HORIZONTAL) {
                {
                    topMargin = dp(9);
                    bottomMargin = dp(4);
                }
            });

            final ScrollView scroll = new ScrollView(context);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            scroll.setFocusable(false);
            scroll.setFocusableInTouchMode(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setVerticalFadingEdgeEnabled(false);
            final LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(16), dp(8), dp(16), dp(20));
            scroll.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            final FrameLayout cardWrap = new FrameLayout(context);
            cardView = new NoctaGiftCardView(context);
            cardWrap.addView(cardView,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            cardView.setCompact(false);
            // Static card: the sheet must never animate or move under the finger.
            cardView.setAnimated(false);
            cardView.setRecord(record);
            final int cardHeight = Math.min(dp(236), Math.max(dp(180), (int) (sheetHeight * 0.40f)));
            body.addView(cardWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardHeight));

            final NoctaGifts.GiftType type = NoctaGifts.byKind(record.kind);
            final NoctaGiftAssets.Gift assetGift = NoctaGiftAssets.gift(record.kind);
            final String title = type != null ? type.name : (assetGift == null ? "" : assetGift.name);
            final TextView titleView = new TextView(context);
            titleView.setText(TextUtils.isEmpty(title) ? "NFT подарок" : title);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setTextColor(0xFFFFFFFF);
            titleView.setGravity(Gravity.CENTER);
            titleView.setMaxLines(1);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            body.addView(titleView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) {
                {
                    topMargin = dp(10);
                }
            });

            final int tier = NoctaUpgrades.bestRarity(record);
            final TextView rarityView = new TextView(context);
            rarityView.setText(record.level > 0
                    ? NoctaUpgrades.RARITY_RU[tier] + " · Ур. " + record.level
                    : NoctaUpgrades.RARITY_RU[tier]);
            rarityView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            rarityView.setTypeface(AndroidUtilities.bold());
            rarityView.setTextColor(NoctaUpgrades.RARITY_COLOR[tier]);
            rarityView.setGravity(Gravity.CENTER);
            body.addView(rarityView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) {
                {
                    topMargin = dp(4);
                    bottomMargin = dp(12);
                }
            });

            final LinearLayout table = new LinearLayout(context);
            table.setOrientation(LinearLayout.VERTICAL);
            table.setBackground(rounded(0xEE121A33, dp(18)));
            table.setPadding(dp(14), dp(8), dp(14), dp(8));
            body.addView(table, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            addSenderRow(table);
            addRow(table, "Дата", formatDate(record.ts));
            addAttributeRow(table, "Модель",
                    NoctaGifts.modelName(record.model),
                    NoctaGiftAssets.resolveModel(record.kind, record.model));
            addAttributeRow(table, "Фон",
                    NoctaGifts.backdropName(record.backdrop),
                    NoctaGiftAssets.resolveBackdrop(record.kind, record.backdrop));
            addAttributeRow(table, "Узор",
                    NoctaGifts.patternName(record.pattern),
                    NoctaGiftAssets.resolvePattern(record.kind, record.pattern));

            final TextView close = new TextView(context);
            close.setText("Закрыть");
            close.setGravity(Gravity.CENTER);
            close.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            close.setTypeface(AndroidUtilities.bold());
            close.setTextColor(0xFFFFFFFF);
            close.setBackground(rounded(0xFF3D6BFF, dp(20)));
            close.setPadding(dp(16), dp(12), dp(16), dp(12));
            close.setOnClickListener(v -> dialog.dismiss());
            body.addView(close, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) {
                {
                    topMargin = dp(14);
                }
            });

            dialog.setContentView(root);
            dialog.setCanceledOnTouchOutside(true);
            final Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(0x00000000));
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            dialog.show();
            NoctaUpgrades.log("nft sheet opened kind=" + record.kind + " level=" + record.level);
        }

        private String formatDate(long ts) {
            try {
                long millis = ts;
                if (millis > 0 && millis < 100000000000L) {
                    millis *= 1000L;
                }
                if (millis <= 0) {
                    millis = System.currentTimeMillis();
                }
                return new SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.getDefault()).format(new Date(millis));
            } catch (Throwable e) {
                return "—";
            }
        }

        private void addRow(LinearLayout table, String label, String value) {
            final LinearLayout row = row(table, label);
            final TextView valueView = new TextView(context);
            valueView.setText(TextUtils.isEmpty(value) ? "—" : value);
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            valueView.setTypeface(AndroidUtilities.bold());
            valueView.setTextColor(0xFFFFFFFF);
            valueView.setGravity(Gravity.END);
            valueView.setSingleLine(true);
            valueView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        private void addAttributeRow(LinearLayout table, String label, String fallback, NoctaGiftAssets.Model model) {
            final LinearLayout row = row(table, label);
            final TextView valueView = new TextView(context);
            valueView.setText(model == null ? fallback : model.name);
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            valueView.setTypeface(AndroidUtilities.bold());
            valueView.setTextColor(0xFFFFFFFF);
            valueView.setGravity(Gravity.END);
            valueView.setSingleLine(true);
            valueView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (model != null) {
                final TextView rarity = new TextView(context);
                rarity.setText(NoctaGiftAssets.percent(model.rarity()));
                rarity.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                rarity.setTypeface(AndroidUtilities.bold());
                rarity.setTextColor(NoctaUpgrades.RARITY_COLOR[NoctaUpgrades.tierForChance(model.rarity())]);
                rarity.setGravity(Gravity.END);
                row.addView(rarity, new LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT) {
                    {
                        leftMargin = dp(8);
                    }
                });
            }
        }

        private void addAttributeRow(LinearLayout table, String label, String fallback, NoctaGiftAssets.Pattern pattern) {
            final LinearLayout row = row(table, label);
            final TextView valueView = new TextView(context);
            valueView.setText(pattern == null ? fallback : pattern.name);
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            valueView.setTypeface(AndroidUtilities.bold());
            valueView.setTextColor(0xFFFFFFFF);
            valueView.setGravity(Gravity.END);
            valueView.setSingleLine(true);
            valueView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (pattern != null) {
                final TextView rarity = new TextView(context);
                rarity.setText(NoctaGiftAssets.percent(pattern.rarity()));
                rarity.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                rarity.setTypeface(AndroidUtilities.bold());
                rarity.setTextColor(NoctaUpgrades.RARITY_COLOR[NoctaUpgrades.tierForChance(pattern.rarity())]);
                rarity.setGravity(Gravity.END);
                row.addView(rarity, new LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT) {
                    {
                        leftMargin = dp(8);
                    }
                });
            }
        }

        private void addAttributeRow(LinearLayout table, String label, String fallback, NoctaGiftAssets.BackdropEntry entry) {
            final LinearLayout row = row(table, label);
            final TextView valueView = new TextView(context);
            valueView.setText(entry == null || entry.backdrop == null ? fallback : entry.backdrop.name);
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            valueView.setTypeface(AndroidUtilities.bold());
            valueView.setTextColor(0xFFFFFFFF);
            valueView.setGravity(Gravity.END);
            valueView.setSingleLine(true);
            valueView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (entry != null) {
                final TextView rarity = new TextView(context);
                rarity.setText(NoctaGiftAssets.percent(entry.rarity()));
                rarity.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                rarity.setTypeface(AndroidUtilities.bold());
                rarity.setTextColor(NoctaUpgrades.RARITY_COLOR[NoctaUpgrades.tierForChance(entry.rarity())]);
                rarity.setGravity(Gravity.END);
                row.addView(rarity, new LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT) {
                    {
                        leftMargin = dp(8);
                    }
                });
            }
        }

        private LinearLayout row(LinearLayout table, String label) {
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(9), 0, dp(9));
            final TextView labelView = new TextView(context);
            labelView.setText(label);
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            labelView.setTextColor(0xFF8EA2D6);
            row.addView(labelView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.34f) {
                {
                    rightMargin = dp(8);
                }
            });
            table.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return row;
        }

        private void addSenderRow(LinearLayout table) {
            final LinearLayout row = row(table, "От кого");
            NoctaGifts.ensureSenderLoaded(record);
            final TLRPC.User user = MessagesController.getInstance(account).getUser(record.from);
            final String name = NoctaGifts.senderName(record);

            final TextView avatar = new TextView(context);
            avatar.setGravity(Gravity.CENTER);
            avatar.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            avatar.setTypeface(AndroidUtilities.bold());
            avatar.setTextColor(0xFFFFFFFF);
            avatar.setText(initials(name));
            avatar.setBackground(new AvatarCircle(NoctaTheme.accent()));
            row.addView(avatar, new LinearLayout.LayoutParams(dp(34), dp(34)) {
                {
                    rightMargin = dp(10);
                }
            });

            final TextView nameView = new TextView(context);
            nameView.setText(name);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            nameView.setTypeface(AndroidUtilities.bold());
            nameView.setTextColor(0xFF9FC0FF);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            nameView.setOnClickListener(v -> openSender(user));
            row.addView(nameView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        private void openSender(TLRPC.User user) {
            try {
                if (fragment != null && record.from > 0) {
                    fragment.presentFragment(ProfileActivity.of(record.from));
                    dialog.dismiss();
                } else if (user != null && !TextUtils.isEmpty(user.username)) {
                    org.telegram.messenger.browser.Browser.openUrl(context, "https://t.me/" + user.username);
                } else if (!TextUtils.isEmpty(record.fromUsername)) {
                    org.telegram.messenger.browser.Browser.openUrl(context, "https://t.me/" + record.fromUsername);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }

        private static String initials(String name) {
            if (TextUtils.isEmpty(name)) {
                return "★";
            }
            final String[] parts = name.replace("@", "").trim().split("\\s+");
            final StringBuilder builder = new StringBuilder();
            for (String part : parts) {
                if (!part.isEmpty()) {
                    builder.append(Character.toUpperCase(part.charAt(0)));
                }
                if (builder.length() == 2) {
                    break;
                }
            }
            return builder.length() == 0 ? "★" : builder.toString();
        }
    }

    /** Simple circular avatar with two initials. */
    private static final class AvatarCircle extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String text;

        AvatarCircle(int color) {
            paint.setColor(Color.rgb(
                    (int) (Color.red(color) * 0.75f),
                    (int) (Color.green(color) * 0.75f),
                    (int) (Color.blue(color) * 0.75f)
            ));
            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTypeface(AndroidUtilities.bold());
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(14));
            this.text = "";
        }

        @Override
        public void draw(Canvas canvas) {
            final int w = getBounds().width();
            final int h = getBounds().height();
            canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, paint);
            // The TextView draws the initials on top of this background.
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.OPAQUE;
        }
    }
}
