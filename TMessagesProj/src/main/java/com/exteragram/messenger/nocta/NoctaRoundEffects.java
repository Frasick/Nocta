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
import android.graphics.PorterDuff;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Random;

/**
 * The little effects bar under the round video: an explosion, confetti, hearts,
 * fire and sparkles. The same simulation drives the preview overlay and the
 * bitmap that is composited into the encoder surface, so what you see is what
 * gets recorded.
 */
public final class NoctaRoundEffects {

    public static final int BURST = 0;
    public static final int CONFETTI = 1;
    public static final int HEARTS = 2;
    public static final int FIRE = 3;
    public static final int STARS = 4;

    private static final class Particle {
        float x, y, vx, vy, gravity;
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
            flashLifeNs = 220L * 1000000L;
        }
        final int count = kind == CONFETTI ? 46 : kind == HEARTS ? 16 : kind == FIRE ? 40 : kind == STARS ? 24 : 44;
        for (int a = 0; a < count; a++) {
            particles.add(spawn(kind, now));
        }
        lastStepNs = now;
    }

    private static Particle spawn(int kind, long now) {
        final Particle p = new Particle();
        p.bornNs = now;
        switch (kind) {
            case CONFETTI: {
                p.x = 0.5f + (random.nextFloat() - 0.5f) * 0.3f;
                p.y = 0.04f;
                p.vx = (random.nextFloat() - 0.5f) * 0.9f;
                p.vy = 0.15f + random.nextFloat() * 0.35f;
                p.gravity = 0.9f;
                p.size = 0.018f + random.nextFloat() * 0.02f;
                p.spin = (random.nextFloat() - 0.5f) * 12f;
                p.color = pickColor(0xFFFF5D5D, 0xFFFFC24B, 0xFF4CD1FF, 0xFF7BFF8A, 0xFFD48BFF, 0xFFFFFFFF);
                p.lifeNs = (long) ((1200 + random.nextInt(700)) * 1000000L);
                p.shape = 1;
                break;
            }
            case HEARTS: {
                p.x = 0.5f + (random.nextFloat() - 0.5f) * 0.5f;
                p.y = 0.92f;
                p.vx = (random.nextFloat() - 0.5f) * 0.22f;
                p.vy = -0.35f - random.nextFloat() * 0.3f;
                p.gravity = 0f;
                p.size = 0.03f + random.nextFloat() * 0.024f;
                p.spin = (random.nextFloat() - 0.5f) * 1.2f;
                p.color = pickColor(0xFFFF4F8B, 0xFFFF7EB2, 0xFFFF2D6F, 0xFFFFA6C8);
                p.lifeNs = (long) ((1400 + random.nextInt(700)) * 1000000L);
                p.shape = 2;
                break;
            }
            case FIRE: {
                p.x = 0.5f + (random.nextFloat() - 0.5f) * 0.44f;
                p.y = 0.86f;
                p.vx = (random.nextFloat() - 0.5f) * 0.34f;
                p.vy = -0.5f - random.nextFloat() * 0.45f;
                p.gravity = -0.25f;
                p.size = 0.028f + random.nextFloat() * 0.032f;
                p.color = pickColor(0xFFFF5A2A, 0xFFFF9A3D, 0xFFFFD166, 0xFFFF7A1A);
                p.lifeNs = (long) ((600 + random.nextInt(420)) * 1000000L);
                p.shape = 0;
                break;
            }
            case STARS: {
                p.x = 0.15f + random.nextFloat() * 0.7f;
                p.y = 0.15f + random.nextFloat() * 0.7f;
                p.vx = (random.nextFloat() - 0.5f) * 0.1f;
                p.vy = (random.nextFloat() - 0.5f) * 0.1f;
                p.gravity = 0f;
                p.size = 0.01f + random.nextFloat() * 0.02f;
                p.color = pickColor(0xFFFFFFFF, 0xFFE4E9FF, 0xFFC9B6FF, 0xFF9FE8FF);
                p.lifeNs = (long) ((700 + random.nextInt(500)) * 1000000L);
                p.shape = 0;
                break;
            }
            case BURST:
            default: {
                final double angle = random.nextDouble() * Math.PI * 2;
                final float speed = 0.35f + random.nextFloat() * 0.9f;
                p.x = 0.5f;
                p.y = 0.52f;
                p.vx = (float) (Math.cos(angle) * speed);
                p.vy = (float) (Math.sin(angle) * speed);
                p.gravity = 0.6f;
                p.size = 0.03f + random.nextFloat() * 0.045f;
                p.color = pickColor(0xFFFFF6E0, 0xFFFFD166, 0xFFFF9A3D, 0xFFFF6B2C);
                p.lifeNs = (long) ((430 + random.nextInt(430)) * 1000000L);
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
            p.rotation += p.spin * dt;
        }
    }

    public static synchronized boolean isActive() {
        step();
        return !particles.isEmpty() || isFlashActive(System.nanoTime());
    }

    public static synchronized boolean draw(Canvas canvas, float size) {
        if (canvas == null || size <= 0) {
            return false;
        }
        step();
        final long now = System.nanoTime();
        if (isFlashActive(now)) {
            final float k = 1f - (now - flashStartNs) / (float) flashLifeNs;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setAlpha((int) (170 * Math.max(0f, Math.min(1f, k))));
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
        canvas.drawColor(0, PorterDuff.Mode.CLEAR);
        draw(canvas, bitmap.getWidth());
    }

    private static void drawParticle(Canvas canvas, Particle p, float size, long now) {
        final float progress = (now - p.bornNs) / (float) p.lifeNs;
        if (progress < 0f || progress > 1f) {
            return;
        }
        final float fade = progress < 0.7f ? 1f : Math.max(0f, 1f - (progress - 0.7f) / 0.3f);
        final float cx = p.x * size;
        final float cy = p.y * size;
        final float radius = Math.max(0.6f, p.size * size);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.color);
        paint.setAlpha((int) (255 * fade));
        if (p.shape == 1) {
            canvas.save();
            canvas.rotate(p.rotation, cx, cy);
            rect.set(cx - radius, cy - radius * 0.55f, cx + radius, cy + radius * 0.55f);
            canvas.drawRect(rect, paint);
            canvas.restore();
        } else if (p.shape == 2) {
            canvas.save();
            canvas.rotate(p.rotation, cx, cy);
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
