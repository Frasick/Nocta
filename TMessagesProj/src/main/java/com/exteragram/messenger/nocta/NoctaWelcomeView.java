package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.MediaPlayer;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.R;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.util.ArrayList;
import java.util.Random;

/**
 * Full-screen animated Nocta welcome screen shown by IntroActivity on first launch.
 * Replaces the stock Telegram intro with a dark green night scene, drifting orbs,
 * twinkling stars and falling meteors, the Nocta crescent logo, letter-by-letter
 * wordmark and the continue / skip actions that lead to the phone number login.
 */
public final class NoctaWelcomeView extends FrameLayout {

    public interface Listener {
        void onContinue();

        void onSkip();
    }

    private static final long SHOW_CONTINUE_AT = 4750L;
    private static final float MUSIC_VOLUME = 0.18f;
    private static final float TYPING_VOLUME = 0.30f;

    private final StageView stage;
    private final TextView continueButton;
    private MediaPlayer typingPlayer;
    private MediaPlayer musicPlayer;
    private boolean dismissed;
    private final Runnable showContinueRunnable = new Runnable() {
        @Override
        public void run() {
            continueButton.setVisibility(View.VISIBLE);
            continueButton.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(340)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
    };

    public NoctaWelcomeView(Context context, Listener listener) {
        super(context);
        setBackgroundColor(StageView.BG_EDGE);

        stage = new StageView(context, new StageView.TypingListener() {
            @Override
            public void onTypingState(boolean typing) {
                setTypingSound(typing);
            }
        });
        addView(stage, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        continueButton = new TextView(context);
        continueButton.setText("▶  Продолжить");
        continueButton.setTextColor(0xFFE6FFF8);
        continueButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        continueButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        continueButton.setGravity(Gravity.CENTER);
        continueButton.setBackground(pillBackground(context));
        continueButton.setContentDescription("Продолжить");
        continueButton.setAlpha(0f);
        continueButton.setTranslationY(dp(context, 18));
        continueButton.setVisibility(View.INVISIBLE);
        continueButton.setOnClickListener(v -> {
            dismissed = true;
            stopAudio();
            listener.onContinue();
        });
        ScaleStateListAnimator.apply(continueButton, 0.02f, 1.2f);
        LayoutParams buttonLp = new LayoutParams(LayoutParams.MATCH_PARENT, dp(context, 54), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        buttonLp.leftMargin = dp(context, 28);
        buttonLp.rightMargin = dp(context, 28);
        buttonLp.bottomMargin = dp(context, 76);
        addView(continueButton, buttonLp);

        TextView skipButton = new TextView(context);
        skipButton.setText("Пропустить");
        skipButton.setTextColor(0xFF9BC2B6);
        skipButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        skipButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        skipButton.setGravity(Gravity.CENTER);
        skipButton.setPadding(dp(context, 18), dp(context, 8), dp(context, 18), dp(context, 8));
        skipButton.setContentDescription("Пропустить");
        skipButton.setOnClickListener(v -> {
            dismissed = true;
            stopAudio();
            listener.onSkip();
        });
        LayoutParams skipLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        skipLp.bottomMargin = dp(context, 24);
        addView(skipButton, skipLp);
    }

    public void stop() {
        removeCallbacks(showContinueRunnable);
        if (stage != null) {
            stage.stopAnimation();
        }
        stopAudio();
    }

    private void ensureAudio() {
        if (musicPlayer == null) {
            try {
                musicPlayer = MediaPlayer.create(getContext(), R.raw.back);
                if (musicPlayer != null) {
                    musicPlayer.setLooping(true);
                    musicPlayer.setVolume(MUSIC_VOLUME, MUSIC_VOLUME);
                }
            } catch (Exception ignore) {
                musicPlayer = null;
            }
        }
        if (typingPlayer == null) {
            try {
                typingPlayer = MediaPlayer.create(getContext(), R.raw.keypad2);
                if (typingPlayer != null) {
                    typingPlayer.setVolume(TYPING_VOLUME, TYPING_VOLUME);
                }
            } catch (Exception ignore) {
                typingPlayer = null;
            }
        }
    }

    private void startMusic() {
        if (dismissed) {
            return;
        }
        ensureAudio();
        if (musicPlayer != null && !musicPlayer.isPlaying()) {
            try {
                musicPlayer.start();
            } catch (Exception ignore) {
            }
        }
    }

    private void setTypingSound(boolean typing) {
        if (dismissed) {
            return;
        }
        if (typing) {
            ensureAudio();
            if (typingPlayer != null) {
                try {
                    if (typingPlayer.isPlaying()) {
                        typingPlayer.pause();
                    }
                    typingPlayer.seekTo(0);
                    typingPlayer.start();
                } catch (Exception ignore) {
                }
            }
        } else if (typingPlayer != null) {
            try {
                if (typingPlayer.isPlaying()) {
                    typingPlayer.pause();
                }
                typingPlayer.seekTo(0);
            } catch (Exception ignore) {
            }
        }
    }

    private void stopAudio() {
        if (musicPlayer != null) {
            try {
                if (musicPlayer.isPlaying()) {
                    musicPlayer.pause();
                }
            } catch (Exception ignore) {
            }
        }
        if (typingPlayer != null) {
            try {
                if (typingPlayer.isPlaying()) {
                    typingPlayer.pause();
                }
                typingPlayer.seekTo(0);
            } catch (Exception ignore) {
            }
        }
    }

    private void releaseAudio() {
        if (typingPlayer != null) {
            try {
                typingPlayer.release();
            } catch (Exception ignore) {
            }
            typingPlayer = null;
        }
        if (musicPlayer != null) {
            try {
                musicPlayer.release();
            } catch (Exception ignore) {
            }
            musicPlayer = null;
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == View.VISIBLE) {
            startMusic();
        } else {
            stopAudio();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (stage != null) {
            stage.begin();
        }
        startMusic();
        removeCallbacks(showContinueRunnable);
        long elapsed = stage != null ? stage.elapsed() : 0L;
        if (elapsed >= SHOW_CONTINUE_AT) {
            showContinueRunnable.run();
        } else {
            postDelayed(showContinueRunnable, SHOW_CONTINUE_AT - elapsed);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(showContinueRunnable);
        if (stage != null) {
            stage.stopAnimation();
        }
        releaseAudio();
    }

    private static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    private static StateListDrawable pillBackground(Context context) {
        GradientDrawable normal = new GradientDrawable();
        normal.setShape(GradientDrawable.RECTANGLE);
        normal.setColor(0xE612241E);
        normal.setCornerRadius(dp(context, 16));
        normal.setStroke(Math.max(2, dp(context, 1.2f)), 0xFF58E2C6);

        GradientDrawable pressed = new GradientDrawable();
        pressed.setShape(GradientDrawable.RECTANGLE);
        pressed.setColor(0xFF1B3C32);
        pressed.setCornerRadius(dp(context, 16));
        pressed.setStroke(Math.max(2, dp(context, 1.2f)), 0xFF8FFFF0);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{android.R.attr.state_focused}, pressed);
        states.addState(new int[]{}, normal);
        return states;
    }

    private static final class StageView extends View {
        interface TypingListener {
            void onTypingState(boolean typing);
        }

        static final int BG_EDGE = 0xFF07110D;
        private static final int COL_TEXT = 0xFFEAF8F2;
        private static final int COL_CYAN = 0xFF7FF3DC;

        private static final long T_WELCOME = 280L;
        private static final long WELCOME_STEP = 55L;
        private static final long WELCOME_FADE_START = 1300L;
        private static final long WELCOME_FADE_END = 1600L;

        private static final long T_LINE = 1740L;
        private static final long LINE_STEP = 26L;
        private static final long T_YOU = 2340L;
        private static final long YOU_STEP = 68L;
        private static final long T_SUB1 = 2620L;
        private static final long T_LINE_OUT = 3180L;
        private static final long LINE_OUT_DUR = 350L;

        private static final long T_LOGO = 3480L;
        private static final long LOGO_DUR = 1200L;
        private static final long T_NOCTA = 4040L;
        private static final long NOCTA_STEP = 66L;
        private static final long NOCTA_CHAR_DUR = 250L;
        private static final long T_SUB2 = 4360L;
        private static final long SUB_STEP = 12L;
        private static final long SUB_CHAR_DUR = 180L;

        private static final String STR_WELCOME = "Welcome";
        private static final String STR_PREFIX = "A messenger built for ";
        private static final String STR_YOU = "YOU";
        private static final String STR_RULES = "YOU TELEGRAM — YOU RULES";
        private static final String STR_NOCTA = "Nocta";

        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint meteorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint typePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint youPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint smallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint logoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path logoPath = new Path();
        private final Path outerPath = new Path();
        private final Path cutPath = new Path();
        private final Path sparklePath = new Path();

        private final Orb[] orbs = new Orb[6];
        private final Star[] stars = new Star[92];
        private final ArrayList<Meteor> meteors = new ArrayList<>();
        private final Random random = new Random(0x4E6F637461L);

        private LinearGradient bgShader;
        private LinearGradient logoShader;
        private RadialGradient glowShader;
        private RadialGradient vignetteShader;
        private RadialGradient bottomFadeShader;

        private final TypingListener typingListener;
        private boolean lastTyping;
        private long startTime;
        private long nextMeteorAt = 380L;
        private boolean animating;
        private int width;
        private int height;
        private float cx;
        private float cy;
        private float logoR;
        private float density;

        StageView(Context context, TypingListener typingListener) {
            super(context);
            this.typingListener = typingListener;
            density = context.getResources().getDisplayMetrics().density;

            meteorPaint.setStyle(Paint.Style.STROKE);
            meteorPaint.setStrokeCap(Paint.Cap.ROUND);

            typePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            typePaint.setColor(COL_TEXT);

            youPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            youPaint.setColor(COL_CYAN);
            youPaint.setShadowLayer(dp(9f), 0f, 0f, 0xCC4FE8CC);

            smallPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            smallPaint.setColor(COL_CYAN);

            titlePaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            titlePaint.setColor(COL_TEXT);

            logoPaint.setStyle(Paint.Style.FILL);

            sparklePaint.setStyle(Paint.Style.FILL);
            sparklePaint.setColor(0xFFFFFFFF);

            initOrbs();
            initStars();
        }

        private float dp(float value) {
            return value * density;
        }

        private void initOrbs() {
            orbs[0] = new Orb(0.12f, 0.30f, 0.58f, 0x2E3C7A66, 0.035f, 0.11f, 0.3f);
            orbs[1] = new Orb(0.84f, 0.38f, 0.52f, 0x30356C5A, 0.030f, 0.08f, 1.7f);
            orbs[2] = new Orb(0.48f, 0.72f, 0.66f, 0x283E7C67, 0.040f, 0.07f, 3.1f);
            orbs[3] = new Orb(0.95f, 0.88f, 0.40f, 0x26306454, 0.025f, 0.09f, 4.4f);
            orbs[4] = new Orb(0.06f, 0.94f, 0.36f, 0x242E5E50, 0.022f, 0.10f, 5.2f);
            orbs[5] = new Orb(0.55f, 0.12f, 0.42f, 0x1F2E5E51, 0.030f, 0.06f, 2.3f);
        }

        private void initStars() {
            for (int i = 0; i < stars.length; i++) {
                Star s = new Star();
                s.nx = random.nextFloat();
                s.ny = random.nextFloat() * 0.92f + 0.02f;
                s.rDp = 0.7f + random.nextFloat() * 1.5f;
                s.phase = random.nextFloat() * 6.2832f;
                s.speed = 0.6f + random.nextFloat() * 1.7f;
                s.alpha = 0.35f + random.nextFloat() * 0.55f;
                s.cyan = random.nextFloat() < 0.35f;
                stars[i] = s;
            }
        }

        void begin() {
            if (startTime == 0L) {
                startTime = SystemClock.uptimeMillis();
            }
            animating = true;
            invalidate();
        }

        void stopAnimation() {
            animating = false;
            if (lastTyping) {
                lastTyping = false;
                if (typingListener != null) {
                    typingListener.onTypingState(false);
                }
            }
        }

        long elapsed() {
            return startTime == 0L ? 0L : SystemClock.uptimeMillis() - startTime;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (getWidth() > 0) {
                animating = true;
                invalidate();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            animating = false;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            width = w;
            height = h;
            cx = w * 0.5f;
            cy = h * 0.345f;
            logoR = Math.min(w * 0.145f, dp(78f));

            bgShader = new LinearGradient(0f, 0f, 0f, h,
                    new int[]{0xFF06100C, 0xFF0D2019, 0xFF07120E},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
            bgPaint.setShader(bgShader);

            logoShader = new LinearGradient(cx - logoR, cy - logoR, cx + logoR, cy + logoR,
                    new int[]{0xFFFFFFFF, 0xFFE6F1FF, 0xFFA9B8FF},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            logoPaint.setShader(logoShader);

            glowShader = new RadialGradient(cx, cy, logoR * 2.6f,
                    new int[]{0x556FF2D6, 0x226FF2D6, 0x006FF2D6},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            glowPaint.setShader(glowShader);

            float vr = Math.max(w, h) * 0.78f;
            vignetteShader = new RadialGradient(cx, h * 0.46f, vr,
                    new int[]{0x00000000, 0x00000000, 0x77000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);

            bottomFadeShader = new RadialGradient(cx, h, Math.max(w * 0.9f, dp(420f)),
                    new int[]{0xCC06100C, 0x5506100C, 0x0006100C},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);

            outerPath.reset();
            outerPath.addCircle(cx - logoR * 0.087f, cy + logoR * 0.043f, logoR, Path.Direction.CW);
            cutPath.reset();
            cutPath.addCircle(cx + logoR * 0.304f, cy - logoR * 0.305f, logoR * 1.043f, Path.Direction.CW);
            logoPath.reset();
            logoPath.op(outerPath, cutPath, Path.Op.DIFFERENCE);

            titlePaint.setTextSize(Math.max(dp(28f), Math.min(dp(40f), w * 0.096f)));
            smallPaint.setTextSize(Math.max(dp(10f), Math.min(dp(12f), w * 0.029f)));
            typePaint.setTextSize(Math.max(dp(14.5f), Math.min(dp(18f), w * 0.045f)));
            youPaint.setTextSize(Math.max(dp(20f), Math.min(dp(24f), w * 0.06f)));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (width <= 0 || height <= 0) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (startTime == 0L) {
                startTime = now;
            }
            long t = now - startTime;
            boolean typing = isTyping(t);
            if (typing != lastTyping) {
                lastTyping = typing;
                if (typingListener != null) {
                    typingListener.onTypingState(typing);
                }
            }
            float sec = t / 1000f;
            float bgFade = easeOutCubic(clamp01(t / 650f));

            canvas.drawRect(0f, 0f, width, height, bgPaint);

            for (Orb o : orbs) {
                float ox = cx + (o.nx - 0.5f) * width + (float) Math.sin(sec * o.speed + o.phase) * o.drift * width;
                float oy = height * o.ny + (float) Math.cos(sec * o.speed * 0.8f + o.phase) * o.drift * 0.45f * height;
                int baseAlpha = o.color >>> 24;
                orbPaint.setColor(o.color);
                orbPaint.setAlpha(clampAlpha((int) (baseAlpha * bgFade)));
                canvas.drawCircle(ox, oy, o.radius * width, orbPaint);
            }

            for (Star s : stars) {
                float tw = 0.55f + 0.45f * (float) Math.sin(sec * s.speed + s.phase);
                int a = clampAlpha((int) (255f * s.alpha * (0.32f + 0.68f * tw) * bgFade));
                starPaint.setColor(s.cyan ? 0xFF9FF6E4 : 0xFFFFFFFF);
                starPaint.setAlpha(a);
                canvas.drawCircle(s.nx * width, s.ny * height, s.rDp * density, starPaint);
            }

            spawnMeteors(t);
            for (int i = meteors.size() - 1; i >= 0; i--) {
                Meteor m = meteors.get(i);
                float age = (t - m.born) / 1000f;
                float px = m.x + m.vx * age;
                float py = m.y + m.vy * age;
                if (age > m.life || py > height + dp(70f) || px < -dp(90f) || px > width + dp(90f)) {
                    meteors.remove(i);
                    continue;
                }
                float alpha = Math.min(1f, age / 0.16f) * Math.min(1f, Math.max(0f, (m.life - age) / 0.5f));
                if (alpha <= 0.01f) {
                    continue;
                }
                float vLen = (float) Math.sqrt(m.vx * m.vx + m.vy * m.vy);
                float tx = -m.vx / vLen;
                float ty = -m.vy / vLen;
                float tail = dp(58f + 54f * m.size);
                int color = m.cyan ? 0xFF9FF6E4 : 0xFFFFFFFF;
                for (int j = 0; j < 6; j++) {
                    float f0 = j / 6f;
                    float f1 = (j + 1) / 6f;
                    float x0 = px + tx * tail * f0;
                    float y0 = py + ty * tail * f0;
                    float x1 = px + tx * tail * f1;
                    float y1 = py + ty * tail * f1;
                    float fade = 1f - f1;
                    meteorPaint.setColor(color);
                    meteorPaint.setAlpha(clampAlpha((int) (alpha * 215f * fade * fade)));
                    meteorPaint.setStrokeWidth(dp(1.1f + 1.5f * fade));
                    canvas.drawLine(x0, y0, x1, y1, meteorPaint);
                }
                meteorPaint.setColor(color);
                meteorPaint.setAlpha(clampAlpha((int) (alpha * 245f)));
                canvas.drawCircle(px, py, dp(1.8f + m.size), meteorPaint);
            }

            Paint overlay = orbPaint;
            overlay.setShader(vignetteShader);
            overlay.setAlpha(clampAlpha((int) (255f * bgFade)));
            canvas.drawRect(0f, 0f, width, height, overlay);
            overlay.setShader(null);

            drawIntroText(canvas, t);
            drawLogoPhase(canvas, t, sec);

            float bottomAlpha = clamp01((t - 4040L) / 700f);
            if (bottomAlpha > 0.01f) {
                overlay.setShader(bottomFadeShader);
                overlay.setAlpha(clampAlpha((int) (255f * bottomAlpha)));
                canvas.drawRect(0f, height - dp(240f), width, height, overlay);
                overlay.setShader(null);
            }

            if (animating) {
                postInvalidateOnAnimation();
            }
        }

        private void drawIntroText(Canvas canvas, long t) {
            float centerY = height * 0.43f;

            if (t >= T_WELCOME - 120L && t < WELCOME_FADE_END) {
                float alpha = clamp01((t - (T_WELCOME - 120L)) / 300f);
                if (t > WELCOME_FADE_START) {
                    alpha *= 1f - smooth(clamp01((t - WELCOME_FADE_START) / (float) (WELCOME_FADE_END - WELCOME_FADE_START)));
                }
                if (alpha > 0.01f) {
                    int chars = t < T_WELCOME ? 0 : Math.min(STR_WELCOME.length(), (int) ((t - T_WELCOME) / WELCOME_STEP));
                    String shown = STR_WELCOME.substring(0, chars);
                    Paint.FontMetrics fm = typePaint.getFontMetrics();
                    float baseLine = centerY - (fm.ascent + fm.descent) / 2f;
                    float x = cx - typePaint.measureText(STR_WELCOME) / 2f;
                    typePaint.setColor(COL_TEXT);
                    typePaint.setAlpha(clampAlpha((int) (255f * alpha)));
                    canvas.drawText(shown, x, baseLine, typePaint);
                    if (chars < STR_WELCOME.length() || ((SystemClock.uptimeMillis() / 420L) & 1L) == 0L) {
                        float cursorX = x + typePaint.measureText(shown) + dp(2f);
                        typePaint.setAlpha(clampAlpha((int) (190f * alpha)));
                        canvas.drawRect(cursorX, baseLine - typePaint.getTextSize() * 0.92f, cursorX + dp(2.4f), baseLine + dp(4f), typePaint);
                    }
                    typePaint.setAlpha(255);
                }
            }

            if (t >= T_LINE && t < T_LINE_OUT + LINE_OUT_DUR) {
                float out = 1f;
                if (t > T_LINE_OUT) {
                    out = 1f - smooth(clamp01((t - T_LINE_OUT) / (float) LINE_OUT_DUR));
                }
                if (out <= 0.01f) {
                    return;
                }
                Paint.FontMetrics fm = typePaint.getFontMetrics();
                float baseLine = centerY - (fm.ascent + fm.descent) / 2f;
                float prefixW = typePaint.measureText(STR_PREFIX);
                float youW = youPaint.measureText(STR_YOU);
                float startX = cx - (prefixW + youW) / 2f;
                int chars = Math.max(0, Math.min(STR_PREFIX.length(), (int) ((t - T_LINE) / LINE_STEP)));
                String shown = STR_PREFIX.substring(0, chars);
                typePaint.setColor(COL_TEXT);
                typePaint.setAlpha(clampAlpha((int) (245f * out)));
                canvas.drawText(shown, startX, baseLine, typePaint);
                if (chars < STR_PREFIX.length() || ((SystemClock.uptimeMillis() / 380L) & 1L) == 0L) {
                    float cursorX = startX + typePaint.measureText(shown) + dp(1.5f);
                    typePaint.setAlpha(clampAlpha((int) (175f * out)));
                    canvas.drawRect(cursorX, baseLine - typePaint.getTextSize() * 0.9f, cursorX + dp(2.2f), baseLine + dp(3.5f), typePaint);
                }
                typePaint.setAlpha(255);

                if (t >= T_YOU) {
                    float pulse = 0.82f + 0.18f * (float) Math.sin((t - T_YOU) * 0.004f);
                    for (int i = 0; i < STR_YOU.length(); i++) {
                        float pi = clamp01((t - T_YOU - i * YOU_STEP) / 240f);
                        if (pi <= 0f) {
                            continue;
                        }
                        float e = easeOutBack(pi);
                        float letterX = startX + prefixW + youPaint.measureText(STR_YOU, 0, i);
                        float ly = baseLine + (1f - e) * dp(6f);
                        youPaint.setAlpha(clampAlpha((int) (255f * out * pulse * Math.min(1f, pi * 2f))));
                        canvas.drawText(STR_YOU, i, i + 1, letterX, ly, youPaint);
                    }
                }

                if (t >= T_SUB1) {
                    float subY = baseLine + dp(34f);
                    drawStaggered(canvas, STR_RULES, cx, subY, smallPaint, t - T_SUB1, 15L, 200L, dp(5f), 0.78f * out, dp(2.1f));
                }
            }
        }

        private void drawLogoPhase(Canvas canvas, long t, float sec) {
            if (t < T_LOGO) {
                return;
            }
            float appear = easeOutCubic(clamp01((t - T_LOGO) / 460f));
            float scaleP = clamp01((t - T_LOGO) / LOGO_DUR);
            float scale = 0.55f + 0.45f * easeOutCubic(scaleP);

            float glowPulse = 0.78f + 0.22f * (float) Math.sin(sec * 2.4f);
            glowPaint.setAlpha(clampAlpha((int) (255f * appear * glowPulse)));
            canvas.drawCircle(cx, cy, logoR * 2.6f, glowPaint);

            int save = canvas.save();
            canvas.scale(scale, scale, cx, cy);
            logoPaint.setAlpha(clampAlpha((int) (255f * appear)));
            canvas.drawPath(logoPath, logoPaint);

            float tw1 = 1f + 0.14f * (float) Math.sin(sec * 3.1f);
            float tw2 = 1f + 0.18f * (float) Math.sin(sec * 2.3f + 1.4f);
            sparklePaint.setAlpha(clampAlpha((int) (240f * appear)));
            drawSparkle(canvas, cx + logoR * 0.86f, cy - logoR * 0.86f, logoR * 0.34f * tw1);
            sparklePaint.setAlpha(clampAlpha((int) (170f * appear)));
            drawSparkle(canvas, cx - logoR * 0.82f, cy + logoR * 0.78f, logoR * 0.21f * tw2);
            sparklePaint.setAlpha(clampAlpha((int) (125f * appear)));
            canvas.drawCircle(cx + logoR * 0.72f, cy + logoR * 0.66f, logoR * 0.055f, sparklePaint);
            sparklePaint.setAlpha(clampAlpha((int) (105f * appear)));
            canvas.drawCircle(cx - logoR * 0.76f, cy - logoR * 0.62f, logoR * 0.045f, sparklePaint);
            canvas.restoreToCount(save);

            float titleBaseline = cy + logoR + dp(52f);
            if (t >= T_NOCTA) {
                drawStaggered(canvas, STR_NOCTA, cx, titleBaseline, titlePaint, t - T_NOCTA, NOCTA_STEP, NOCTA_CHAR_DUR, dp(13f), 1f, dp(1.2f));
            }
            if (t >= T_SUB2) {
                float subBaseline = titleBaseline + dp(27f);
                drawStaggered(canvas, STR_RULES, cx, subBaseline, smallPaint, t - T_SUB2, SUB_STEP, SUB_CHAR_DUR, dp(6f), 0.86f, dp(2.2f));
            }
        }

        private boolean isTyping(long t) {
            if (t >= T_WELCOME && t < T_WELCOME + STR_WELCOME.length() * WELCOME_STEP) {
                return true;
            }
            if (t >= T_LINE && t < T_SUB1 + STR_RULES.length() * 15L) {
                return true;
            }
            if (t >= T_NOCTA && t < T_SUB2 + STR_RULES.length() * SUB_STEP) {
                return true;
            }
            return false;
        }

        private void drawSparkle(Canvas canvas, float x, float y, float r) {
            sparklePath.reset();
            sparklePath.moveTo(x, y - r);
            sparklePath.quadTo(x, y, x + r, y);
            sparklePath.quadTo(x, y, x, y + r);
            sparklePath.quadTo(x, y, x - r, y);
            sparklePath.quadTo(x, y, x, y - r);
            sparklePath.close();
            canvas.drawPath(sparklePath, sparklePaint);
        }

        private void drawStaggered(Canvas canvas, String text, float centerX, float baseline, Paint paint, long localT, long stagger, long duration, float rise, float maxAlpha, float spacingPx) {
            int n = text.length();
            float total = 0f;
            for (int i = 0; i < n; i++) {
                total += paint.measureText(text, i, i + 1);
                if (i < n - 1) {
                    total += spacingPx;
                }
            }
            float x = centerX - total / 2f;
            int baseAlpha = paint.getAlpha();
            for (int i = 0; i < n; i++) {
                float pi = clamp01((localT - i * stagger) / (float) duration);
                if (pi > 0f) {
                    float e = easeOutCubic(pi);
                    paint.setAlpha(clampAlpha((int) (baseAlpha * maxAlpha * e)));
                    canvas.drawText(text, i, i + 1, x, baseline + (1f - e) * rise, paint);
                }
                x += paint.measureText(text, i, i + 1) + spacingPx;
            }
            paint.setAlpha(baseAlpha);
        }

        private void spawnMeteors(long t) {
            if (nextMeteorAt < t - 4000L) {
                nextMeteorAt = t - 300L;
            }
            while (t >= nextMeteorAt) {
                if (meteors.size() < 5) {
                    Meteor m = new Meteor();
                    boolean left = random.nextBoolean();
                    float speed = height * (0.52f + random.nextFloat() * 0.32f);
                    m.vx = (left ? -1f : 1f) * speed * (0.34f + random.nextFloat() * 0.22f);
                    m.vy = speed;
                    m.x = width * (left ? (0.35f + random.nextFloat() * 0.75f) : (-0.10f + random.nextFloat() * 0.75f));
                    m.y = -dp(20f) + random.nextFloat() * height * 0.35f;
                    m.born = t - random.nextInt(60);
                    m.life = 1.6f + random.nextFloat() * 0.7f;
                    m.size = random.nextFloat();
                    m.cyan = random.nextFloat() < 0.45f;
                    meteors.add(m);
                }
                nextMeteorAt = t + 520L + random.nextInt(950);
            }
        }

        private static float clamp01(float v) {
            return v < 0f ? 0f : (v > 1f ? 1f : v);
        }

        private static int clampAlpha(int v) {
            return v < 0 ? 0 : (v > 255 ? 255 : v);
        }

        private static float easeOutCubic(float p) {
            float q = 1f - p;
            return 1f - q * q * q;
        }

        private static float easeOutBack(float p) {
            float c1 = 1.70158f;
            float c3 = c1 + 1f;
            float q = p - 1f;
            return 1f + c3 * q * q * q + c1 * q * q;
        }

        private static float smooth(float p) {
            return p * p * (3f - 2f * p);
        }

        private static final class Orb {
            final float nx, ny, radius, drift, speed, phase;
            final int color;

            Orb(float nx, float ny, float radius, int color, float drift, float speed, float phase) {
                this.nx = nx;
                this.ny = ny;
                this.radius = radius;
                this.color = color;
                this.drift = drift;
                this.speed = speed;
                this.phase = phase;
            }
        }

        private static final class Star {
            float nx, ny, rDp, phase, speed, alpha;
            boolean cyan;
        }

        private static final class Meteor {
            float x, y, vx, vy, life, size;
            long born;
            boolean cyan;
        }
    }
}
