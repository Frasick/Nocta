/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.graphics.Canvas;
import android.graphics.Paint;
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
 * Small marks Nocta draws itself: the crescent on a deleted message and the
 * admin / vip badges next to a sender name.
 */
public final class NoctaMarks {

    private static final int ADMIN_BACKGROUND = 0xFFD64545;
    private static final int ADMIN_TEXT = 0xFFFFFFFF;
    private static final int VIP_BACKGROUND = 0xFFE3B341;
    private static final int VIP_TEXT = 0xFF2B1D00;

    private static Drawable crescent;
    private static final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF badgeRect = new RectF();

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

    public static int rankFor(MessageObject object) {
        if (object == null || object.messageOwner == null) {
            return NoctaRanks.RANK_NONE;
        }
        long senderId = object.getSenderId();
        if (senderId == 0) {
            // Private chats and some outgoing messages arrive without from_id.
            if (object.messageOwner.peer_id != null && object.messageOwner.peer_id.user_id != 0) {
                senderId = object.messageOwner.peer_id.user_id;
            } else if (object.isOutOwner()) {
                senderId = UserConfig.getInstance(object.currentAccount).getClientUserId();
            }
        }
        return NoctaRanks.rankOf(senderId);
    }

    /** Rank of a dialog row in the chat list; only user dialogs can carry a mark. */
    public static int rankOfDialog(long dialogId) {
        return dialogId > 0 ? NoctaRanks.rankOf(dialogId) : NoctaRanks.RANK_NONE;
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

    /** A small crescent in the bottom corner of a deleted message. */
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

    /** Red "A" for the admin, gold "V" for vip. */
    public static void drawBadge(Canvas canvas, float x, float centerY, int rank, float alpha) {
        if (rank == NoctaRanks.RANK_NONE) {
            return;
        }
        final int color = (int) (255 * Math.max(0f, Math.min(1f, alpha)));
        if (color <= 10) {
            return;
        }
        final float height = AndroidUtilities.dp(13);
        final float width = AndroidUtilities.dp(13);
        final boolean admin = rank == NoctaRanks.RANK_ADMIN;
        badgePaint.setColor(admin ? ADMIN_BACKGROUND : VIP_BACKGROUND);
        badgePaint.setAlpha(color);
        if (admin) {
            badgeRect.set(x, centerY - height / 2f, x + width, centerY + height / 2f);
            canvas.drawRoundRect(badgeRect, AndroidUtilities.dp(3.5f), AndroidUtilities.dp(3.5f), badgePaint);
        } else {
            canvas.drawCircle(x + width / 2f, centerY, height / 2f, badgePaint);
        }
        badgeTextPaint.setColor(admin ? ADMIN_TEXT : VIP_TEXT);
        badgeTextPaint.setAlpha(color);
        badgeTextPaint.setTextSize(AndroidUtilities.dp(9));
        final Paint.FontMetrics metrics = badgeTextPaint.getFontMetrics();
        final float textY = centerY - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(admin ? "A" : "V", x + width / 2f, textY, badgeTextPaint);
    }
}
