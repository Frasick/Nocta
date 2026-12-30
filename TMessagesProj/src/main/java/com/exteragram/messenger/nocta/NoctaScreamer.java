package com.exteragram.messenger.nocta;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;

/**
 * Nocta screamer player: plays one of the three bundled videos right over a round
 * video circle, with sound, cropping it to fill the whole circle.
 */
public final class NoctaScreamer {

    private static CircleOverlay currentOverlay;
    private static MediaPlayer currentPlayer;

    private NoctaScreamer() {
    }

    public static void play(Context context, View anchor, int index, MessageObject messageObject, int localX, int localY, int size) {
        Activity activity = AndroidUtilities.findActivity(context);
        if (activity == null || anchor == null || size <= 0 || activity.isFinishing()) {
            return;
        }
        stop();
        try {
            if (messageObject != null && MediaController.getInstance().isPlayingMessage(messageObject)) {
                MediaController.getInstance().pauseMessage(messageObject);
            }
            View root = activity.getWindow().getDecorView();
            if (!(root instanceof ViewGroup)) {
                return;
            }
            int[] anchorLoc = new int[2];
            int[] rootLoc = new int[2];
            anchor.getLocationOnScreen(anchorLoc);
            root.getLocationOnScreen(rootLoc);
            int left = anchorLoc[0] - rootLoc[0] + localX;
            int top = anchorLoc[1] - rootLoc[1] + localY;
            final int resId = index == 1 ? R.raw.nocta_scrim_2 : index == 2 ? R.raw.nocta_scrim_3 : R.raw.nocta_scrim_1;
            final CircleOverlay overlay = new CircleOverlay(activity, resId);
            overlay.setClickable(true);
            overlay.setOnClickListener(v -> stop());
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.leftMargin = left;
            lp.topMargin = top;
            ((ViewGroup) root).addView(overlay, lp);
            currentOverlay = overlay;
        } catch (Throwable e) {
            FileLog.e(e);
            stop();
        }
    }

    public static void stop() {
        final CircleOverlay overlay = currentOverlay;
        currentOverlay = null;
        final MediaPlayer player = currentPlayer;
        currentPlayer = null;
        try {
            if (player != null) {
                player.setOnCompletionListener(null);
                player.setOnErrorListener(null);
                try {
                    player.stop();
                } catch (Throwable ignore) {
                }
                player.release();
            }
        } catch (Throwable ignore) {
        }
        if (overlay != null) {
            try {
                if (overlay.texture != null) {
                    overlay.texture.setSurfaceTextureListener(null);
                }
                ViewGroup parent = (ViewGroup) overlay.getParent();
                if (parent != null) {
                    parent.removeView(overlay);
                }
            } catch (Throwable ignore) {
            }
        }
    }

    private static final class CircleOverlay extends FrameLayout implements TextureView.SurfaceTextureListener, MediaPlayer.OnPreparedListener, MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener, MediaPlayer.OnVideoSizeChangedListener {
        private final int resId;
        private final Path clipPath = new Path();
        private final TextureView texture;
        private MediaPlayer player;
        private Surface surface;
        private int videoWidth;
        private int videoHeight;

        CircleOverlay(Context context, int resId) {
            super(context);
            this.resId = resId;
            setWillNotDraw(false);
            setBackgroundColor(Color.TRANSPARENT);
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setOval(0, 0, view.getWidth(), view.getHeight());
                }
            });
            texture = new TextureView(context);
            texture.setOpaque(true);
            texture.setSurfaceTextureListener(this);
            addView(texture, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            clipPath.reset();
            clipPath.addOval(0, 0, w, h, Path.Direction.CW);
            applyTransform();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int save = canvas.save();
            if (getWidth() > 0 && getHeight() > 0) {
                canvas.clipPath(clipPath);
            }
            super.dispatchDraw(canvas);
            canvas.restoreToCount(save);
        }

        @Override
        public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int width, int height) {
            if (currentOverlay != this) {
                return;
            }
            try {
                surface = new Surface(surfaceTexture);
                player = new MediaPlayer();
                currentPlayer = player;
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build());
                player.setDataSource(getContext(), Uri.parse("android.resource://" + getContext().getPackageName() + "/" + resId));
                player.setSurface(surface);
                player.setLooping(false);
                player.setOnPreparedListener(this);
                player.setOnCompletionListener(this);
                player.setOnErrorListener(this);
                player.setOnVideoSizeChangedListener(this);
                player.prepareAsync();
            } catch (Throwable e) {
                FileLog.e(e);
                stop();
            }
        }

        @Override
        public void onSurfaceTextureSizeChanged(SurfaceTexture surfaceTexture, int width, int height) {
            applyTransform();
        }

        @Override
        public boolean onSurfaceTextureDestroyed(SurfaceTexture surfaceTexture) {
            return true;
        }

        @Override
        public void onSurfaceTextureUpdated(SurfaceTexture surfaceTexture) {
        }

        @Override
        public void onPrepared(MediaPlayer mp) {
            if (currentOverlay != this) {
                return;
            }
            try {
                applyTransform();
                mp.start();
            } catch (Throwable e) {
                FileLog.e(e);
                stop();
            }
        }

        @Override
        public void onCompletion(MediaPlayer mp) {
            stop();
        }

        @Override
        public boolean onError(MediaPlayer mp, int what, int extra) {
            stop();
            return true;
        }

        @Override
        public void onVideoSizeChanged(MediaPlayer mp, int width, int height) {
            videoWidth = width;
            videoHeight = height;
            applyTransform();
        }

        private void applyTransform() {
            int viewWidth = getWidth();
            int viewHeight = getHeight();
            if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) {
                return;
            }
            float scale = Math.max((float) viewWidth / videoWidth, (float) viewHeight / videoHeight);
            float scaledWidth = videoWidth * scale;
            float scaledHeight = videoHeight * scale;
            Matrix matrix = new Matrix();
            matrix.setScale(scale, scale);
            matrix.postTranslate((viewWidth - scaledWidth) / 2f, (viewHeight - scaledHeight) / 2f);
            texture.setTransform(matrix);
        }
    }
}
