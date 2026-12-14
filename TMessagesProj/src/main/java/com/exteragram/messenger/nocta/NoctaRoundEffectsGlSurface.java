/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.graphics.Bitmap;
import android.opengl.GLES20;

import org.telegram.messenger.FileLog;

/**
 * Composites the Nocta round-video effects into the Camera2 recording pipeline.
 * Called from the GL thread of {@code RoundVideoGlProcessor} right after the
 * camera frame has been drawn onto the encoder surface.
 */
public final class NoctaRoundEffectsGlSurface {

    private static NoctaEffectsGl effectsGl;
    private static Bitmap bitmap;

    private NoctaRoundEffectsGlSurface() {
    }

    /** The GL context of the recorder was recreated: drop the stale program. */
    public static void reset() {
        effectsGl = null;
    }

    public static void composite(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (!NoctaRoundEffects.isActive()) {
            return;
        }
        try {
            if (bitmap == null || bitmap.isRecycled()
                    || bitmap.getWidth() != width || bitmap.getHeight() != height) {
                if (bitmap != null) {
                    bitmap.recycle();
                }
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            }
            NoctaRoundEffects.render(bitmap);
            if (effectsGl == null) {
                effectsGl = new NoctaEffectsGl();
            }
            GLES20.glViewport(0, 0, width, height);
            final boolean blendEnabled = GLES20.glIsEnabled(GLES20.GL_BLEND);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            effectsGl.draw(bitmap);
            if (!blendEnabled) {
                GLES20.glDisable(GLES20.GL_BLEND);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
