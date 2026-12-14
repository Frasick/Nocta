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

import java.util.ArrayList;
import java.util.Random;

/**
 * The effects of the round video: an explosion, confetti, hearts, fire and
 * sparkles. One simulation drives both the preview overlay (Canvas) and the
 * recorded frames (GL), so what you see is what gets recorded.
 */
public final class NoctaRoundEffects {

    public static final int BURST = 0;
    public static final int CONFETTI = 1;
    public static final int HEARTS = 2;
    public static final int FIRE = 3;
    public static final int STARS = 4;

    /** x, y, rotation, size, shape, r, g, b, alpha */
    public static final int SNAPSHOT_STRIDE = 9;
    public static final int MAX_PARTICLES = 180;

    private static final class Particle {
        float x, y, vx, vy, gravity, drag;
        float size, rotation, spin;
        int color;
        long bornNs, lifeNs;
        int shape;
    }

    private static final ArrayList<Particle> particles = new ArrayList<>();
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rect = new RectF();
    private static final Path path = new Path();
    private static final Random random = new Random();
    private static long lastStepNs = System.nanoTime();
    private static long flashStartNs;
    private static long flashLifeNs;

    private NoctaRoundEffects() {
    }

    public static synchronized void trigger(int kind) {
        final long now = System.nanoTime();
        if (kind == BURST) {
            flashStartNs = now;
            flashLifeNs = 200L * 1000000L;
        }
        final int count = kind == CONFETTI ? 52 : kind == HEARTS ? 20
                : kind == FIRE ? 52 : kind == STARS ? 30 : 48;
        for (int a = 0; a < count; a++) {
            particles.add(spawn(kind, now));
        }
        while (particles.size() > MAX_PARTICLES) {
            particles.remove(0);
        }
        lastStepNs = now;
    }

    private static Particle spawn(int kind, long now) {
        final Particle p = new Particle();
        p.bornNs = now;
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
                p.shape = 1;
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
                p.shape = 2;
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
                p.shape = 0;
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
                p.shape = 0;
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
                p.shape = 0;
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
            p.rotation += p.spin * dt;
        }
    }

    private static float alphaFor(float progress) {
        final float in = Math.min(1f, progress / 0.12f);
        final float out = progress < 0.68f ? 1f : Math.max(0f, 1f - (progress - 0.68f) / 0.32f);
        return in * out;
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
            out[offset + 3] = p.size;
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
        final float radius = Math.max(0.6f, p.size * size);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.color);
        paint.setAlpha((int) (255 * fade));
        if (p.shape == 1) {
            canvas.save();
            canvas.rotate((float) Math.toDegrees(p.rotation), cx, cy);
            rect.set(cx - radius, cy - radius * 0.55f, cx + radius, cy + radius * 0.55f);
            canvas.drawRoundRect(rect, radius * 0.2f, radius * 0.2f, paint);
            canvas.restore();
        } else if (p.shape == 2) {
            canvas.save();
            canvas.rotate((float) Math.toDegrees(p.rotation), cx, cy);
            path.reset();
            path.moveTo(cx, cy + radius);
            path.cubicTo(cx - radius * 1.4f, cy - radius * 0.35f, cx - radius * 0.45f, cy - radius * 1.3f, cx, cy - radius * 0.45f);
            path.cubicTo(cx + radius * 0.45f, cy - radius * 1.3f, cx + radius * 1.4f, cy - radius * 0.35f, cx, cy + radius);
            path.close();
            canvas.drawPath(path, paint);
            canvas.restore();
        } else {
            canvas.drawCircle(cx, cy, radius, paint);
        }
    }
}
