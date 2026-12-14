/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import org.telegram.messenger.FileLog;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Draws the round video effects on the encoder surface with a handful of GL
 * quads. The shape atlas is uploaded once, when the recorder creates its GL
 * context, so a frame costs no allocations and no texture uploads: that keeps
 * the encoder timing intact.
 */
public final class NoctaRoundEffectsGlSurface {

    private static final int CELL = 64;
    private static final int CELLS = 8;
    private static final int FLOATS_PER_VERTEX = 8;
    private static final int VERTICES_PER_QUAD = 6;
    private static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * VERTICES_PER_QUAD;

    private static final String VERTEX_SHADER =
            "attribute vec2 aPosition;\n" +
            "attribute vec2 aTextureCoord;\n" +
            "attribute vec4 aColor;\n" +
            "varying vec2 vTextureCoord;\n" +
            "varying vec4 vColor;\n" +
            "void main() {\n" +
            "   gl_Position = vec4(aPosition, 0.0, 1.0);\n" +
            "   vTextureCoord = aTextureCoord;\n" +
            "   vColor = aColor;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "varying vec2 vTextureCoord;\n" +
            "varying vec4 vColor;\n" +
            "uniform sampler2D sTexture;\n" +
            "void main() {\n" +
            "   vec4 texel = texture2D(sTexture, vTextureCoord);\n" +
            "   float a = texel.a * vColor.a;\n" +
            "   gl_FragColor = vec4(texel.rgb * vColor.rgb * vColor.a, a);\n" +
            "}\n";

    private static final float[] values =
            new float[NoctaRoundEffects.MAX_PARTICLES * NoctaRoundEffects.SNAPSHOT_STRIDE];

    private static final FloatBuffer vertices = ByteBuffer
            .allocateDirect((NoctaRoundEffects.MAX_PARTICLES + 2) * FLOATS_PER_QUAD * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer();

    private static int program;
    private static int texture;
    private static boolean ready;

    private NoctaRoundEffectsGlSurface() {
    }

    /** Compiles the program and uploads the shape atlas; call on the GL thread. */
    public static void prepare() {
        program = 0;
        texture = 0;
        ready = false;
        try {
            final int vertexShader = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
            final int fragmentShader = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
            if (vertexShader == 0 || fragmentShader == 0) {
                return;
            }
            program = GLES20.glCreateProgram();
            GLES20.glAttachShader(program, vertexShader);
            GLES20.glAttachShader(program, fragmentShader);
            GLES20.glLinkProgram(program);
            final int[] linked = new int[1];
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0);
            if (linked[0] == 0) {
                FileLog.e("Nocta effects link: " + GLES20.glGetProgramInfoLog(program));
                GLES20.glDeleteProgram(program);
                program = 0;
                return;
            }
            GLES20.glUseProgram(program);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "sTexture"), 0);
            GLES20.glUseProgram(0);

            final int[] textures = new int[1];
            GLES20.glGenTextures(1, textures, 0);
            texture = textures[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            final Bitmap atlas = createAtlas();
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, atlas, 0);
            atlas.recycle();
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            GLES20.glGetError();
            ready = true;
            FileLog.d("Nocta round effects GL ready");
        } catch (Throwable e) {
            FileLog.e(e);
            ready = false;
        }
    }

    public static void release() {
        try {
            if (texture != 0) {
                GLES20.glDeleteTextures(1, new int[]{texture}, 0);
                texture = 0;
            }
            if (program != 0) {
                GLES20.glDeleteProgram(program);
                program = 0;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        ready = false;
    }

    /** Composites the live effects over the current frame buffer. */
    public static void draw(int width, int height) {
        if (!ready || program == 0 || texture == 0 || width <= 0 || height <= 0) {
            return;
        }
        final int count = NoctaRoundEffects.snapshot(values);
        final float flash = NoctaRoundEffects.flashAlpha();
        if (count == 0 && flash <= 0.01f) {
            return;
        }
        try {
            vertices.clear();
            if (flash > 0.01f) {
                final float center = (CELL / 2f) / (float) (CELL * CELLS);
                putQuad(0f, 0f, 1f, 1f, 0f, center, 0.5f, center, 0.5f, 1f, 1f, 1f, flash);
            }
            for (int a = 0; a < count; a++) {
                final int offset = a * NoctaRoundEffects.SNAPSHOT_STRIDE;
                final float cx = values[offset] * 2f - 1f;
                final float cy = 1f - values[offset + 1] * 2f;
                final float radius = values[offset + 3] * 2f;
                final int shape = (int) values[offset + 4];
                final float halfHeight = shape == NoctaRoundEffects.SHAPE_CONFETTI ? radius * 0.55f : radius;
                final float u0 = shape * CELL / (float) (CELL * CELLS);
                final float u1 = (shape + 1) * CELL / (float) (CELL * CELLS);
                putQuad(
                        cx, cy, radius, halfHeight, values[offset + 2],
                        u0, 0f, u1, 1f,
                        values[offset + 5], values[offset + 6], values[offset + 7], values[offset + 8]
                );
            }
            vertices.flip();
            final int vertexCount = vertices.limit() / FLOATS_PER_VERTEX;
            if (vertexCount == 0) {
                return;
            }
            final int positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
            final int texCoordHandle = GLES20.glGetAttribLocation(program, "aTextureCoord");
            final int colorHandle = GLES20.glGetAttribLocation(program, "aColor");
            final int stride = FLOATS_PER_VERTEX * 4;

            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glUseProgram(program);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);

            vertices.position(0);
            GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, stride, vertices);
            GLES20.glEnableVertexAttribArray(positionHandle);
            vertices.position(2);
            GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, stride, vertices);
            GLES20.glEnableVertexAttribArray(texCoordHandle);
            vertices.position(4);
            GLES20.glVertexAttribPointer(colorHandle, 4, GLES20.GL_FLOAT, false, stride, vertices);
            GLES20.glEnableVertexAttribArray(colorHandle);
            vertices.position(0);

            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount);

            // RoundVideoOverlayRenderer enables the attribute arrays 0 and 1 once,
            // when it builds its programs, and its own draws only call
            // glVertexAttribPointer. Leaving those arrays disabled here would make
            // every following camera frame render as garbage, so they are put back.
            if (colorHandle > 1) {
                GLES20.glDisableVertexAttribArray(colorHandle);
            }
            GLES20.glEnableVertexAttribArray(0);
            GLES20.glEnableVertexAttribArray(1);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            GLES20.glUseProgram(0);
            GLES20.glDisable(GLES20.GL_BLEND);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void putQuad(
            float cx, float cy, float halfWidth, float halfHeight, float rotation,
            float u0, float v0, float u1, float v1,
            float r, float g, float b, float alpha
    ) {
        final float cos = (float) Math.cos(rotation);
        final float sin = (float) Math.sin(rotation);
        final float x0 = cx - halfWidth * cos + halfHeight * sin;
        final float y0 = cy - halfWidth * sin - halfHeight * cos;
        final float x1 = cx + halfWidth * cos + halfHeight * sin;
        final float y1 = cy + halfWidth * sin - halfHeight * cos;
        final float x2 = cx - halfWidth * cos - halfHeight * sin;
        final float y2 = cy - halfWidth * sin + halfHeight * cos;
        final float x3 = cx + halfWidth * cos - halfHeight * sin;
        final float y3 = cy + halfWidth * sin + halfHeight * cos;
        putVertex(x0, y0, u0, v1, r, g, b, alpha);
        putVertex(x1, y1, u1, v1, r, g, b, alpha);
        putVertex(x2, y2, u0, v0, r, g, b, alpha);
        putVertex(x2, y2, u0, v0, r, g, b, alpha);
        putVertex(x1, y1, u1, v1, r, g, b, alpha);
        putVertex(x3, y3, u1, v0, r, g, b, alpha);
    }

    private static void putVertex(float x, float y, float u, float v, float r, float g, float b, float alpha) {
        vertices.put(x).put(y).put(u).put(v).put(r).put(g).put(b).put(alpha);
    }

    private static int compile(int type, String source) {
        final int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        final int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            FileLog.e("Nocta effects shader: " + GLES20.glGetShaderInfoLog(shader));
            GLES20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }

    private static Bitmap createAtlas() {
        final Bitmap bitmap = Bitmap.createBitmap(CELL * CELLS, CELL, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float center = CELL / 2f;

        // 0: soft round dot
        paint.setShader(new RadialGradient(
                center, center, center,
                new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(center, center, center, paint);
        paint.setShader(null);

        // 1: confetti strip
        paint.setColor(0xFFFFFFFF);
        canvas.save();
        canvas.translate(CELL, 0);
        final RectF confetti = new RectF(CELL * 0.08f, CELL * 0.26f, CELL * 0.92f, CELL * 0.74f);
        canvas.drawRoundRect(confetti, CELL * 0.12f, CELL * 0.12f, paint);
        canvas.restore();

        // 2: heart
        canvas.save();
        canvas.translate(CELL * 2f, 0);
        final Path heart = new Path();
        heart.moveTo(center, CELL * 0.88f);
        heart.cubicTo(CELL * 0.04f, CELL * 0.55f, CELL * 0.14f, CELL * 0.12f, center, CELL * 0.36f);
        heart.cubicTo(CELL * 0.86f, CELL * 0.12f, CELL * 0.96f, CELL * 0.55f, center, CELL * 0.88f);
        heart.close();
        canvas.drawPath(heart, paint);
        canvas.restore();

        // 3-5: emoji
        drawEmoji(canvas, 3, "🖕");
        drawEmoji(canvas, 4, "😂");
        drawEmoji(canvas, 5, "💩");

        // 6: snowflake
        canvas.save();
        canvas.translate(CELL * 6f, 0);
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(CELL * 0.07f);
        for (int a = 0; a < 3; a++) {
            final double angle = a * Math.PI / 3.0;
            final float dx = (float) Math.cos(angle) * CELL * 0.42f;
            final float dy = (float) Math.sin(angle) * CELL * 0.42f;
            canvas.drawLine(center - dx, center - dy, center + dx, center + dy, paint);
        }
        canvas.restore();

        // 7: ring
        canvas.save();
        canvas.translate(CELL * 7f, 0);
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(CELL * 0.09f);
        canvas.drawCircle(center, center, CELL * 0.36f, paint);
        canvas.restore();

        return bitmap;
    }

    private static void drawEmoji(Canvas canvas, int cell, String emoji) {
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(CELL * 0.82f);
        final Paint.FontMetrics metrics = textPaint.getFontMetrics();
        final float x = cell * CELL + CELL / 2f;
        final float y = CELL / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(emoji, x, y, textPaint);
    }
}
