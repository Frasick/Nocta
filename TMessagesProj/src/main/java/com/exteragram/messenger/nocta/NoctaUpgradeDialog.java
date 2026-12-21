/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Full-screen real NFT card and the animated upgrade roulette.
 *
 * <p>An upgraded collectible never opens the roulette again: it is routed to
 * the Telegram-style NFT bottom sheet with its full attribute table.</p>
 */
public final class NoctaUpgradeDialog {

    private NoctaUpgradeDialog() {
    }

    public static void show(Context context, int account, NoctaGifts.GiftRecord record, boolean canUpgrade, Runnable onChanged) {
        show(context, account, record, canUpgrade, onChanged, null);
    }

    public static void show(Context context, int account, NoctaGifts.GiftRecord record, boolean canUpgrade, Runnable onChanged, BaseFragment fragment) {
        if (context == null || record == null) {
            return;
        }
        try {
            if (!NoctaUpgrades.canUpgrade(record)) {
                NoctaNftSheet.show(context, account, record, fragment);
                return;
            }
            new Session(context, account, record, canUpgrade, onChanged, fragment).show();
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

    private static GradientDrawable roundedStroke(int fill, int strokeColor, int strokeWidth, float radius) {
        final GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setStroke(strokeWidth, strokeColor);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private static final class Session {
        final Context context;
        final int account;
        final boolean canUpgrade;
        final Runnable onChanged;
        final BaseFragment fragment;
        NoctaGifts.GiftRecord record;

        Dialog dialog;
        NoctaGiftCardView cardView;
        TextView collectibleView;
        TextView resultView;
        TextView balanceView;
        TextView spinButton;
        TextView modelValue;
        TextView modelPercent;
        TextView backdropValue;
        TextView backdropPercent;
        TextView patternValue;
        TextView patternPercent;
        ReelView reelView;
        ConfettiView confettiView;
        View flashView;
        boolean spinning;

        Session(Context context, int account, NoctaGifts.GiftRecord record, boolean canUpgrade, Runnable onChanged, BaseFragment fragment) {
            this.context = context;
            this.account = account;
            this.record = record;
            this.canUpgrade = canUpgrade;
            this.onChanged = onChanged;
            this.fragment = fragment;
        }

        void show() {
            dialog = new Dialog(context, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
            final FrameLayout root = new FrameLayout(context);

            root.addView(new NoctaBackdropView(context),
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final View dim = new View(context);
            dim.setBackgroundColor(0x77000000);
            root.addView(dim,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
            final boolean shortScreen = screenHeight < dp(700);
            final int cardHeight = shortScreen ? dp(206) : dp(252);
            final LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(14), shortScreen ? dp(10) : dp(18), dp(14), shortScreen ? dp(10) : dp(16));
            root.addView(content,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            final TextView close = new TextView(context);
            close.setText("✕");
            close.setGravity(Gravity.CENTER);
            close.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
            close.setTextColor(0xFFFFFFFF);
            close.setBackground(rounded(0x22FFFFFF, dp(18)));
            close.setOnClickListener(v -> {
                if (!spinning) {
                    dialog.dismiss();
                }
            });
            header.addView(close, new LinearLayout.LayoutParams(dp(36), dp(36)));

            final TextView title = new TextView(context);
            title.setText("Улучшение подарка");
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            title.setTypeface(AndroidUtilities.bold());
            title.setTextColor(0xFFFFFFFF);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            final LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            titleLp.leftMargin = dp(12);
            titleLp.rightMargin = dp(8);
            header.addView(title, titleLp);

            balanceView = new TextView(context);
            balanceView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            balanceView.setTypeface(AndroidUtilities.bold());
            balanceView.setTextColor(0xFFFFFFFF);
            balanceView.setGravity(Gravity.CENTER);
            balanceView.setBackground(rounded(0x22FFFFFF, dp(16)));
            balanceView.setPadding(dp(12), dp(6), dp(12), dp(6));
            header.addView(balanceView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            content.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final ScrollView scroll = new ScrollView(context);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            final LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(0, dp(10), 0, dp(4));
            scroll.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            content.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            final FrameLayout cardWrap = new FrameLayout(context);
            cardView = new NoctaGiftCardView(context);
            cardWrap.addView(cardView,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            final LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardHeight);
            cardLp.setMargins(dp(18), 0, dp(18), dp(10));
            body.addView(cardWrap, cardLp);

            collectibleView = new TextView(context);
            collectibleView.setGravity(Gravity.CENTER);
            collectibleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            collectibleView.setTypeface(AndroidUtilities.bold());
            collectibleView.setTextColor(0xFFFFFFFF);
            body.addView(collectibleView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final LinearLayout attrs = new LinearLayout(context);
            attrs.setOrientation(LinearLayout.VERTICAL);
            attrs.setBackground(rounded(0xAA0B1230, dp(16)));
            attrs.setPadding(dp(14), dp(8), dp(14), dp(8));
            final TextView[] modelRow = addAttrRow(attrs, "Модель");
            modelValue = modelRow[0];
            modelPercent = modelRow[1];
            final TextView[] backdropRow = addAttrRow(attrs, "Фон");
            backdropValue = backdropRow[0];
            backdropPercent = backdropRow[1];
            final TextView[] patternRow = addAttrRow(attrs, "Узор");
            patternValue = patternRow[0];
            patternPercent = patternRow[1];
            final LinearLayout.LayoutParams attrsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            attrsLp.setMargins(dp(4), shortScreen ? dp(4) : dp(10), dp(4), shortScreen ? dp(4) : dp(8));
            body.addView(attrs, attrsLp);

            resultView = new TextView(context);
            resultView.setGravity(Gravity.CENTER);
            resultView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            resultView.setTypeface(AndroidUtilities.bold());
            resultView.setTextColor(0xFFFFFFFF);
            resultView.setPadding(dp(6), dp(4), dp(6), dp(8));
            body.addView(resultView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final LinearLayout reelBox = new LinearLayout(context);
            reelBox.setOrientation(LinearLayout.VERTICAL);
            reelBox.setBackground(rounded(0x66080B1E, dp(20)));
            final long variants = NoctaUpgrades.variantCount(record.kind);
            final TextView reelTitle = new TextView(context);
            reelTitle.setText("РУЛЕТКА · ВАРИАНТОВ: " + NoctaGiftAssets.formatNumber(variants));
            reelTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            reelTitle.setTypeface(AndroidUtilities.bold());
            reelTitle.setLetterSpacing(0.06f);
            reelTitle.setTextColor(0xFF9AA8DA);
            reelTitle.setPadding(dp(14), shortScreen ? dp(6) : dp(10), dp(14), dp(2));
            reelBox.addView(reelTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final FrameLayout reelFrame = new FrameLayout(context);
            reelView = new ReelView(context);
            reelFrame.addView(reelView,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            final View centerFrame = new View(context);
            centerFrame.setBackground(roundedStroke(0x00000000, 0xCCFFFFFF, dp(1.5f), dp(14)));
            reelFrame.addView(centerFrame, new FrameLayout.LayoutParams(ReelView.cardWidth, ReelView.cardHeight, Gravity.CENTER));
            reelBox.addView(reelFrame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ReelView.viewHeight));
            final LinearLayout.LayoutParams reelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            reelLp.setMargins(dp(4), shortScreen ? dp(4) : dp(8), dp(4), 0);
            content.addView(reelBox, reelLp);

            spinButton = new TextView(context);
            spinButton.setGravity(Gravity.CENTER);
            spinButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            spinButton.setTypeface(AndroidUtilities.bold());
            spinButton.setTextColor(0xFFFFFFFF);
            spinButton.setPadding(dp(16), dp(14), dp(16), dp(14));
            final GradientDrawable buttonBg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xFF3D6BFF, 0xFF7B4DFF}
            );
            buttonBg.setCornerRadius(dp(18));
            spinButton.setBackground(buttonBg);
            spinButton.setOnClickListener(v -> spin());
            final LinearLayout.LayoutParams spinLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            spinLp.setMargins(dp(4), shortScreen ? dp(6) : dp(10), dp(4), 0);
            content.addView(spinButton, spinLp);

            flashView = new View(context);
            flashView.setBackgroundColor(0xFFFFFFFF);
            flashView.setAlpha(0f);
            flashView.setVisibility(View.INVISIBLE);
            root.addView(flashView,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            confettiView = new ConfettiView(context);
            confettiView.setVisibility(View.INVISIBLE);
            root.addView(confettiView,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            dialog.setContentView(root);
            dialog.setCanceledOnTouchOutside(false);
            dialog.setOnDismissListener(d -> release());
            dialog.show();
            final Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(0x00000000));
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }

            if (!canUpgrade || !NoctaUpgrades.canUpgrade(record)) {
                resultView.setText("Улучшать подарок может только его владелец.");
            } else {
                resultView.setText(NoctaUpgrades.variantSummary(record.kind));
            }
            refresh();
            setupStaticReel();
            NoctaUpgrades.log("upgrade dialog opened kind=" + record.kind + " level=" + record.level
                    + " canUpgrade=" + canUpgrade);
        }

        private TextView[] addAttrRow(LinearLayout parent, String label) {
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));

            final TextView labelView = new TextView(context);
            labelView.setText(label);
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            labelView.setTextColor(0xFF8E9BC9);
            row.addView(labelView, new LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT));

            final TextView valueView = new TextView(context);
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            valueView.setTypeface(AndroidUtilities.bold());
            valueView.setTextColor(0xFFFFFFFF);
            valueView.setSingleLine(true);
            valueView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView percentView = new TextView(context);
            percentView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            percentView.setTypeface(AndroidUtilities.bold());
            percentView.setGravity(Gravity.END);
            percentView.setSingleLine(true);
            row.addView(percentView, new LinearLayout.LayoutParams(dp(66), ViewGroup.LayoutParams.WRAP_CONTENT));

            parent.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new TextView[]{valueView, percentView};
        }

        void refresh() {
            if (record == null || cardView == null) {
                return;
            }
            cardView.setCompact(false);
            cardView.setRecord(record);

            final NoctaGiftAssets.Model model = NoctaGiftAssets.resolveModel(record.kind, record.model);
            final NoctaGiftAssets.Pattern pattern = NoctaGiftAssets.resolvePattern(record.kind, record.pattern);
            final NoctaGiftAssets.BackdropEntry backdrop = NoctaGiftAssets.resolveBackdrop(record.kind, record.backdrop);

            final float modelRarity = model == null ? 10f : model.rarityPermille / 10f;
            final float patternRarity = pattern == null ? 2f : pattern.rarityPermille / 10f;
            final float backdropRarity = backdrop == null ? 10f : backdrop.rarity();

            if (modelValue != null) {
                modelValue.setText(model == null ? NoctaGifts.modelName(record.model) : model.name);
                modelPercent.setText(NoctaGiftAssets.percent(modelRarity));
                modelPercent.setTextColor(NoctaUpgrades.RARITY_COLOR[NoctaUpgrades.tierForChance(modelRarity)]);
            }
            if (backdropValue != null) {
                backdropValue.setText(backdrop == null || backdrop.backdrop == null
                        ? NoctaGifts.backdropName(record.backdrop) : backdrop.backdrop.name);
                backdropPercent.setText(NoctaGiftAssets.percent(backdropRarity));
                backdropPercent.setTextColor(NoctaUpgrades.RARITY_COLOR[NoctaUpgrades.tierForChance(backdropRarity)]);
            }
            if (patternValue != null) {
                patternValue.setText(pattern == null ? NoctaGifts.patternName(record.pattern) : pattern.name);
                patternPercent.setText(NoctaGiftAssets.percent(patternRarity));
                patternPercent.setTextColor(NoctaUpgrades.RARITY_COLOR[NoctaUpgrades.tierForChance(patternRarity)]);
            }

            final int tier = NoctaUpgrades.bestRarity(record);
            if (collectibleView != null) {
                collectibleView.setText(record.level > 0
                        ? NoctaUpgrades.RARITY_RU[tier] + " · Ур. " + record.level
                        : NoctaUpgrades.RARITY_RU[tier]);
                collectibleView.setTextColor(NoctaUpgrades.RARITY_COLOR[tier]);
            }
            if (balanceView != null) {
                balanceView.setText("⭐ " + NoctaGiftAssets.formatNumber(NoctaGifts.stars()));
            }
            if (spinButton != null) {
                if (canUpgrade) {
                    spinButton.setEnabled(!spinning);
                    spinButton.setAlpha(spinning ? 0.6f : 1f);
                    spinButton.setText(spinning ? "Крутим…" : "Крутить · " + NoctaUpgrades.cost(record) + " ⭐");
                } else {
                    spinButton.setEnabled(false);
                    spinButton.setAlpha(0.6f);
                    spinButton.setText("Только владелец может улучшить");
                }
            }
        }

        private List<NoctaGifts.GiftRecord> buildPreviewEntries(NoctaUpgrades.Drop target, int targetIndex, int total) {
            final ArrayList<NoctaGifts.GiftRecord> entries = new ArrayList<>();
            for (int a = 0; a < total; a++) {
                NoctaUpgrades.Drop drop;
                if (a == targetIndex && target != null) {
                    drop = target;
                } else {
                    drop = NoctaUpgrades.randomCombo(record.kind);
                    if (drop == null) {
                        drop = target;
                    }
                }
                entries.add(drop == null ? record : NoctaUpgrades.apply(record, drop));
            }
            return entries;
        }

        void setupStaticReel() {
            if (reelView == null || record == null) {
                return;
            }
            if (NoctaUpgrades.variantCount(record.kind) <= 0L) {
                return;
            }
            reelView.setEntries(buildPreviewEntries(null, -1, 18));
            reelView.scrollTo(0, 0);
        }

        void spin() {
            if (spinning || !canUpgrade || record == null || !NoctaUpgrades.canUpgrade(record)) {
                return;
            }
            final int price = NoctaUpgrades.cost(record);
            final long balance = NoctaGifts.stars();
            if (balance < price) {
                resultView.setTextColor(0xFFFF5A6E);
                resultView.setText("Недостаточно Nocta Stars: нужно " + price + " ⭐, есть " + NoctaGiftAssets.formatNumber(balance));
                NoctaUpgrades.log("spin denied kind=" + record.kind + " need=" + price + " have=" + balance);
                return;
            }
            final NoctaUpgrades.Drop drop = NoctaUpgrades.spin(record);
            if (drop == null) {
                resultView.setTextColor(0xFFFF5A6E);
                resultView.setText("У этого подарка нет улучшений");
                return;
            }
            spinning = true;
            NoctaGifts.addStars(-price);
            resultView.setTextColor(0xFFFFFFFF);
            resultView.setText("Барабан крутится…");
            refresh();

            final int totalCards = 22;
            final int targetIndex = 19;
            reelView.setEntries(buildPreviewEntries(drop, targetIndex, totalCards));
            reelView.scrollTo(0, 0);
            final long duration = NoctaTheme.animations() ? 4200L : 700L;
            reelView.post(() -> reelView.start(targetIndex, duration, () -> finishSpin(drop, price)));
        }

        void finishSpin(NoctaUpgrades.Drop drop, int price) {
            final NoctaGifts.GiftRecord before = record;
            NoctaGifts.GiftRecord next = NoctaUpgrades.apply(before, drop);
            if (next != null && (next.fromName == null || next.fromName.isEmpty()
                    || next.fromUsername == null || next.fromUsername.isEmpty())) {
                final String name = next.fromName == null || next.fromName.isEmpty()
                        ? NoctaGifts.currentUserName() : next.fromName;
                final String username = next.fromUsername == null || next.fromUsername.isEmpty()
                        ? NoctaGifts.currentUserUsername() : next.fromUsername;
                next = next.withSenderInfo(name, username);
            }
            final NoctaGifts.GiftRecord upgraded = next;
            record = upgraded;
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            NoctaGifts.storeUpgraded(before, upgraded);
            if (selfId > 0) {
                NoctaGifts.applyUpgradedRecord(selfId, upgraded);
                publish(selfId, upgraded);
            }
            spinning = false;
            flash(drop.color());
            if (confettiView != null) {
                confettiView.burst(new int[]{
                        drop.color(), 0xFFFFFFFF, 0xFFFFD54F,
                        0xFF4FC3F7, 0xFFFF6E9C, 0xFF7CFFB2
                });
            }
            resultView.setTextColor(drop.color());
            resultView.setText("Выпало: " + drop.typeName() + " — " + drop.name
                    + " (" + drop.rarityName() + ", " + drop.chanceLabel() + ")");
            final String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            NoctaUpgrades.remember(stamp + " spin kind=" + upgraded.kind + " level=" + upgraded.level
                    + " drop=" + drop.token() + " price=" + price + " owner=" + selfId);
            refresh();
            if (onChanged != null) {
                onChanged.run();
            }
            dialog.dismiss();
        }

        void flash(int color) {
            if (flashView == null) {
                return;
            }
            flashView.animate().cancel();
            flashView.setBackgroundColor(color | 0xFF000000);
            flashView.setVisibility(View.VISIBLE);
            flashView.setAlpha(0f);
            flashView.animate()
                    .alpha(0.82f)
                    .setDuration(90L)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> flashView.animate()
                            .alpha(0f)
                            .setDuration(340L)
                            .withEndAction(() -> flashView.setVisibility(View.INVISIBLE))
                            .start())
                    .start();
        }

        void release() {
            if (cardView != null) {
                cardView.release();
            }
            if (reelView != null) {
                reelView.release();
            }
            if (confettiView != null) {
                confettiView.release();
            }
        }

        void publish(final long ownerId, final NoctaGifts.GiftRecord upgraded) {
            final Thread thread = new Thread(() -> {
                final String error = NoctaProxy.upgradeGift(ownerId, upgraded.toJson());
                if (error == null) {
                    NoctaProxy.pingUpdated("gifts");
                }
                NoctaUpgrades.log((error == null ? "published upgrade " : "publish failed ")
                        + "owner=" + ownerId + " kind=" + upgraded.kind + " level=" + upgraded.level
                        + (error == null ? "" : " err=" + error));
            }, "NoctaUpgradePublish");
            thread.setDaemon(true);
            thread.start();
        }
    }

    /** Full horizontal reel built from real NoctaGiftCardView cards. */
    private static final class ReelView extends ViewGroup {
        static final int cardWidth = dp(84);
        static final int cardHeight = dp(112);
        static final int cardGap = dp(8);
        static final int viewHeight = dp(124);
        static final int cell = cardWidth + cardGap;

        private ValueAnimator animator;

        ReelView(Context context) {
            super(context);
            setClipChildren(true);
            setClipToPadding(true);
        }

        void setEntries(List<NoctaGifts.GiftRecord> entries) {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            release();
            if (entries == null) {
                return;
            }
            for (NoctaGifts.GiftRecord entry : entries) {
                final NoctaGiftCardView card = new NoctaGiftCardView(getContext());
                card.setCompact(true);
                // Static thumbnails keep the reel smooth on weak phones.
                card.setAnimated(false);
                card.setRecord(entry);
                addView(card);
            }
            requestLayout();
        }

        void release() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            for (int a = 0; a < getChildCount(); a++) {
                final View child = getChildAt(a);
                if (child instanceof NoctaGiftCardView) {
                    ((NoctaGiftCardView) child).release();
                }
            }
            removeAllViews();
        }

        void start(int targetIndex, long duration, Runnable onEnd) {
            if (getWidth() <= 0) {
                post(() -> start(targetIndex, duration, onEnd));
                return;
            }
            final int target = targetIndex * cell;
            final int startScroll = Math.min(getScrollX(), target);
            if (animator != null) {
                animator.cancel();
            }
            if (!NoctaTheme.animations()) {
                scrollTo(target, 0);
                if (onEnd != null) {
                    onEnd.run();
                }
                return;
            }
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(duration);
            animator.setInterpolator(new PathInterpolator(0.12f, 0.72f, 0.08f, 1f));
            animator.addUpdateListener(a -> {
                final float p = (float) a.getAnimatedValue();
                scrollTo(Math.round(startScroll + (target - startScroll) * p), 0);
            });
            animator.addListener(new AnimatorListenerAdapter() {
                private boolean finished;

                @Override
                public void onAnimationEnd(Animator animation) {
                    if (finished) {
                        return;
                    }
                    finished = true;
                    scrollTo(target, 0);
                    if (onEnd != null) {
                        onEnd.run();
                    }
                }
            });
            animator.start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            for (int a = 0; a < getChildCount(); a++) {
                getChildAt(a).measure(
                        MeasureSpec.makeMeasureSpec(cardWidth, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(cardHeight, MeasureSpec.EXACTLY)
                );
            }
            setMeasuredDimension(width, resolveSize(viewHeight, heightMeasureSpec));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            final int width = getWidth();
            final int height = getHeight();
            final int start = width / 2 - cardWidth / 2;
            final int top = (height - cardHeight) / 2;
            for (int a = 0; a < getChildCount(); a++) {
                final View child = getChildAt(a);
                final int left = start + a * cell;
                child.layout(left, top, left + cardWidth, top + cardHeight);
            }
        }
    }

    /** Lightweight confetti burst drawn above the dialog. */
    private static final class ConfettiView extends View {
        private static final int COUNT = 130;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float[] startX = new float[COUNT];
        private final float[] startY = new float[COUNT];
        private final float[] velX = new float[COUNT];
        private final float[] velY = new float[COUNT];
        private final float[] size = new float[COUNT];
        private final float[] rotation = new float[COUNT];
        private final float[] rotationSpeed = new float[COUNT];
        private final int[] colors = new int[COUNT];
        private float progress;
        private float durationSeconds = 1.9f;
        private ValueAnimator animator;

        ConfettiView(Context context) {
            super(context);
            setClickable(false);
            setFocusable(false);
        }

        void burst(int[] palette) {
            final int w = getWidth();
            final int h = getHeight();
            if (w <= 0 || h <= 0) {
                post(() -> burst(palette));
                return;
            }
            final Random random = new Random();
            for (int a = 0; a < COUNT; a++) {
                startX[a] = w * 0.5f + (random.nextFloat() - 0.5f) * w * 0.55f;
                startY[a] = h * 0.44f + (random.nextFloat() - 0.5f) * h * 0.12f;
                final double angle = -Math.PI * (0.15 + random.nextDouble() * 0.7);
                final float speed = dp(190) + random.nextFloat() * dp(420);
                velX[a] = (float) (Math.cos(angle) * speed) + (random.nextFloat() - 0.5f) * dp(180);
                velY[a] = (float) (Math.sin(angle) * speed) - dp(120);
                size[a] = dp(4) + random.nextFloat() * dp(8);
                rotation[a] = random.nextFloat() * 360f;
                rotationSpeed[a] = (random.nextFloat() - 0.5f) * 900f;
                colors[a] = palette[random.nextInt(palette.length)];
            }
            progress = 0f;
            durationSeconds = NoctaTheme.animations() ? 1.9f : 0.35f;
            setVisibility(View.VISIBLE);
            if (animator != null) {
                animator.cancel();
            }
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration((long) (durationSeconds * 1000f));
            animator.setInterpolator(new DecelerateInterpolator(1.4f));
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    setVisibility(View.INVISIBLE);
                }
            });
            animator.start();
        }

        void release() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (getVisibility() != View.VISIBLE || progress <= 0f) {
                return;
            }
            final float time = progress * durationSeconds;
            final float gravity = dp(760);
            final int alphaBase = (int) (255 * Math.max(0f, 1f - progress * 0.9f));
            for (int a = 0; a < COUNT; a++) {
                final float x = startX[a] + velX[a] * time;
                final float y = startY[a] + velY[a] * time + 0.5f * gravity * time * time;
                if (y > getHeight() + dp(30) || x < -dp(30) || x > getWidth() + dp(30)) {
                    continue;
                }
                final float s = size[a];
                paint.setColor(colors[a]);
                paint.setAlpha(alphaBase);
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(rotation[a] + rotationSpeed[a] * time);
                rect.set(-s * 0.5f, -s * 0.28f, s * 0.5f, s * 0.28f);
                canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, paint);
                canvas.restore();
            }
        }
    }
}
