/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.github;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.Locale;

/** Card with the GitHub contribution graph, shown in your own profile. */
public class GithubContributionsCard extends LinearLayout {

    private final TextView titleView;
    private final TextView refreshView;
    private final TextView summaryView;
    private final Grid grid;

    public GithubContributionsCard(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

        titleView = new TextView(context);
        titleView.setTextSize(15);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));

        refreshView = new TextView(context);
        refreshView.setTextSize(13);
        refreshView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        refreshView.setText(LocaleController.getString(R.string.NoctaGithubRefresh));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        header.addView(refreshView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        grid = new Grid(context);
        addView(grid, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 8f, 0f, 0f));

        summaryView = new TextView(context);
        summaryView.setTextSize(12);
        summaryView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        addView(summaryView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 6f, 0f, 0f));
    }

    public void setOnRefreshClick(final Runnable runnable) {
        refreshView.setOnClickListener(v -> {
            if (runnable != null) {
                runnable.run();
            }
        });
    }

    public void set(GithubContributions.Snapshot snapshot) {
        if (snapshot == null) {
            titleView.setText(LocaleController.getString(R.string.NoctaGithub));
            grid.setLevels(new int[0]);
            summaryView.setText(LocaleController.getString(R.string.NoctaGithubEmpty));
            return;
        }
        titleView.setText("GitHub · @" + snapshot.username);
        grid.setLevels(snapshot.levels);
        summaryView.setText(LocaleController.formatString(
                R.string.NoctaGithubYear,
                String.format(Locale.US, "%,d", snapshot.total)
        ));
    }

    private static class Grid extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int[] levels = new int[0];

        Grid(Context context) {
            super(context);
        }

        void setLevels(int[] value) {
            levels = value;
            requestLayout();
            invalidate();
        }

        private float gap() {
            return AndroidUtilities.dpf2(2f);
        }

        private float cellSize(int width, int weeks) {
            float gap = gap();
            return Math.max(1f, (width - getPaddingLeft() - getPaddingRight() - gap * (weeks - 1)) / weeks);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int weeks = Math.max(1, (levels.length + 6) / 7);
            float cell = cellSize(width, weeks);
            int height = (int) (cell * 7 + gap() * 6);
            setMeasuredDimension(width, height);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (levels.length == 0) {
                return;
            }
            int weeks = (levels.length + 6) / 7;
            float cell = cellSize(getWidth(), weeks);
            float gap = gap();
            float radius = AndroidUtilities.dpf2(1.5f);
            for (int i = 0; i < levels.length; i++) {
                int column = i / 7;
                int row = i % 7;
                float x = getPaddingLeft() + column * (cell + gap);
                float y = getPaddingTop() + row * (cell + gap);
                rect.set(x, y, x + cell, y + cell);
                paint.setColor(colorFor(levels[i]));
                canvas.drawRoundRect(rect, radius, radius, paint);
            }
        }

        private int colorFor(int level) {
            boolean dark = Theme.isCurrentThemeDark();
            switch (Math.max(0, Math.min(4, level))) {
                case 0:
                    return dark ? 0xFF2D333B : 0xFFEBEDF0;
                case 1:
                    return dark ? 0xFF0E4429 : 0xFF9BE9A8;
                case 2:
                    return dark ? 0xFF006D32 : 0xFF40C463;
                case 3:
                    return dark ? 0xFF26A641 : 0xFF30A14E;
                default:
                    return dark ? 0xFF39D353 : 0xFF216E39;
            }
        }
    }
}
