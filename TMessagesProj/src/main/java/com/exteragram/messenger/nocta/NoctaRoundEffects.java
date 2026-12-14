/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Random;

/**
 * The effects of the round video: explosion, confetti, hearts, fire, sparkles,
 * middle fingers, laughter, poo, snow and fireworks. One simulation drives both
 * the preview overlay (Canvas) and the recorded frames (GL), so what you see is
 * what gets recorded.
 */
public final class NoctaRoundEffects {

    public static final int BURST = 0;
    public static final int CONFETTI = 1;
    public static final int HEARTS = 2;
    public static final int FIRE = 3;
    public static final int STARS = 4;
    public static final int FINGERS = 5;
    public static final int LAUGH = 6;
    public static final int POOP = 7;
    public static final int SNOW = 8;
    public static final int FIREWORKS = 9;

    public static final int SHAPE_DOT = 0;
    public static final int SHAPE_CONFETTI = 1;
    public static final int SHAPE_HEART = 2;
    public static final int SHAPE_FINGER = 3;
    public static final int SHAPE_LAUGH = 4;
    public static final int SHAPE_POOP = 5;
    public static final int SHAPE_SNOW = 6;
    public static final int SHAPE_RING = 7;

    /** x, y, rotation, size, shape, r, g, b, alpha */
    public static final int SNAPSHOT_STRIDE = 9;
    public static final int MAX_PARTICLES = 260;

    private static final String[] EMOJI = {"", "", "", "🖕", "😂", "💩", "", ""};

    private static final class Particle {
        float x, y, vx, vy, gravity, drag;
        float size, rotation, spin, phase;
        int color, shape, kind;
        long bornNs, lifeNs;
    }

    private static final ArrayList<Particle> particles = new ArrayList<>();
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rect = new RectF();
    private static final Path path = new Path();
    private static final Random random = new Random();
    private static long lastStepNs = System.nanoTime();
    private static long flashStartNs;
    private static long flashLifeNs;

    static {
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.DEFAULT);
    }

    private NoctaRoundEffects() {
    }

    public static synchronized void trigger(int kind) {
        final long now = System.nanoTime();
        if (kind == BURST) {
            flashStartNs = now;
            flashLifeNs = 200L * 1000000L;
        }
        if (kind == FIREWORKS) {
            for (int b = 0; b < 3; b++) {
                final float cx = 0.2f + random.nextFloat() * 0.6f;
                final float cy = 0.16f + random.nextFloat() * 0.34f;
                final int first = pickColor(0xFFFF5D5D, 0xFF4CD1FF, 0xFF7BFF8A, 0xFFD48BFF, 0xFFFFD166);
                final int second = pickColor(0xFFFFFFFF, 0xFFFFF0A8, 0xFFB8ECFF, 0xFFFFC2E0);
                for (int a = 0; a < 26; a++) {
                    particles.add(spawnFirework(now, cx, cy, a % 2 == 0 ? first : second));
                }
            }
        } else {
            final int count;
            switch (kind) {
                case CONFETTI: count = 56; break;
                case HEARTS: count = 20; break;
                case FIRE: count = 56; break;
                case STARS: count = 34; break;
                case FINGERS: count = 14; break;
                case LAUGH: count = 18; break;
                case POOP: count = 16; break;
                case SNOW: count = 70; break;
                default: count = 48; break;
            }
            for (int a = 0; a < count; a++) {
                particles.add(spawn(kind, now));
            }
        }
        while (particles.size() > MAX_PARTICLES) {
            particles.remove(0);
        }
        lastStepNs = now;
    }

    private static Particle spawnFirework(long now, float cx, float cy, int color) {
        final Particle p = new Particle();
        p.bornNs = now;
        p.kind = FIREWORKS;
        p.x = cx;
        p.y = cy;
        final double angle = random.nextDouble() * Math.PI * 2;
        final float speed = 0.32f + random.nextFloat() * 0.6f;
        p.vx = (float) (Math.cos(angle) * speed);
        p.vy = (float) (Math.sin(angle) * speed);
        p.gravity = 0.34f;
        p.drag = 0.9f;
        p.size = 0.012f + random.nextFloat() * 0.016f;
        p.color = color;
        p.shape = SHAPE_DOT;
        p.phase = random.nextFloat() * 6.28f;
        p.lifeNs = (long) ((900 + random.nextInt(700)) * 1000000L);
        return p;
    }

    private static Particle spawn(int kind, long now) {
        final Particle p = new Particle();
        p.bornNs = now;
        p.kind = kind;
        p.phase = random.nextFloat() * 6.28f;
        switch (kind) {
            case CONFETTI: {
                p.x = 0.5f + (random.nextFloat() - 0.5f) * 0.34f;
                p.y = 0.03f;
                p.vx = (random.nextFloat() - 0.5f) * 1.1f;
                p.vy = 0.2f + random.nextFloat() * 0.5f;
                p.gravity = 1.0f;
                p.drag = 0.6f;
                p.size = 0.016f + random.nextFloat() * 0.022f;
                p.rotation = random.nextFloat() * 6.28f;
                p.spin = (random.nextFloat() - 0.5f) * 14f;
                p.color = pickColor(0xFFFF5D5D, 0xFFFFC24B, 0xFF4CD1FF, 0xFF7BFF8A, 0xFFD48BFF, 0xFFFFFFFF);
                p.lifeNs = (long) ((1300 + random.nextInt(800)) * 1000000L);
                p.shape = SHAPE_CONFETTI;
                break;
            }
            case HEARTS: {
                p.x = 0.5f + (random.nextFloat() - 0.5f) * 0.56f;
                p.y = 0.94f;
                p.vx = (random.nextFloat() - 0.5f) * 0.26f;
                p.vy = -0.42f - random.nextFloat() * 0.34f;
                p.gravity = -0.06f;
                p.size = 0.03f + random.nextFloat() * 0.03f;
                p.rotation = (random.nextFloat() - 0.5f) * 0.5f;
                p.spin = (random.nextFloat() - 0.5f) * 1.4f;
                p.color = pickColor(0xFFFF4F8B, 0xFFFF7EB2, 0xFFFF2D6F, 0xFFFFA6C8);
                p.lifeNs = (long) ((1500 + random.nextInt(800)) * 1000000L);
                p.shape = SHAPE_HEART;
                break;
            }
            case FIRE: {
                p.x = 0.5f + (random.nextFloat() - 0.5f) * 0.46f;
                p.y = 0.9f;
                p.vx = (random.nextFloat() - 0.5f) * 0.4f;
                p.vy = -0.6f - random.nextFloat() * 0.5f;
                p.gravity = -0.34f;
                p.size = 0.026f + random.nextFloat() * 0.034f;
                p.color = pickColor(0xFFFF5A2A, 0xFFFF9A3D, 0xFFFFD166, 0xFFFF7A1A);
                p.lifeNs = (long) ((620 + random.nextInt(520)) * 1000000L);
                p.shape = SHAPE_DOT;
                break;
            }
            case STARS: {
                p.x = 0.12f + random.nextFloat() * 0.76f;
                p.y = 0.12f + random.nextFloat() * 0.76f;
                p.vx = (random.nextFloat() - 0.5f) * 0.12f;
                p.vy = (random.nextFloat() - 0.5f) * 0.12f;
                p.size = 0.01f + random.nextFloat() * 0.022f;
                p.color = pickColor(0xFFFFFFFF, 0xFFE4E9FF, 0xFFC9B6FF, 0xFF9FE8FF);
                p.lifeNs = (long) ((760 + random.nextInt(620)) * 1000000L);
                p.shape = SHAPE_DOT;
                break;
            }
            case FINGERS: {
                p.x = 0.12f + random.nextFloat() * 0.76f;
                p.y = 1.04f;
                p.vx = (random.nextFloat() - 0.5f) * 0.24f;
                p.vy = -0.38f - random.nextFloat() * 0.34f;
                p.gravity = -0.05f;
                p.drag = 0.5f;
                p.size = 0.055f + random.nextFloat() * 0.045f;
                p.rotation = (random.nextFloat() - 0.5f) * 0.6f;
                p.spin = (random.nextFloat() - 0.5f) * 1.6f;
                p.color = 0xFFFFFFFF;
                p.lifeNs = (long) ((1600 + random.nextInt(800)) * 1000000L);
                p.shape = SHAPE_FINGER;
                break;
            }
            case LAUGH: {
                p.x = 0.14f + random.nextFloat() * 0.72f;
                p.y = 1.03f;
                p.vx = (random.nextFloat() - 0.5f) * 0.3f;
                p.vy = -0.32f - random.nextFloat() * 0.3f;
                p.gravity = -0.04f;
                p.drag = 0.4f;
                p.size = 0.045f + random.nextFloat() * 0.035f;
                p.rotation = (random.nextFloat() - 0.5f) * 1.2f;
                p.spin = (random.nextFloat() - 0.5f) * 2.6f;
                p.color = 0xFFFFFFFF;
                p.lifeNs = (long) ((1500 + random.nextInt(900)) * 1000000L);
                p.shape = SHAPE_LAUGH;
                break;
            }
            case POOP: {
                p.x = 0.14f + random.nextFloat() * 0.72f;
                p.y = -0.06f;
                p.vx = (random.nextFloat() - 0.5f) * 0.18f;
                p.vy = 0.12f + random.nextFloat() * 0.2f;
                p.gravity = 0.5f;
                p.drag = 0.2f;
                p.size = 0.05f + random.nextFloat() * 0.035f;
                p.rotation = (random.nextFloat() - 0.5f) * 1.4f;
                p.spin = (random.nextFloat() - 0.5f) * 2.4f;
                p.color = 0xFFFFFFFF;
                p.lifeNs = (long) ((1500 + random.nextInt(800)) * 1000000L);
                p.shape = SHAPE_POOP;
                break;
            }
            case SNOW: {
                p.x = random.nextFloat();
                p.y = -0.6f + random.nextFloat() * 1.1f;
                p.vx = (random.nextFloat() - 0.5f) * 0.06f;
                p.vy = 0.07f + random.nextFloat() * 0.1f;
                p.gravity = 0.02f;
                p.drag = 0.1f;
                p.size = 0.008f + random.nextFloat() * 0.014f;
                p.rotation = random.nextFloat() * 6.28f;
                p.spin = (random.nextFloat() - 0.5f) * 1.2f;
                p.color = pickColor(0xFFFFFFFF, 0xFFEAF4FF, 0xFFD6E9FF);
                p.lifeNs = (long) ((3600 + random.nextInt(1600)) * 1000000L);
                p.shape = SHAPE_SNOW;
                break;
            }
            case BURST:
            default: {
                final double angle = random.nextDouble() * Math.PI * 2;
                final float speed = 0.4f + random.nextFloat() * 1.05f;
                p.x = 0.5f;
                p.y = 0.52f;
                p.vx = (float) (Math.cos(angle) * speed);
                p.vy = (float) (Math.sin(angle) * speed);
                p.gravity = 0.55f;
                p.drag = 1.2f;
                p.size = 0.028f + random.nextFloat() * 0.05f;
                p.color = pickColor(0xFFFFF6E0, 0xFFFFD166, 0xFFFF9A3D, 0xFFFF6B2C);
                p.lifeNs = (long) ((460 + random.nextInt(420)) * 1000000L);
                p.shape = SHAPE_DOT;
                break;
            }
        }
        return p;
    }

    private static int pickColor(int... colors) {
        return colors[random.nextInt(colors.length)];
    }

    private static boolean isFlashActive(long now) {
        return flashLifeNs > 0 && now - flashStartNs < flashLifeNs;
    }

    private static void step() {
        final long now = System.nanoTime();
        float dt = (now - lastStepNs) / 1000000000f;
        lastStepNs = now;
        if (dt <= 0f) {
            return;
        }
        if (dt > 0.05f) {
            dt = 0.05f;
        }
        for (int a = particles.size() - 1; a >= 0; a--) {
            final Particle p = particles.get(a);
            if (now - p.bornNs >= p.lifeNs) {
                particles.remove(a);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += p.gravity * dt;
            if (p.drag > 0f) {
                final float k = Math.max(0f, 1f - p.drag * dt);
                p.vx *= k;
                p.vy *= k;
            }
            if (p.kind == CONFETTI || p.kind == SNOW) {
                // a gentle sideways flutter so the fall does not look like a line
                p.x += Math.sin((now - p.bornNs) / 1000000000f * 3.2f + p.phase) * 0.075f * dt;
            }
            p.rotation += p.spin * dt;
        }
    }

    private static float alphaFor(float progress) {
        final float in = Math.min(1f, progress / 0.12f);
        final float out = progress < 0.68f ? 1f : Math.max(0f, 1f - (progress - 0.68f) / 0.32f);
        return in * out;
    }

    private static float scaleFor(Particle p, float progress) {
        switch (p.kind) {
            case HEARTS:
                return 1f + 0.14f * (float) Math.sin(progress * 12f + p.phase);
            case STARS:
                return 0.7f + 0.5f * (float) (0.5f + 0.5f * Math.sin(progress * 22f + p.phase));
            case FIRE:
                return 1f - 0.45f * progress;
            case SNOW:
                return 0.9f + 0.12f * (float) Math.sin(progress * 9f + p.phase);
            case POOP:
                return 1f + 0.08f * (float) Math.sin(progress * 10f + p.phase);
            case LAUGH:
                return 1f + 0.06f * (float) Math.sin(progress * 14f + p.phase);
            default:
                return 1f;
        }
    }

    public static synchronized boolean isActive() {
        step();
        return !particles.isEmpty() || isFlashActive(System.nanoTime());
    }

    /** Copies the live particles for the GL renderer; returns how many were copied. */
    public static synchronized int snapshot(float[] out) {
        if (out == null) {
            return 0;
        }
        step();
        final long now = System.nanoTime();
        int count = 0;
        for (int a = 0; a < particles.size(); a++) {
            final int offset = count * SNAPSHOT_STRIDE;
            if (offset + SNAPSHOT_STRIDE > out.length) {
                break;
            }
            final Particle p = particles.get(a);
            final float progress = (now - p.bornNs) / (float) p.lifeNs;
            if (progress < 0f || progress > 1f) {
                continue;
            }
            out[offset] = p.x;
            out[offset + 1] = p.y;
            out[offset + 2] = p.rotation;
            out[offset + 3] = p.size * scaleFor(p, progress);
            out[offset + 4] = p.shape;
            out[offset + 5] = Color.red(p.color) / 255f;
            out[offset + 6] = Color.green(p.color) / 255f;
            out[offset + 7] = Color.blue(p.color) / 255f;
            out[offset + 8] = alphaFor(progress);
            count++;
        }
        return count;
    }

    /** White flash of the explosion, 0 when it is over. */
    public static synchronized float flashAlpha() {
        final long now = System.nanoTime();
        if (!isFlashActive(now)) {
            return 0f;
        }
        final float k = 1f - (now - flashStartNs) / (float) flashLifeNs;
        return Math.max(0f, Math.min(1f, k)) * 0.7f;
    }

    public static synchronized boolean draw(Canvas canvas, float size) {
        if (canvas == null || size <= 0) {
            return false;
        }
        step();
        final long now = System.nanoTime();
        final float flash = flashAlpha();
        if (flash > 0f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(Color.WHITE);
            paint.setAlpha((int) (255 * flash));
            canvas.drawRect(0, 0, size, size, paint);
        }
        for (int a = 0; a < particles.size(); a++) {
            drawParticle(canvas, particles.get(a), size, now);
        }
        paint.setAlpha(255);
        return !particles.isEmpty() || isFlashActive(now);
    }

    public static synchronized void render(Bitmap bitmap) {
        if (bitmap == null) {
            return;
        }
        final Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
        draw(canvas, bitmap.getWidth());
    }

    private static void drawParticle(Canvas canvas, Particle p, float size, long now) {
        final float progress = (now - p.bornNs) / (float) p.lifeNs;
        if (progress < 0f || progress > 1f) {
            return;
        }
        final float fade = alphaFor(progress);
        if (fade <= 0.01f) {
            return;
        }
        final float cx = p.x * size;
        final float cy = p.y * size;
        final float radius = Math.max(0.6f, p.size * scaleFor(p, progress) * size);
        final int alpha = (int) (255 * fade);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.color);
        paint.setAlpha(alpha);
        switch (p.shape) {
            case SHAPE_CONFETTI: {
                canvas.save();
                canvas.rotate((float) Math.toDegrees(p.rotation), cx, cy);
                rect.set(cx - radius, cy - radius * 0.55f, cx + radius, cy + radius * 0.55f);
                canvas.drawRoundRect(rect, radius * 0.2f, radius * 0.2f, paint);
                canvas.restore();
                break;
            }
            case SHAPE_HEART: {
                canvas.save();
                canvas.rotate((float) Math.toDegrees(p.rotation), cx, cy);
                path.reset();
                path.moveTo(cx, cy + radius);
                path.cubicTo(cx - radius * 1.4f, cy - radius * 0.35f, cx - radius * 0.45f, cy - radius * 1.3f, cx, cy - radius * 0.45f);
                path.cubicTo(cx + radius * 0.45f, cy - radius * 1.3f, cx + radius * 1.4f, cy - radius * 0.35f, cx, cy + radius);
                path.close();
                canvas.drawPath(path, paint);
                canvas.restore();
                break;
            }
            case SHAPE_FINGER:
            case SHAPE_LAUGH:
            case SHAPE_POOP: {
                textPaint.setTextSize(radius * 2f);
                textPaint.setAlpha(alpha);
                final Paint.FontMetrics metrics = textPaint.getFontMetrics();
                canvas.save();
                canvas.rotate((float) Math.toDegrees(p.rotation), cx, cy);
                canvas.drawText(EMOJI[p.shape], cx, cy - (metrics.ascent + metrics.descent) / 2f, textPaint);
                canvas.restore();
                break;
            }
            case SHAPE_SNOW: {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, radius * 0.22f));
                for (int a = 0; a < 3; a++) {
                    final double angle = p.rotation + a * Math.PI / 3.0;
                    final float dx = (float) Math.cos(angle) * radius;
                    final float dy = (float) Math.sin(angle) * radius;
                    canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, paint);
                }
                break;
            }
            case SHAPE_RING: {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, radius * 0.18f));
                canvas.drawCircle(cx, cy, radius * 0.8f, paint);
                break;
            }
            default: {
                canvas.drawCircle(cx, cy, radius, paint);
                break;
            }
        }
    }
}
