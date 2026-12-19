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
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * NFT upgrade card: tap a Nocta gift in a profile (or in the gift screen) and
 * the roulette opens. A spin is paid with Nocta Stars, the dropped trait is
 * saved into the gift record and published to the shared state so all Nocta
 * users see the upgraded gift.
 */
public final class NoctaUpgradeDialog {

    private NoctaUpgradeDialog() {
    }

    public static void show(Context context, int account, NoctaGifts.GiftRecord record, boolean canUpgrade, Runnable onChanged) {
        if (context == null || record == null) {
            return;
        }
        try {
            new Session(context, account, record, canUpgrade, onChanged).show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    private static final class Session {
        final Context context;
        final int account;
        final boolean canUpgrade;
        final Runnable onChanged;
        NoctaGifts.GiftRecord record;

        final TextView preview;
        final TextView traitsView;
        final TextView balanceView;
        final TextView reelView;
        final TextView resultView;
        AlertDialog dialog;
        Button spinButton;
        boolean spinning;

        Session(Context context, int account, NoctaGifts.GiftRecord record, boolean canUpgrade, Runnable onChanged) {
            this.context = context;
            this.account = account;
            this.record = record;
            this.canUpgrade = canUpgrade;
            this.onChanged = onChanged;

            preview = new TextView(context);
            preview.setGravity(Gravity.CENTER);
            preview.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            preview.setTypeface(AndroidUtilities.bold());
            preview.setPadding(dp(12), dp(14), dp(12), dp(14));

            reelView = new TextView(context);
            reelView.setGravity(Gravity.CENTER);
            reelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            reelView.setTypeface(AndroidUtilities.bold());
            reelView.setPadding(dp(8), dp(10), dp(8), dp(10));

            traitsView = new TextView(context);
            traitsView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            traitsView.setLineSpacing(dp(2), 1f);
            traitsView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));

            resultView = new TextView(context);
            resultView.setGravity(Gravity.CENTER);
            resultView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            resultView.setTypeface(AndroidUtilities.bold());

            balanceView = new TextView(context);
            balanceView.setGravity(Gravity.CENTER);
            balanceView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            balanceView.setTextColor(Theme.getColor(Theme.key_dialogTextBlue));
        }

        void show() {
            final LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(dp(18), dp(6), dp(18), dp(2));
            container.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 10f));
            container.addView(reelView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 8f));
            container.addView(traitsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 8f));
            container.addView(resultView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 8f));
            container.addView(balanceView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 4f));

            final AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle("Nocta NFT upgrade");
            builder.setView(container);
            builder.setPositiveButton(canUpgrade ? spinLabel() : "OK", null);
            builder.setNegativeButton("Закрыть", null);
            dialog = builder.create();
            dialog.setOnShowListener(d -> {
                spinButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
                if (canUpgrade) {
                    spinButton.setOnClickListener(v -> spin());
                } else {
                    spinButton.setOnClickListener(v -> dialog.dismiss());
                }
                refresh();
            });
            dialog.show();
            NoctaUpgrades.log("upgrade dialog opened kind=" + record.kind + " level=" + record.level
                    + " canUpgrade=" + canUpgrade);
        }

        String spinLabel() {
            return "Крутить · " + NoctaUpgrades.cost(record) + " ⭐";
        }

        void refresh() {
            final NoctaGifts.GiftType type = NoctaGifts.byKind(record.kind);
            final NoctaGifts.Backdrop bd = NoctaGifts.backdropByKey(record.backdrop);
            final NoctaGifts.Pattern pat = NoctaGifts.patternByKey(record.pattern);
            final GradientDrawable background = NoctaTheme.gradient(bd.center, bd.edge, dp(18));
            preview.setBackground(background);
            preview.setTextColor(bd.text);
            final String glyph = pat.glyph == null || pat.glyph.isEmpty() ? "" : pat.glyph + "  ";
            preview.setText((type == null ? "🎁" : type.emoji) + "  " + (type == null ? record.kind : type.name)
                    + "\n" + glyph + bd.name + " · " + NoctaGifts.patternName(record.pattern));
            traitsView.setText(NoctaUpgrades.summary(record));
            balanceView.setText("Nocta Stars: " + NoctaGifts.stars() + " ⭐");
            if (spinButton != null) {
                spinButton.setText(canUpgrade ? spinLabel() : "OK");
            }
            if (!canUpgrade) {
                reelView.setText("Улучшать подарок может только его владелец.");
                reelView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            } else if (!spinning && (resultView.getText() == null || resultView.getText().length() == 0)) {
                reelView.setText("Рулетка: " + NoctaUpgrades.drops(record.kind).size()
                        + " улучшений · следующий спин " + NoctaUpgrades.cost(record) + " ⭐");
                reelView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            }
        }

        void spin() {
            if (spinning || !canUpgrade) {
                return;
            }
            final int price = NoctaUpgrades.cost(record);
            final long balance = NoctaGifts.stars();
            if (balance < price) {
                resultView.setTextColor(Theme.getColor(Theme.key_text_RedRegular));
                resultView.setText("Недостаточно Nocta Stars: нужно " + price + " ⭐, есть " + balance);
                NoctaUpgrades.log("spin denied kind=" + record.kind + " need=" + price + " have=" + balance);
                return;
            }
            final NoctaUpgrades.Drop drop = NoctaUpgrades.spin(record.kind, record.level);
            if (drop == null) {
                resultView.setTextColor(Theme.getColor(Theme.key_text_RedRegular));
                resultView.setText("У этого подарка нет улучшений");
                return;
            }
            spinning = true;
            NoctaGifts.addStars(-price);
            resultView.setText("");
            refreshBalance();
            final List<NoctaUpgrades.Drop> all = NoctaUpgrades.drops(record.kind);
            final int duration = NoctaTheme.animations() ? 1100 : 150;
            final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(duration);
            animator.setInterpolator(new DecelerateInterpolator());
            final long started = System.currentTimeMillis();
            final int[] lastShown = {-1};
            final int[] step = {0};
            animator.addUpdateListener(a -> {
                final float p = (float) a.getAnimatedValue();
                if (p < 0.85f && !all.isEmpty()) {
                    final int index = (int) ((System.currentTimeMillis() - started) / Math.max(40L, duration / 16));
                    if (index != lastShown[0]) {
                        lastShown[0] = index;
                        final NoctaUpgrades.Drop shown = all.get(Math.abs(index) % all.size());
                        showReel(shown);
                    }
                }
                step[0]++;
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    finishSpin(drop, price);
                }
            });
            animator.start();
        }

        void refreshBalance() {
            balanceView.setText("Nocta Stars: " + NoctaGifts.stars() + " ⭐");
        }

        void showReel(NoctaUpgrades.Drop drop) {
            reelView.setText(drop.typeName() + ": " + drop.name + " · " + NoctaUpgrades.RARITY[drop.rarity]);
            reelView.setTextColor(NoctaUpgrades.RARITY_COLOR[drop.rarity]);
            reelView.setBackground(NoctaTheme.gradient(0x33FFFFFF, 0x11000000, dp(12)));
        }

        void finishSpin(NoctaUpgrades.Drop drop, int price) {
            final NoctaGifts.GiftRecord before = record;
            final NoctaGifts.GiftRecord upgraded = NoctaUpgrades.apply(before, drop);
            record = upgraded;
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            NoctaGifts.storeUpgraded(before, upgraded);
            if (selfId > 0) {
                NoctaGifts.applyUpgradedRecord(selfId, upgraded);
                publish(selfId, upgraded);
            }
            spinning = false;
            showReel(drop);
            resultView.setTextColor(NoctaUpgrades.RARITY_COLOR[drop.rarity]);
            resultView.setText("Выпало: " + drop.typeName() + " — " + drop.name
                    + " (" + NoctaUpgrades.RARITY[drop.rarity] + ")");
            final String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            NoctaUpgrades.remember(stamp + " spin kind=" + upgraded.kind + " level=" + upgraded.level
                    + " drop=" + drop.token() + " price=" + price + " owner=" + selfId);
            refresh();
            if (onChanged != null) {
                onChanged.run();
            }
        }

        void publish(final long ownerId, final NoctaGifts.GiftRecord upgraded) {
            final Thread thread = new Thread(() -> {
                final String error = NoctaProxy.upgradeGift(ownerId, upgraded.toJson());
                if (error != null) {
                    NoctaUpgrades.log("publish failed owner=" + ownerId + " kind=" + upgraded.kind
                            + " level=" + upgraded.level + " err=" + error);
                } else {
                    NoctaUpgrades.log("published upgrade owner=" + ownerId + " kind=" + upgraded.kind
                            + " level=" + upgraded.level);
                }
            }, "NoctaUpgradePublish");
            thread.setDaemon(true);
            thread.start();
        }
    }
}
