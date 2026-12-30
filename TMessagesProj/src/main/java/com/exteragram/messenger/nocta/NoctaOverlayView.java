/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;

/**
 * Full-screen Nocta decoration layer: background tint washes, falling snow,
 * stars, garlands, petals, bubbles, fireflies, confetti, rain, hearts and the
 * car motion-sickness relief cues. The view never consumes touches.
 */
public class NoctaOverlayView extends View {

    private static final ArrayList<WeakReference<NoctaOverlayView>> INSTANCES = new ArrayList<>();

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private float density = 1f;

    public NoctaOverlayView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        synchronized (INSTANCES) {
            boolean present = false;
            for (WeakReference<NoctaOverlayView> ref : INSTANCES) {
                if (ref.get() == this) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                INSTANCES.add(new WeakReference<>(this));
            }
        }
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        synchronized (INSTANCES) {
            Iterator<WeakReference<NoctaOverlayView>> it = INSTANCES.iterator();
            while (it.hasNext()) {
                NoctaOverlayView view = it.next().get();
                if (view == null || view == this) {
                    it.remove();
                }
            }
        }
    }

    /** Called after any Studio preference change so the layer repaints at once. */
    public static void notifyChanged() {
        ArrayList<WeakReference<NoctaOverlayView>> copy;
        synchronized (INSTANCES) {
            copy = new ArrayList<>(INSTANCES);
        }
        for (WeakReference<NoctaOverlayView> ref : copy) {
            NoctaOverlayView view = ref.get();
            if (view != null) {
                view.invalidate();
                view.postInvalidateOnAnimation();
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        final int effect = NoctaTheme.effectMode();
        final boolean car = NoctaTheme.carMode();
        final boolean lite = NoctaTheme.isLite();
        final long now = SystemClock.uptimeMillis();
        final float t = lite ? 0f : now / 1000f;

        drawWash(canvas, w, h);

        if (effect != 0) {
            final int accent = NoctaTheme.effectColor();
            final float speed = 0.35f + NoctaTheme.effectSpeed() / 100f * 1.45f;
            final float size = 0.5f + NoctaTheme.effectSize() / 100f * 1.1f;
            final int count = Math.max(10, (int) ((18 + NoctaTheme.effectDensity() * 0.62f) * (lite ? 0.55f : 1f)));
            switch (effect) {
                case 1: drawSnow(canvas, w, h, t, count, speed, size, accent); break;
                case 2: drawStars(canvas, w, h, t, count, size, accent); break;
                case 3: drawGarlands(canvas, w, h, t, size, accent); break;
                case 4: drawPetals(canvas, w, h, t, count, speed, size, accent, false); break;
                case 5: drawPetals(canvas, w, h, t, count, speed, size, accent, true); break;
                case 6: drawBubbles(canvas, w, h, t, count, speed, size, accent); break;
                case 7: drawFireflies(canvas, w, h, t, count, speed, size, accent); break;
                case 8: drawConfetti(canvas, w, h, t, count, speed, size, accent); break;
                case 9: drawRain(canvas, w, h, t, count, speed, size, accent); break;
                case 10: drawHearts(canvas, w, h, t, count, speed, size, accent); break;
                case 11:
                    drawStars(canvas, w, h, t, Math.max(10, count / 2), size, accent);
                    drawSnow(canvas, w, h, t, count, speed, size, accent);
                    drawGarlands(canvas, w, h, t, size, accent);
                    break;
                default: break;
            }
        }

        if (car) {
            drawCarCues(canvas, w, h, lite ? now / 1000f : t);
        }

        if ((effect != 0 && !lite) || car) {
            postInvalidateOnAnimation();
        }
    }

    private void drawWash(Canvas canvas, int w, int h) {
        final int mode = NoctaTheme.bgWashMode();
        final int alpha = NoctaTheme.bgWashAlpha();
        if (mode == 0 || alpha <= 0) {
            return;
        }
        final int c1 = NoctaTheme.withAlpha(NoctaTheme.tintColor(NoctaTheme.bgWashColor1()), alpha * 255 / 100);
        final int c2 = NoctaTheme.withAlpha(NoctaTheme.tintColor(NoctaTheme.bgWashColor2()), alpha * 255 / 100);
        if (mode == 1) {
            paint.setShader(null);
            paint.setColor(c1);
        } else if (mode == 2) {
            paint.setShader(new LinearGradient(0, 0, 0, h, c1, c2, Shader.TileMode.CLAMP));
        } else {
            paint.setShader(new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private static float hash(int n) {
        n = (n << 13) ^ n;
        return (float) (1.0 - ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 1073741824.0);
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private float dp(float v) {
        return v * density;
    }

    private void drawSnow(Canvas canvas, int w, int h, float t, int count, float speed, float size, int accent) {
        int snow = NoctaTheme.blendColor(0xFFFFFFFF, accent, 0.22f);
        for (int i = 0; i < count; i++) {
            final float baseX = (hash(i * 7 + 1) * 0.5f + 0.5f) * w;
            final float phase = hash(i * 7 + 2) * 6.283f;
            final float sway = (float) Math.sin(t * (0.55f + Math.abs(hash(i * 7 + 3)) * 0.8f) + phase) * dp(16f);
            final float fall = 0.028f + Math.abs(hash(i * 7 + 4)) * 0.075f;
            final float y = (frac(hash(i * 7 + 5) * 0.5f + 0.5f + t * fall * speed) * (h + dp(40f))) - dp(20f);
            final float x = (baseX + sway + w) % w;
            final float r = dp(1.6f + Math.abs(hash(i * 7 + 6)) * 3.2f) * size;
            final int alpha = 130 + (int) (Math.abs(hash(i * 7 + 7)) * 110);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(NoctaTheme.withAlpha(snow, alpha));
            canvas.drawCircle(x, y, Math.max(dp(0.8f), r), paint);
            if (r > dp(2.4f)) {
                strokePaint.setColor(NoctaTheme.withAlpha(0xFFFFFFFF, alpha / 2));
                strokePaint.setStrokeWidth(Math.max(dp(0.7f), r * 0.18f));
                float arm = r * 2.1f;
                for (int k = 0; k < 3; k++) {
                    double a = k * Math.PI / 3.0;
                    float dx = (float) Math.cos(a) * arm;
                    float dy = (float) Math.sin(a) * arm;
                    canvas.drawLine(x - dx, y - dy, x + dx, y + dy, strokePaint);
                }
            }
        }
    }

    private void drawStars(Canvas canvas, int w, int h, float t, int count, float size, int accent) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < count; i++) {
            final float x = (hash(i * 11 + 1) * 0.5f + 0.5f) * w;
            final float y = (hash(i * 11 + 2) * 0.5f + 0.5f) * h;
            final float phase = Math.abs(hash(i * 11 + 3)) * 6.283f;
            final float tw = 0.35f + 0.65f * Math.abs((float) Math.sin(t * (0.7f + Math.abs(hash(i * 11 + 4)) * 1.7f) + phase));
            final float r = dp(2.0f + Math.abs(hash(i * 11 + 5)) * 5.0f) * size;
            final int color = i % 4 == 0 ? 0xFFFFF3B0 : (i % 4 == 1 ? NoctaTheme.blendColor(0xFFFFFFFF, accent, 0.35f) : 0xFFFFFFFF);
            paint.setColor(NoctaTheme.withAlpha(color, (int) (80 + 170 * tw)));
            if (r > dp(3.4f)) {
                path.reset();
                path.moveTo(x, y - r * 1.8f);
                path.quadTo(x, y, x + r * 1.8f, y);
                path.quadTo(x, y, x, y + r * 1.8f);
                path.quadTo(x, y, x - r * 1.8f, y);
                path.quadTo(x, y, x, y - r * 1.8f);
                path.close();
                canvas.drawPath(path, paint);
            } else {
                canvas.drawCircle(x, y, r * 0.8f, paint);
            }
        }
    }

    private void drawGarlands(Canvas canvas, int w, int h, float t, float size, int accent) {
        final int[] colors = {accent, 0xFFFF4D6D, 0xFF19C37D, 0xFFF1C453, 0xFFFF7AD9, 0xFF5B7CFF};
        final float sag = dp(38f) * size;
        final int swags = 2;
        for (int s = 0; s < swags; s++) {
            final float y0 = dp(6f) + s * dp(10f) * size;
            final float sagThis = sag * (1f - s * 0.18f);
            path.reset();
            path.moveTo(-dp(8f), y0);
            path.quadTo(w / 2f, y0 + sagThis * 2.1f, w + dp(8f), y0);
            strokePaint.setColor(NoctaTheme.withAlpha(0xFF1B2030, 210));
            strokePaint.setStrokeWidth(dp(2.0f));
            canvas.drawPath(path, strokePaint);
            strokePaint.setColor(NoctaTheme.withAlpha(0xFFFFFFFF, 110));
            strokePaint.setStrokeWidth(dp(0.8f));
            canvas.drawPath(path, strokePaint);

            final int bulbs = Math.max(10, Math.min(22, (int) (w / dp(34f))));
            for (int i = 0; i <= bulbs; i++) {
                final float u = i / (float) bulbs;
                final float x = -dp(8f) + u * (w + dp(16f));
                final float omt = 1f - u;
                final float y = omt * omt * y0 + 2f * omt * u * (y0 + sagThis * 2.1f) + u * u * y0 + dp(4f);
                final float blink = 0.55f + 0.45f * Math.abs((float) Math.sin(t * 2.2f + i * 0.9f + s));
                final int c = colors[(i + s * 2) % colors.length];
                final float r = dp(4.0f) * size;
                glowPaint.setColor(NoctaTheme.withAlpha(c, (int) (70 * blink)));
                canvas.drawCircle(x, y, r * 2.0f, glowPaint);
                paint.setColor(NoctaTheme.withAlpha(c, (int) (200 * blink + 55)));
                canvas.drawCircle(x, y, r, paint);
                paint.setColor(NoctaTheme.withAlpha(0xFFFFFFFF, (int) (110 * blink)));
                canvas.drawCircle(x - r * 0.28f, y - r * 0.28f, r * 0.32f, paint);
            }
        }
    }

    private void drawPetals(Canvas canvas, int w, int h, float t, int count, float speed, float size, int accent, boolean sakura) {
        final int petalColor = sakura ? 0xFFFFB7D5 : NoctaTheme.blendColor(accent, 0xFFFFD1E0, 0.55f);
        for (int i = 0; i < count; i++) {
            final float baseX = (hash(i * 9 + 1) * 0.5f + 0.5f) * w;
            final float phase = hash(i * 9 + 2) * 6.283f;
            final float x = (baseX + (float) Math.sin(t * 0.7f + phase) * dp(34f) + w) % w;
            final float fall = 0.025f + Math.abs(hash(i * 9 + 3)) * 0.055f;
            final float y = (frac(hash(i * 9 + 4) * 0.5f + 0.5f + t * fall * speed) * (h + dp(50f))) - dp(25f);
            final float r = dp(4.5f + Math.abs(hash(i * 9 + 5)) * 5.5f) * size;
            final float rot = t * (40f + Math.abs(hash(i * 9 + 6)) * 70f) * (i % 2 == 0 ? 1f : -1f) + phase * 57f;
            final int alpha = 140 + (int) (Math.abs(hash(i * 9 + 7)) * 90);
            paint.setColor(NoctaTheme.withAlpha(NoctaTheme.blendColor(petalColor, accent, sakura ? 0.15f : 0.35f), alpha));
            canvas.save();
            canvas.rotate(rot, x, y);
            if (sakura) {
                for (int p = 0; p < 5; p++) {
                    canvas.save();
                    canvas.rotate(p * 72f, x, y);
                    rect.set(x - r * 0.32f, y - r * 1.15f, x + r * 0.32f, y - r * 0.1f);
                    canvas.drawOval(rect, paint);
                    canvas.restore();
                }
                paint.setColor(NoctaTheme.withAlpha(0xFFFFF2B8, alpha));
                canvas.drawCircle(x, y, r * 0.26f, paint);
            } else {
                rect.set(x - r * 0.55f, y - r * 0.95f, x + r * 0.55f, y + r * 0.95f);
                canvas.drawOval(rect, paint);
            }
            canvas.restore();
        }
    }

    private void drawBubbles(Canvas canvas, int w, int h, float t, int count, float speed, float size, int accent) {
        strokePaint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < count; i++) {
            final float baseX = (hash(i * 13 + 1) * 0.5f + 0.5f) * w;
            final float phase = hash(i * 13 + 2) * 6.283f;
            final float x = (baseX + (float) Math.sin(t * 0.9f + phase) * dp(22f) + w) % w;
            final float rise = 0.03f + Math.abs(hash(i * 13 + 3)) * 0.065f;
            final float y = h - frac(hash(i * 13 + 4) * 0.5f + 0.5f + t * rise * speed) * (h + dp(50f)) + dp(25f);
            final float r = dp(3.5f + Math.abs(hash(i * 13 + 5)) * 8f) * size;
            final int color = NoctaTheme.blendColor(0xFFBFE9FF, accent, 0.35f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(NoctaTheme.withAlpha(color, 26));
            canvas.drawCircle(x, y, r, paint);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(Math.max(dp(0.8f), r * 0.14f));
            strokePaint.setColor(NoctaTheme.withAlpha(color, 150));
            canvas.drawCircle(x, y, r, strokePaint);
            paint.setColor(NoctaTheme.withAlpha(0xFFFFFFFF, 180));
            canvas.drawCircle(x - r * 0.32f, y - r * 0.34f, r * 0.16f, paint);
        }
    }

    private void drawFireflies(Canvas canvas, int w, int h, float t, int count, float speed, float size, int accent) {
        paint.setStyle(Paint.Style.FILL);
        final int base = NoctaTheme.blendColor(0xFFFFE07A, accent, 0.35f);
        for (int i = 0; i < count; i++) {
            final float cx = (hash(i * 17 + 1) * 0.5f + 0.5f) * w;
            final float cy = (hash(i * 17 + 2) * 0.5f + 0.5f) * h;
            final float phase = hash(i * 17 + 3) * 6.283f;
            final float x = cx + (float) Math.sin(t * (0.25f + Math.abs(hash(i * 17 + 4)) * 0.35f) * speed + phase) * dp(50f);
            final float y = cy + (float) Math.cos(t * (0.2f + Math.abs(hash(i * 17 + 5)) * 0.3f) * speed + phase * 1.7f) * dp(38f);
            final float pulse = 0.25f + 0.75f * Math.abs((float) Math.sin(t * (1.2f + Math.abs(hash(i * 17 + 6))) + phase));
            final float r = dp(2.2f + Math.abs(hash(i * 17 + 7)) * 2.6f) * size;
            glowPaint.setColor(NoctaTheme.withAlpha(base, (int) (40 * pulse)));
            canvas.drawCircle(x, y, r * 4.2f, glowPaint);
            glowPaint.setColor(NoctaTheme.withAlpha(base, (int) (85 * pulse)));
            canvas.drawCircle(x, y, r * 2.0f, glowPaint);
            paint.setColor(NoctaTheme.withAlpha(0xFFFFF8D0, (int) (120 + 130 * pulse)));
            canvas.drawCircle(x, y, r, paint);
        }
    }

    private void drawConfetti(Canvas canvas, int w, int h, float t, int count, float speed, float size, int accent) {
        final int[] colors = {accent, 0xFFFF4D6D, 0xFF19C37D, 0xFFF1C453, 0xFF5B7CFF, 0xFFFF7AD9, 0xFF00D6C9};
        for (int i = 0; i < count; i++) {
            final float baseX = (hash(i * 19 + 1) * 0.5f + 0.5f) * w;
            final float phase = hash(i * 19 + 2) * 6.283f;
            final float x = (baseX + (float) Math.sin(t * 1.1f + phase) * dp(26f) + w) % w;
            final float fall = 0.05f + Math.abs(hash(i * 19 + 3)) * 0.1f;
            final float y = (frac(hash(i * 19 + 4) * 0.5f + 0.5f + t * fall * speed) * (h + dp(50f))) - dp(25f);
            final float rw = dp(3.0f + Math.abs(hash(i * 19 + 5)) * 4.0f) * size;
            final float rh = dp(1.6f + Math.abs(hash(i * 19 + 6)) * 2.0f) * size;
            final float rot = t * (120f + Math.abs(hash(i * 19 + 7)) * 220f) * (i % 2 == 0 ? 1f : -1f) + phase * 57f;
            final int c = colors[i % colors.length];
            paint.setColor(NoctaTheme.withAlpha(c, 200));
            canvas.save();
            canvas.rotate(rot, x, y);
            rect.set(x - rw, y - rh, x + rw, y + rh);
            canvas.drawRect(rect, paint);
            canvas.restore();
        }
    }

    private void drawRain(Canvas canvas, int w, int h, float t, int count, float speed, float size, int accent) {
        strokePaint.setStyle(Paint.Style.STROKE);
        final int color = NoctaTheme.blendColor(0xFFBFE0FF, accent, 0.3f);
        final float len = dp(14f) * size;
        for (int i = 0; i < count; i++) {
            final float baseX = (hash(i * 23 + 1) * 0.5f + 0.5f) * w;
            final float fall = 0.16f + Math.abs(hash(i * 23 + 2)) * 0.16f;
            final float y = (frac(hash(i * 23 + 3) * 0.5f + 0.5f + t * fall * speed) * (h + dp(60f))) - dp(30f);
            final float x = baseX + y * 0.12f;
            strokePaint.setStrokeWidth(dp(1.2f + Math.abs(hash(i * 23 + 4)) * 1.2f));
            strokePaint.setColor(NoctaTheme.withAlpha(color, 90 + (i * 13) % 90));
            canvas.drawLine(x, y, x - len * 0.14f, y + len, strokePaint);
        }
    }

    private void drawHearts(Canvas canvas, int w, int h, float t, int count, float speed, float size, int accent) {
        paint.setStyle(Paint.Style.FILL);
        final int base = NoctaTheme.blendColor(0xFFFF5C8A, accent, 0.30f);
        for (int i = 0; i < count; i++) {
            final float baseX = (hash(i * 29 + 1) * 0.5f + 0.5f) * w;
            final float phase = hash(i * 29 + 2) * 6.283f;
            final float x = (baseX + (float) Math.sin(t * 0.8f + phase) * dp(24f) + w) % w;
            final float rise = 0.025f + Math.abs(hash(i * 29 + 3)) * 0.05f;
            final float y = h - frac(hash(i * 29 + 4) * 0.5f + 0.5f + t * rise * speed) * (h + dp(50f)) + dp(25f);
            final float r = dp(4.0f + Math.abs(hash(i * 29 + 5)) * 5.0f) * size;
            final int alpha = 130 + (int) (Math.abs(hash(i * 29 + 6)) * 100);
            paint.setColor(NoctaTheme.withAlpha(NoctaTheme.blendColor(base, 0xFFFFB7D5, Math.abs(hash(i * 29 + 7)) * 0.5f), alpha));
            path.reset();
            path.moveTo(x, y + r * 0.9f);
            path.cubicTo(x - r * 1.6f, y - r * 0.1f, x - r * 0.9f, y - r * 1.3f, x, y - r * 0.45f);
            path.cubicTo(x + r * 0.9f, y - r * 1.3f, x + r * 1.6f, y - r * 0.1f, x, y + r * 0.9f);
            path.close();
            canvas.drawPath(path, paint);
        }
    }

    /** Vehicle motion cues: dots crawling along the screen edges to reduce motion sickness in a car. */
    private void drawCarCues(Canvas canvas, int w, int h, float t) {
        final int style = NoctaTheme.carStyle();
        final float speed = 18f + NoctaTheme.carSpeed() * 0.95f;
        final int intensity = NoctaTheme.carIntensity();
        final int perSide = 4 + intensity / 18;
        final int color = NoctaTheme.tintColor(NoctaTheme.bottomAccentIndex() == 0 ? 0 : NoctaTheme.bottomAccentIndex());
        final int alpha = 90 + intensity * 14 / 10;
        final float margin = dp(7f);
        final float radius = dp(3.2f + intensity / 45f);
        paint.setStyle(Paint.Style.FILL);
        for (int side = 0; side < 2; side++) {
            final float x = side == 0 ? margin + dp(2f) : w - margin - dp(2f);
            final float direction = side == 0 ? 1f : -1f;
            for (int i = 0; i < perSide; i++) {
                final float u = frac(i / (float) perSide + direction * t * speed / Math.max(dp(120f), h));
                final float y = dp(54f) + u * (h - dp(108f));
                final float fade = 0.35f + 0.65f * Math.abs((float) Math.sin(u * Math.PI));
                paint.setColor(NoctaTheme.withAlpha(color, (int) (alpha * fade)));
                if (style == 0) {
                    canvas.drawCircle(x, y, radius, paint);
                } else {
                    rect.set(x - radius, y - dp(11f), x + radius, y + dp(11f));
                    canvas.drawRoundRect(rect, radius, radius, paint);
                }
            }
        }
    }
}
