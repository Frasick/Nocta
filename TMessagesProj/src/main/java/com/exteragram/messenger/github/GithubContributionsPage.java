/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.github;

import android.content.Context;
import android.text.TextUtils;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * The GitHub contributions tab of the own profile: the card of the profile page over the whole tab,
 * so the graph gets the full width instead of a single row.
 */
public class GithubContributionsPage extends FrameLayout implements GithubContributions.Callback {

    private final ScrollView scrollView;
    private final GithubContributionsCard card;
    private int topInset = -1;

    public GithubContributionsPage(Context context) {
        super(context);
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

        scrollView = new ScrollView(context);
        scrollView.setClipToPadding(false);
        scrollView.setVerticalScrollBarEnabled(false);
        addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        final LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        card = new GithubContributionsCard(context);
        card.setOnRefreshClick(this::refresh);
        content.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final GithubContributions.Snapshot cached = GithubContributions.INSTANCE.cached();
        card.set(cached);
        if (cached == null) {
            refresh();
        }
    }

    /** The top of the tabs of the profile: the card starts under them. */
    public void setTopInset(int value) {
        if (topInset == value) {
            return;
        }
        topInset = value;
        scrollView.setPadding(0, value + AndroidUtilities.dp(6), 0, AndroidUtilities.dp(24));
    }

    private void refresh() {
        final String nickname = ExteraConfig.getGithubUsername();
        if (TextUtils.isEmpty(nickname)) {
            card.set(null);
            return;
        }
        GithubContributions.INSTANCE.refresh(nickname, true, this);
    }

    @Override
    public void onResult(GithubContributions.Snapshot snapshot) {
        card.set(snapshot);
    }
}
