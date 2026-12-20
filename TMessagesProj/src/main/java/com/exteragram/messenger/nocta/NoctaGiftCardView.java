/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.Components.RLottieDrawable;

import java.io.File;

/**
 * A real Telegram Star Gift card: radial gradient from the official
 * center/edge colors, the official pattern bitmap tinted with pattern_color,
 * the real .tgs model played by Telegram's RLottie and the collectible #N.
 */
public class NoctaGiftCardView extends View implements Drawable.Callback {

    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint patternPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF clipRect = new RectF();

    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subtitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint badgeTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint emojiPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private NoctaGifts.GiftRecord record;
    private NoctaGiftAssets.Model model;
    private NoctaGiftAssets.Pattern pattern;
    private NoctaGiftAssets.BackdropEntry backdropEntry;

    private Bitmap background;
    private RLottieDrawable lottie;
    private String lottieKey;
    private boolean compact;
    private boolean animated = true;
    private boolean attached;

    public NoctaGiftCardView(Context context) {
        super(context);
        setWillNotDraw(false);
        titlePaint.setColor(0xFFFFFFFF);
        titlePaint.setTypeface(AndroidUtilities.bold());
        subtitlePaint.setColor(0xCCFFFFFF);
        badgeTextPaint.setColor(0xFFFFFFFF);
        badgeTextPaint.setTypeface(AndroidUtilities.bold());
        emojiPaint.setTextAlign(Paint.Align.CENTER);
        setClickable(false);
        setFocusable(false);
    }

    public NoctaGiftViewState getState() {
        return new NoctaGiftViewState(record, model, pattern, backdropEntry);
    }

    public static final class NoctaGiftViewState {
        public final NoctaGifts.GiftRecord record;
        public final NoctaGiftAssets.Model model;
        public final NoctaGiftAssets.Pattern pattern;
        public final NoctaGiftAssets.BackdropEntry backdrop;

        NoctaGiftViewState(NoctaGifts.GiftRecord record, NoctaGiftAssets.Model model,
                           NoctaGiftAssets.Pattern pattern, NoctaGiftAssets.BackdropEntry backdrop) {
            this.record = record;
            this.model = model;
            this.pattern = pattern;
            this.backdrop = backdrop;
        }
    }

    public void setCompact(boolean compact) {
        if (this.compact != compact) {
            this.compact = compact;
            invalidate();
        }
    }

    public void setAnimated(boolean animated) {
        this.animated = animated;
        if (!animated) {
            stopLottie();
        } else if (attached) {
            startLottie();
        }
    }

    public void setRecord(NoctaGifts.GiftRecord record) {
        this.record = record;
        String newModelKey = null;
        if (record != null) {
            backdropEntry = NoctaGiftAssets.resolveBackdrop(record.kind, record.backdrop);
            pattern = NoctaGiftAssets.resolvePattern(record.kind, record.pattern);
            model = NoctaGiftAssets.resolveModel(record.kind, record.model);
            if (model != null && !TextUtils.isEmpty(model.file)) {
                newModelKey = model.file;
            }
        } else {
            backdropEntry = null;
            pattern = null;
            model = null;
        }
        if (newModelKey == null) {
            releaseLottie();
        } else if (!newModelKey.equals(lottieKey)) {
            releaseLottie();
            loadLottie(newModelKey);
        }
        rebuildBackground();
        invalidate();
    }

    private void loadLottie(String filePath) {
        try {
            final File file = NoctaGiftAssets.modelFile(filePath);
            if (file == null || file.length() <= 0) {
                return;
            }
            final RLottieDrawable drawable = new RLottieDrawable(file, null, 256, 256, null, false, null, 0, false);
            drawable.setAutoRepeat(1);
            drawable.setCallback(this);
            lottie = drawable;
            lottieKey = filePath;
            if (animated && attached) {
                startLottie();
            }
        } catch (Throwable e) {
            FileLog.e(e);
            lottie = null;
            lottieKey = null;
        }
    }

    private void releaseLottie() {
        if (lottie != null) {
            try {
                lottie.stop();
                lottie.setCallback(null);
                lottie.recycle(true);
            } catch (Throwable ignore) {
            }
            lottie = null;
        }
        lottieKey = null;
    }

    public void release() {
        releaseLottie();
        if (background != null) {
            background.recycle();
            background = null;
        }
    }

    private void startLottie() {
        if (lottie != null && animated && attached) {
            try {
                if (!lottie.isRunning()) {
                    lottie.start();
                }
            } catch (Throwable ignore) {
            }
        }
    }

    private void stopLottie() {
        if (lottie != null) {
            try {
                lottie.stop();
            } catch (Throwable ignore) {
            }
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        startLottie();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        stopLottie();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildBackground();
    }

    private void rebuildBackground() {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (background != null) {
            background.recycle();
            background = null;
        }
        int centerColor = 0xFF1B2A4A;
        int edgeColor = 0xFF070B18;
        int patternColor = 0xFFFFFFFF;
        if (backdropEntry != null && backdropEntry.backdrop != null) {
            centerColor = backdropEntry.backdrop.center;
            edgeColor = backdropEntry.backdrop.edge;
            patternColor = backdropEntry.backdrop.patternColor;
        }
        try {
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(bitmap);
            final float radius = AndroidUtilities.dp(14);
            clipRect.set(0f, 0f, w, h);
            clipPath.reset();
            clipPath.addRoundRect(clipRect, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clipPath);

            final RadialGradient gradient = new RadialGradient(
                    w * 0.5f, h * 0.42f, Math.max(w, h) * 0.78f,
                    new int[]{centerColor, edgeColor},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP
            );
            fillPaint.setShader(gradient);
            canvas.drawRect(0f, 0f, w, h, fillPaint);

            if (pattern != null && !TextUtils.isEmpty(pattern.file)) {
                final Bitmap patternBitmap = NoctaGiftAssets.patternBitmap(pattern.file);
                if (patternBitmap != null && !patternBitmap.isRecycled()) {
                    final Matrix matrix = new Matrix();
                    final float scale = (w * 0.96f) / patternBitmap.getWidth();
                    matrix.setScale(scale, scale);
                    matrix.postTranslate(w * 0.02f, h * 0.02f);
                    final BitmapShader shader = new BitmapShader(patternBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
                    shader.setLocalMatrix(matrix);
                    patternPaint.setShader(shader);
                    patternPaint.setColorFilter(new PorterDuffColorFilter(patternColor, PorterDuff.Mode.SRC_IN));
                    patternPaint.setAlpha(128);
                    canvas.drawRect(0f, 0f, w, h, patternPaint);
                }
            }

            final LinearGradient shade = new LinearGradient(
                    0f, h * 0.52f, 0f, h,
                    new int[]{0x00000000, 0x99000000},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP
            );
            shadePaint.setShader(shade);
            canvas.drawRect(0f, h * 0.52f, w, h, shadePaint);
            canvas.restore();
            background = bitmap;
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private String getDisplayName() {
        final NoctaGifts.GiftType type = record == null ? null : NoctaGifts.byKind(record.kind);
        if (type != null) {
            return type.name;
        }
        final NoctaGiftAssets.Gift gift = record == null ? null : NoctaGiftAssets.gift(record.kind);
        return gift != null ? gift.name : "";
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (background == null || background.isRecycled()) {
            rebuildBackground();
        }
        if (background != null && !background.isRecycled()) {
            canvas.drawBitmap(background, 0f, 0f, bitmapPaint);
        }

        boolean drewModel = false;
        if (lottie != null) {
            try {
                final float size = Math.min(w, h) * (compact ? 0.6f : 0.64f);
                final int left = (int) ((w - size) * 0.5f);
                final int top = (int) (h * 0.11f);
                lottie.setBounds(left, top, left + (int) size, top + (int) size);
                lottie.draw(canvas);
                drewModel = true;
            } catch (Throwable ignore) {
            }
        }
        if (!drewModel) {
            final NoctaGifts.GiftType type = record == null ? null : NoctaGifts.byKind(record.kind);
            final String emoji = type == null ? "🎁" : type.emoji;
            emojiPaint.setTextSize(Math.min(w, h) * (compact ? 0.42f : 0.46f));
            final Paint.FontMetrics fm = emojiPaint.getFontMetrics();
            final float baseline = h * 0.48f - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(emoji, w * 0.5f, baseline, emojiPaint);
        }

        final int number = record == null ? 0 : (int) Math.min(Integer.MAX_VALUE, record.collectibleNumber);
        if (number > 0) {
            final float textSize = AndroidUtilities.dp(compact ? 10 : 12);
            badgeTextPaint.setTextSize(textSize);
            final String label = "#" + number;
            final float padH = AndroidUtilities.dp(compact ? 5 : 7);
            final float padV = AndroidUtilities.dp(compact ? 2 : 3);
            final float textWidth = badgeTextPaint.measureText(label);
            final Paint.FontMetrics fm = badgeTextPaint.getFontMetrics();
            final float badgeW = textWidth + padH * 2f;
            final float badgeH = (fm.descent - fm.ascent) + padV * 2f;
            final float left = AndroidUtilities.dp(compact ? 5 : 8);
            final float top = AndroidUtilities.dp(compact ? 5 : 8);
            badgePaint.setColor(0x99000000);
            canvas.drawRoundRect(left, top, left + badgeW, top + badgeH, badgeH * 0.5f, badgeH * 0.5f, badgePaint);
            final float baseline = top + padV - fm.ascent;
            canvas.drawText(label, left + padH, baseline, badgeTextPaint);
        }

        if (compact) {
            final String name = getDisplayName();
            if (!TextUtils.isEmpty(name)) {
                final float textSize = AndroidUtilities.dp(11);
                titlePaint.setTextSize(textSize);
                titlePaint.setTextAlign(Paint.Align.CENTER);
                final float maxWidth = w - AndroidUtilities.dp(10);
                final CharSequence clipped = TextUtils.ellipsize(name, titlePaint, maxWidth, TextUtils.TruncateAt.END);
                canvas.drawText(clipped, 0, clipped.length(), w * 0.5f, h - AndroidUtilities.dp(7), titlePaint);
            }
        } else if (record != null) {
            final String name = getDisplayName();
            final float titleSize = AndroidUtilities.dp(15);
            final float subtitleSize = AndroidUtilities.dp(11);
            titlePaint.setTextSize(titleSize);
            titlePaint.setTextAlign(Paint.Align.CENTER);
            subtitlePaint.setTextSize(subtitleSize);
            subtitlePaint.setTextAlign(Paint.Align.CENTER);
            final float maxWidth = w - AndroidUtilities.dp(20);
            final String subtitle = (model == null ? "" : model.name)
                    + (backdropEntry == null || backdropEntry.backdrop == null ? "" : " · " + backdropEntry.backdrop.name)
                    + (pattern == null ? "" : " · " + pattern.name);
            final float bottom = h - AndroidUtilities.dp(10);
            final CharSequence clippedSub = TextUtils.ellipsize(subtitle, subtitlePaint, maxWidth, TextUtils.TruncateAt.END);
            canvas.drawText(clippedSub, 0, clippedSub.length(), w * 0.5f, bottom, subtitlePaint);
            final CharSequence clippedName = TextUtils.ellipsize(name, titlePaint, maxWidth, TextUtils.TruncateAt.END);
            canvas.drawText(clippedName, 0, clippedName.length(), w * 0.5f, bottom - subtitleSize - AndroidUtilities.dp(3), titlePaint);
        }
    }

    @Override
    public void invalidateDrawable(Drawable who) {
        if (who == lottie) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                invalidate();
            } else {
                postInvalidate();
            }
        }
    }

    @Override
    public void scheduleDrawable(Drawable who, Runnable what, long when) {
        if (who == lottie && what != null) {
            final long delay = Math.max(0L, when - SystemClock.uptimeMillis());
            postDelayed(what, delay);
        }
    }

    @Override
    public void unscheduleDrawable(Drawable who, Runnable what) {
        if (who == lottie && what != null) {
            removeCallbacks(what);
        }
    }
}
