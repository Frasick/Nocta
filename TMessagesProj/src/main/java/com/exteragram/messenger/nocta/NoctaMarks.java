/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;

/**
 * Marks Nocta draws itself: the crescent on a deleted message, badge pills and
 * the visual fake Premium pill. Badge and fake Premium always sit side by side
 * with a gap, so they never cover each other or Telegram status icons.
 */
public final class NoctaMarks {

    private static final int MAX_LABEL_LENGTH = 12;
    private static final int PREM_BG = 0xFF7B61FF;
    private static final int PREM_FG = 0xFFFFFFFF;
    private static final NoctaRanks.Badge PREM_BADGE = new NoctaRanks.Badge(0, "PREM", PREM_BG, PREM_FG);

    private static Drawable crescent;
    private static final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF badgeRect = new RectF();
    private static final Rect badgeBounds = new Rect();

    static {
        badgeTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
        badgeTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    private NoctaMarks() {
    }

    public static boolean isDeletedMarked(MessageObject object) {
        return object != null && object.messageOwner != null && object.deleted
                && object.getId() > 0 && ExteraConfig.getShowDeletedMessages();
    }

    private static long senderIdOf(MessageObject object) {
        long senderId = object.getSenderId();
        if (senderId == 0) {
            if (object.messageOwner.peer_id != null && object.messageOwner.peer_id.user_id != 0) {
                senderId = object.messageOwner.peer_id.user_id;
            } else if (object.isOutOwner()) {
                senderId = UserConfig.getInstance(object.currentAccount).getClientUserId();
            }
        }
        return senderId;
    }

    public static NoctaRanks.Badge badgeFor(MessageObject object) {
        if (object == null || object.messageOwner == null) {
            return null;
        }
        return NoctaRanks.badgeOf(senderIdOf(object));
    }

    public static NoctaRanks.Badge badgeForDialog(long dialogId) {
        return dialogId > 0 ? NoctaRanks.badgeOf(dialogId) : null;
    }

    public static boolean premiumFor(MessageObject object) {
        if (object == null || object.messageOwner == null) {
            return false;
        }
        return NoctaGifts.isFakePremium(senderIdOf(object));
    }

    public static boolean premiumForDialog(long dialogId) {
        return dialogId > 0 && NoctaGifts.isFakePremium(dialogId);
    }

    private static String labelOf(NoctaRanks.Badge badge) {
        String label = badge == null || badge.label == null ? "" : badge.label.trim();
        if (label.isEmpty()) {
            label = "VIP";
        }
        if (label.length() > MAX_LABEL_LENGTH) {
            label = label.substring(0, MAX_LABEL_LENGTH);
        }
        return label;
    }

    private static Drawable getCrescent() {
        if (crescent == null) {
            try {
                final Drawable drawable = ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.ic_nocta_row);
                if (drawable != null) {
                    final Drawable wrapped = DrawableCompat.wrap(drawable.mutate());
                    DrawableCompat.setTint(wrapped, 0xFF8A79FF);
                    crescent = wrapped;
                }
            } catch (Throwable ignore) {
            }
        }
        return crescent;
    }

    public static void drawDeletedMark(Canvas canvas, int right, int bottom, int alpha) {
        final Drawable drawable = getCrescent();
        if (drawable == null) {
            return;
        }
        final int size = AndroidUtilities.dp(13);
        final int padding = AndroidUtilities.dp(6);
        drawable.setBounds(right - size - padding, bottom - size - padding, right - padding, bottom - padding);
        drawable.setAlpha(Math.max(0, Math.min(255, alpha)));
        drawable.draw(canvas);
    }

    public static float badgeWidth(NoctaRanks.Badge badge) {
        return badge == null ? 0f : widthOf(labelOf(badge));
    }

    public static float marksWidth(NoctaRanks.Badge badge, boolean premium) {
        float width = 0f;
        if (badge != null) {
            width += badgeWidth(badge);
        }
        if (premium) {
            if (width > 0f) {
                width += AndroidUtilities.dp(3);
            }
            width += badgeWidth(PREM_BADGE);
        }
        return width;
    }

    private static float widthOf(String label) {
        badgeTextPaint.setTextSize(AndroidUtilities.dp(8.5f));
        return badgeTextPaint.measureText(label) + AndroidUtilities.dp(11);
    }

    public static float badgeHeight() {
        return AndroidUtilities.dp(14);
    }

    public static void drawBadge(Canvas canvas, float x, float centerY, NoctaRanks.Badge badge, float alpha) {
        if (badge == null) {
            return;
        }
        final int alphaInt = (int) (255 * Math.max(0f, Math.min(1f, alpha)));
        if (alphaInt <= 8) {
            return;
        }
        final String label = labelOf(badge);
        final float height = badgeHeight();
        final float width = widthOf(label);
        badgePaint.setColor(badge.background);
        badgePaint.setAlpha(alphaInt);
        badgeRect.set(x, centerY - height / 2f, x + width, centerY + height / 2f);
        canvas.drawRoundRect(badgeRect, height / 2f, height / 2f, badgePaint);

        badgeTextPaint.setColor(badge.text);
        badgeTextPaint.setAlpha(alphaInt);
        badgeTextPaint.setTextSize(AndroidUtilities.dp(8.5f));
        final Paint.FontMetrics metrics = badgeTextPaint.getFontMetrics();
        final float textY = centerY - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(label, x + width / 2f, textY, badgeTextPaint);
    }

    public static void drawMarks(Canvas canvas, float x, float centerY, NoctaRanks.Badge badge, boolean premium, float alpha) {
        float left = x;
        if (badge != null) {
            drawBadge(canvas, left, centerY, badge, alpha);
            left += badgeWidth(badge);
        }
        if (premium) {
            if (badge != null) {
                left += AndroidUtilities.dp(3);
            }
            drawBadge(canvas, left, centerY, PREM_BADGE, alpha);
        }
    }

    public static Drawable getBadgeDrawable(NoctaRanks.Badge badge) {
        return badge == null ? null : new BadgeDrawable(badge, false);
    }

    public static Drawable getMarksDrawable(NoctaRanks.Badge badge, boolean premium) {
        return badge == null && !premium ? null : new BadgeDrawable(badge, premium);
    }

    private static final class BadgeDrawable extends Drawable {
        private final NoctaRanks.Badge badge;
        private final boolean premium;
        private int alpha = 255;

        BadgeDrawable(NoctaRanks.Badge badge, boolean premium) {
            this.badge = badge;
            this.premium = premium;
        }

        @Override
        public void draw(Canvas canvas) {
            badgeBounds.set(getBounds());
            if (badgeBounds.isEmpty()) {
                return;
            }
            final float width = marksWidth(badge, premium);
            drawMarks(canvas, badgeBounds.left + (badgeBounds.width() - width) / 2f,
                    badgeBounds.centerY(), badge, premium, alpha / 255f);
        }

        @Override
        public int getIntrinsicWidth() {
            return Math.round(marksWidth(badge, premium));
        }

        @Override
        public int getIntrinsicHeight() {
            return Math.round(badgeHeight());
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
