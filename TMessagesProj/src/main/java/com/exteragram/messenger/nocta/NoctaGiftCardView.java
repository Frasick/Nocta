/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.Bitmap;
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
 * The real Telegram Star Gift card: exact radial gradient from the official
 * center/edge HEX colors, a fine scatter of the official pattern icons tinted
 * with pattern_color around the model, the real .tgs model played through
 * RLottie and the collectible number in the corner.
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

    private NoctaGifts.GiftRecord record;
    private NoctaGiftAssets.Model model;
    private NoctaGiftAssets.Pattern pattern;
    private NoctaGiftAssets.BackdropEntry backdropEntry;

    private Bitmap background;
    private Bitmap patternBitmap;
    private Bitmap[] scatterIcons;
    private float[] scatterX;
    private float[] scatterY;
    private RLottieDrawable lottie;
    private String loadedModelKey;
    private String loadedPatternKey;
    private boolean compact;
    private boolean animated = true;
    private boolean attached;
    private int generation;

    public NoctaGiftCardView(Context context) {
        super(context);
        setWillNotDraw(false);
        titlePaint.setColor(0xFFFFFFFF);
        titlePaint.setTypeface(AndroidUtilities.bold());
        subtitlePaint.setColor(0xDFFFFFFF);
        badgeTextPaint.setColor(0xFFFFFFFF);
        badgeTextPaint.setTypeface(AndroidUtilities.bold());
        setClickable(false);
        setFocusable(false);
    }

    public void setCompact(boolean compact) {
        if (this.compact != compact) {
            this.compact = compact;
            rebuildBackground();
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
        generation++;
        if (record != null) {
            backdropEntry = NoctaGiftAssets.resolveBackdrop(record.kind, record.backdrop);
            pattern = NoctaGiftAssets.resolvePattern(record.kind, record.pattern);
            model = NoctaGiftAssets.resolveModel(record.kind, record.model);
        } else {
            backdropEntry = null;
            pattern = null;
            model = null;
        }
        rebuildBackground();
        loadModelAsync(model);
        loadPatternAsync(pattern);
        invalidate();
    }

    private void loadModelAsync(final NoctaGiftAssets.Model target) {
        final int token = generation;
        final String identity = target == null ? null : (target.file.isEmpty() ? target.bundled : target.file);
        if (identity == null || identity.isEmpty()) {
            releaseLottie();
            return;
        }
        if (identity.equals(loadedModelKey) && lottie != null) {
            return;
        }
        final Thread thread = new Thread(() -> {
            final File file = NoctaGiftAssets.modelFile(target);
            if (file == null || file.length() <= 0) {
                return;
            }
            post(() -> {
                if (token != generation || !attachedView()) {
                    return;
                }
                try {
                    releaseLottie();
                    final RLottieDrawable drawable = new RLottieDrawable(file, null, 256, 256, null, false, null, 0, false);
                    drawable.setAutoRepeat(1);
                    drawable.setCallback(this);
                    lottie = drawable;
                    loadedModelKey = identity;
                    if (animated && attached) {
                        startLottie();
                    }
                    invalidate();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        }, "NoctaCardModel");
        thread.setDaemon(true);
        thread.start();
    }

    private void loadPatternAsync(final NoctaGiftAssets.Pattern target) {
        final int token = generation;
        final String identity = target == null ? null : (target.file.isEmpty() ? target.bundled : target.file);
        if (identity == null || identity.isEmpty()) {
            patternBitmap = null;
            return;
        }
        if (identity.equals(loadedPatternKey) && patternBitmap != null) {
            return;
        }
        final Thread thread = new Thread(() -> {
            final Bitmap bitmap = NoctaGiftAssets.patternBitmap(target);
            if (bitmap == null) {
                return;
            }
            post(() -> {
                if (token != generation || !attachedView()) {
                    return;
                }
                patternBitmap = bitmap;
                loadedPatternKey = identity;
                prepareScatter();
                invalidate();
            });
        }, "NoctaCardPattern");
        thread.setDaemon(true);
        thread.start();
    }

    private boolean attachedView() {
        return getWindowVisibility() != GONE;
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
        loadedModelKey = null;
    }

    public void release() {
        generation++;
        releaseLottie();
        if (background != null && !background.isRecycled()) {
            background.recycle();
        }
        background = null;
        patternBitmap = null;
        scatterIcons = null;
        scatterX = null;
        scatterY = null;
        loadedPatternKey = null;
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
        if (background != null && !background.isRecycled()) {
            background.recycle();
        }
        background = null;
        int centerColor = 0xFF1B2A4A;
        int edgeColor = 0xFF070B18;
        if (backdropEntry != null && backdropEntry.backdrop != null) {
            centerColor = backdropEntry.backdrop.center;
            edgeColor = backdropEntry.backdrop.edge;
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
            fillPaint.setColorFilter(null);
            canvas.drawRect(0f, 0f, w, h, fillPaint);
            fillPaint.setShader(null);

            final LinearGradient shade = new LinearGradient(
                    0f, h * 0.5f, 0f, h,
                    new int[]{0x00000000, 0xB3000000},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP
            );
            shadePaint.setShader(shade);
            canvas.drawRect(0f, h * 0.5f, w, h, shadePaint);
            shadePaint.setShader(null);
            canvas.restore();
            background = bitmap;
            prepareScatter();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void prepareScatter() {
        if (scatterIcons != null) {
            for (Bitmap icon : scatterIcons) {
                if (icon != null && !icon.isRecycled() && icon != patternBitmap) {
                    icon.recycle();
                }
            }
        }
        scatterIcons = null;
        scatterX = null;
        scatterY = null;
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0 || patternBitmap == null || patternBitmap.isRecycled()) {
            return;
        }
        final float min = Math.min(w, h);
        final int count = compact ? 8 : 11;
        final float ring = min * (compact ? 0.36f : 0.35f);
        final int iconSize = Math.max(AndroidUtilities.dp(compact ? 15 : 20), (int) (min * (compact ? 0.14f : 0.15f)));
        final float cx = w * 0.5f;
        final float cy = h * (compact ? 0.42f : 0.40f);
        final Matrix matrix = new Matrix();
        final Bitmap[] icons = new Bitmap[count];
        final float[] xs = new float[count];
        final float[] ys = new float[count];
        for (int a = 0; a < count; a++) {
            final double angle = (Math.PI * 2.0 * a) / count - Math.PI * 0.5 + (a % 2 == 0 ? 0.09 : -0.08);
            final float jitter = min * ((a % 3 == 0) ? 0.015f : -0.01f);
            xs[a] = cx + (float) (Math.cos(angle) * (ring + jitter)) - iconSize * 0.5f;
            ys[a] = cy + (float) (Math.sin(angle) * (ring + jitter)) - iconSize * 0.5f;
            matrix.reset();
            matrix.setScale((float) iconSize / patternBitmap.getWidth(), (float) iconSize / patternBitmap.getHeight());
            icons[a] = Bitmap.createBitmap(patternBitmap, 0, 0, patternBitmap.getWidth(), patternBitmap.getHeight(), matrix, false);
        }
        scatterIcons = icons;
        scatterX = xs;
        scatterY = ys;
    }

    private void drawPatternScatter(Canvas canvas, int w, int h) {
        if (scatterIcons == null || scatterX == null || scatterY == null) {
            return;
        }
        int patternColor = 0xFFFFFFFF;
        if (backdropEntry != null && backdropEntry.backdrop != null) {
            patternColor = backdropEntry.backdrop.patternColor;
        }
        patternPaint.setColorFilter(new PorterDuffColorFilter(patternColor, PorterDuff.Mode.SRC_IN));
        patternPaint.setAlpha(compact ? 190 : 205);
        for (int a = 0; a < scatterIcons.length; a++) {
            if (scatterIcons[a] != null && !scatterIcons[a].isRecycled()) {
                canvas.drawBitmap(scatterIcons[a], scatterX[a], scatterY[a], patternPaint);
            }
        }
        patternPaint.setColorFilter(null);
        patternPaint.setAlpha(255);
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

        drawPatternScatter(canvas, w, h);

        boolean drewModel = false;
        if (lottie != null) {
            try {
                final float size = Math.min(w, h) * (compact ? 0.58f : 0.6f);
                final int left = (int) ((w - size) * 0.5f);
                final int top = (int) (h * (compact ? 0.16f : 0.14f));
                lottie.setBounds(left, top, left + (int) size, top + (int) size);
                lottie.draw(canvas);
                drewModel = true;
            } catch (Throwable ignore) {
            }
        }
        if (!drewModel) {
            final NoctaGifts.GiftType type = record == null ? null : NoctaGifts.byKind(record.kind);
            final String emoji = type == null ? "🎁" : type.emoji;
            final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.min(w, h) * 0.48f);
            final Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText(emoji, w * 0.5f, h * 0.46f - (fm.ascent + fm.descent) * 0.5f, paint);
        }

        final int number = record == null ? 0 : (int) Math.min(Integer.MAX_VALUE, record.collectibleNumber);
        if (number > 0) {
            final float textSize = AndroidUtilities.dp(compact ? 9.5f : 12);
            badgeTextPaint.setTextSize(textSize);
            final String label = "#" + number;
            final float padH = AndroidUtilities.dp(compact ? 4 : 7);
            final float padV = AndroidUtilities.dp(compact ? 1.5f : 3);
            final float textWidth = badgeTextPaint.measureText(label);
            final Paint.FontMetrics fm = badgeTextPaint.getFontMetrics();
            final float badgeW = textWidth + padH * 2f;
            final float badgeH = (fm.descent - fm.ascent) + padV * 2f;
            // Compact grid cards keep the sender avatar in the top-left; put #N top-right.
            final float left = compact ? Math.max(AndroidUtilities.dp(4), w - badgeW - AndroidUtilities.dp(5)) : AndroidUtilities.dp(8);
            final float top = AndroidUtilities.dp(compact ? 5 : 8);
            badgePaint.setColor(0xAA000000);
            canvas.drawRoundRect(left, top, left + badgeW, top + badgeH, badgeH * 0.5f, badgeH * 0.5f, badgePaint);
            canvas.drawText(label, left + padH, top + padV - fm.ascent, badgeTextPaint);
        }

        // The profile grid shows no text labels under the cards, only the #N badge
        // and the sender avatar. The enlarged card in the sheet keeps its title.
        if (!compact) {
            final String name = getDisplayName();
            if (!TextUtils.isEmpty(name)) {
                titlePaint.setTextSize(AndroidUtilities.dp(15));
                titlePaint.setTextAlign(Paint.Align.CENTER);
                final float maxWidth = w - AndroidUtilities.dp(10);
                final CharSequence clipped = TextUtils.ellipsize(name, titlePaint, maxWidth, TextUtils.TruncateAt.END);
                canvas.drawText(clipped, 0, clipped.length(), w * 0.5f, h - AndroidUtilities.dp(10), titlePaint);
            }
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
            postDelayed(what, Math.max(0L, when - SystemClock.uptimeMillis()));
        }
    }

    @Override
    public void unscheduleDrawable(Drawable who, Runnable what) {
        if (who == lottie && what != null) {
            removeCallbacks(what);
        }
    }
}
