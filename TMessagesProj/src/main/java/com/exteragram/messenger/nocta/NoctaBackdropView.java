package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Nocta settings backdrop: deep night gradient, big soft blue blobs and
 * a few four-point sparkles, like the reference Nocta design.
 */
public class NoctaBackdropView extends View {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path starPath = new Path();

    public NoctaBackdropView(Context context) {
        super(context);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth();
        final float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }

        bgPaint.setShader(new LinearGradient(0f, 0f, w, h,
                new int[]{0xFF0B1232, 0xFF070B1D, 0xFF04060F},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, bgPaint);

        drawBlob(canvas, w * 0.95f, h * 0.055f, w * 0.64f, 0xEE5E7DFF, 0x883A52E6);
        drawBlob(canvas, w * 1.02f, h * 0.16f, w * 0.48f, 0xCC24379B, 0x55101B55);
        drawBlob(canvas, w * -0.02f, h * 0.28f, w * 0.52f, 0xCC3D5BE0, 0x771E2F86);
        drawBlob(canvas, w * 0.04f, h * 0.49f, w * 0.42f, 0xAA243889, 0x44101C57);
        drawBlob(canvas, w * 0.98f, h * 0.47f, w * 0.46f, 0x99263A96, 0x44111C58);
        drawBlob(canvas, w * 0.05f, h * 1.0f, w * 0.50f, 0xBB1A2B78, 0x55101A4E);
        drawBlob(canvas, w * 0.95f, h * 0.98f, w * 0.44f, 0xAA1B2C76, 0x44101A4E);

        drawSparkle(canvas, w * 0.17f, h * 0.215f, w * 0.032f, 0xFF9DB8FF);
        drawSparkle(canvas, w * 0.82f, h * 0.155f, w * 0.055f, 0xFFA9C1FF);
        drawSparkle(canvas, w * 0.90f, h * 0.33f, w * 0.018f, 0xAA9DB8FF);
        drawSparkle(canvas, w * 0.08f, h * 0.115f, w * 0.016f, 0x889DB8FF);

        super.onDraw(canvas);
    }

    private void drawBlob(Canvas canvas, float cx, float cy, float radius, int center, int mid) {
        blobPaint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{center, mid, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, blobPaint);
    }

    private void drawSparkle(Canvas canvas, float cx, float cy, float r, int color) {
        starPath.reset();
        starPath.moveTo(cx, cy - r);
        starPath.quadTo(cx, cy, cx + r, cy);
        starPath.quadTo(cx, cy, cx, cy + r);
        starPath.quadTo(cx, cy, cx - r, cy);
        starPath.quadTo(cx, cy, cx, cy - r);
        starPath.close();
        starPaint.setColor(color);
        canvas.drawPath(starPath, starPaint);
    }
}
