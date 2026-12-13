/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.reactions;

import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

/** Two small dialogs to pick the range and the speed, then a progress dialog. */
public class NoctaReactionsUi {

    private static final int[] RANGES = {500, 2000, 0};
    private static final int[] DELAYS = {1000, 400, 150};

    public static void show(ChatActivity activity) {
        if (activity == null || activity.getParentActivity() == null) {
            return;
        }
        final long dialogId = activity.getDialogId();
        if (dialogId == 0) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity.getParentActivity(), activity.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.NoctaClearReactions));
        builder.setMessage(LocaleController.getString(R.string.NoctaClearReactionsInfo));
        builder.setItems(new CharSequence[]{
                LocaleController.getString(R.string.NoctaClearReactions500),
                LocaleController.getString(R.string.NoctaClearReactions2000),
                LocaleController.getString(R.string.NoctaClearReactionsAll)
        }, (dialog, which) -> {
            dialog.dismiss();
            showSpeed(activity, RANGES[which]);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        activity.showDialog(builder.create());
    }

    private static void showSpeed(ChatActivity activity, int range) {
        if (activity.getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity.getParentActivity(), activity.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.NoctaClearReactionsSpeed));
        builder.setItems(new CharSequence[]{
                LocaleController.getString(R.string.NoctaClearReactionsSlow),
                LocaleController.getString(R.string.NoctaClearReactionsNormal),
                LocaleController.getString(R.string.NoctaClearReactionsFast)
        }, (dialog, which) -> {
            dialog.dismiss();
            start(activity, range, DELAYS[which]);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        activity.showDialog(builder.create());
    }

    private static void start(final ChatActivity activity, final int range, final int delay) {
        if (activity.getParentActivity() == null) {
            return;
        }
        final AlertDialog[] holder = new AlertDialog[1];
        final TextView status = new TextView(activity.getParentActivity());
        status.setTextSize(14);
        status.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, activity.getResourceProvider()));
        status.setText(LocaleController.getString(R.string.NoctaClearReactionsScanning));

        final ProgressBar bar = new ProgressBar(activity.getParentActivity(), null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(range > 0 ? range : 5000);

        LinearLayout layout = new LinearLayout(activity.getParentActivity());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(24);
        layout.setPadding(pad, AndroidUtilities.dp(8), pad, 0);
        layout.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        layout.addView(bar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 12f, 0f, 0f));

        final NoctaReactionsCleaner cleaner = new NoctaReactionsCleaner(
                activity.getCurrentAccount(), activity.getDialogId(), range, delay,
                new NoctaReactionsCleaner.Listener() {
                    @Override
                    public void onProgress(int scanned, int cleared, boolean clearing) {
                        bar.setProgress(Math.min(bar.getMax(), clearing ? scanned : scanned));
                        status.setText(LocaleController.getString(clearing
                                ? R.string.NoctaClearReactionsClearing
                                : R.string.NoctaClearReactionsScanning) + " " + scanned + " · " + cleared);
                    }

                    @Override
                    public void onDone(int scanned, int cleared, boolean cancelled) {
                        AlertDialog dialog = holder[0];
                        holder[0] = null;
                        if (dialog != null && dialog.isShowing()) {
                            dialog.dismiss();
                        }
                        if (activity.getParentActivity() == null) {
                            return;
                        }
                        BulletinFactory.of(activity)
                                .createSimpleBulletin(
                                        LocaleController.getString(cleared > 0
                                                ? R.string.NoctaClearReactionsDone
                                                : R.string.NoctaClearReactionsNothing),
                                        String.valueOf(cleared))
                                .show();
                    }
                });

        AlertDialog.Builder builder = new AlertDialog.Builder(activity.getParentActivity(), activity.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.NoctaClearReactions));
        builder.setView(layout);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), (dialog, which) -> {
            cleaner.cancel();
            dialog.dismiss();
        });
        AlertDialog dialog = builder.create();
        dialog.setOnDismissListener(d -> cleaner.cancel());
        holder[0] = dialog;
        activity.showDialog(dialog);
        cleaner.start();
    }
}
