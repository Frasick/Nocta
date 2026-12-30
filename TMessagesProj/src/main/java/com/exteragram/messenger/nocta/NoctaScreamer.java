/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.LoudnessEnhancer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;

/**
 * Plays one of the three bundled screamers inside a round video while it is
 * being recorded. The preview gets a TextureView overlay and loud speaker audio
 * with BassBoost; the encoders get a GL overlay and the decoded PCM is mixed
 * straight into the recorded sound so the sent circle is loud as well.
 */
public final class NoctaScreamer {

    public static final int COUNT = 3;
    public static final int SAMPLE_RATE = 48000;
    private static final float MIX_GAIN = 2.4f;

    private static final Object LOCK = new Object();
    private static final HashMap<Integer, short[]> audioCache = new HashMap<>();

    private static volatile int selectedIndex = 0;
    private static volatile int activeIndex = 0;
    private static volatile long token = 0;
    private static volatile boolean playing = false;
    private static Runnable completionCallback;

    private static short[] activeClip;
    private static int mixPos;
    private static boolean preloadStarted;

    private static TextureView previewView;
    private static MediaPlayer previewPlayer;
    private static Surface previewSurface;
    private static BassBoost previewBass;
    private static LoudnessEnhancer previewLoudness;
    private static TextureView.SurfaceTextureListener previewSurfaceListener;
    private static int previewVideoWidth;
    private static int previewVideoHeight;
    private static final Matrix previewMatrix = new Matrix();
    private static final Matrix identityMatrix = new Matrix();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    private NoctaScreamer() {
    }

    public static int resIdFor(int index) {
        if (index == 2) return R.raw.nocta_scrim_2;
        if (index == 3) return R.raw.nocta_scrim_3;
        return R.raw.nocta_scrim_1;
    }

    public static int getSelectedIndex() {
        return selectedIndex;
    }

    public static boolean isPlaying() {
        return playing;
    }

    static long currentToken() {
        return token;
    }

    static int currentActiveIndex() {
        return activeIndex;
    }

    /** Starts the chosen screamer once; the selection stays for this circle. */
    public static void select(Context context, int index) {
        select(context, index, null);
    }

    /** Starts the chosen screamer and runs the callback after it finishes playing. */
    public static void select(Context context, int index, Runnable onFinished) {
        if (context == null || index < 1 || index > COUNT) {
            return;
        }
        final Context app = context.getApplicationContext();
        final long myToken;
        synchronized (LOCK) {
            selectedIndex = index;
            activeIndex = index;
            token++;
            myToken = token;
            playing = true;
            completionCallback = onFinished;
            activeClip = audioCache.get(index);
            mixPos = 0;
        }
        ensurePreload(app);
        Runnable start = () -> startPreviewPlayback(app, myToken, index);
        if (Looper.myLooper() == Looper.getMainLooper()) {
            start.run();
        } else {
            mainHandler.post(start);
        }
    }

    public static void clearSelection() {
        selectedIndex = 0;
        stopPlayback();
    }

    public static void stopPlayback() {
        synchronized (LOCK) {
            playing = false;
            token++;
            completionCallback = null;
        }
        Runnable stop = () -> {
            releasePreviewResources();
            hidePreview();
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            stop.run();
        } else {
            mainHandler.post(stop);
        }
    }

    public static void reset() {
        selectedIndex = 0;
        stopPlayback();
    }

    public static void bindPreview(TextureView view) {
        if (view == null) {
            return;
        }
        if (previewView != view) {
            stopPlayback();
            previewView = view;
        }
        view.setVisibility(View.GONE);
        view.setAlpha(0f);
        view.setTransform(identityMatrix);
    }

    public static void unbindPreview(TextureView view) {
        if (view == null || previewView != view) {
            return;
        }
        stopPlayback();
        try {
            view.setSurfaceTextureListener(null);
            view.setVisibility(View.GONE);
        } catch (Throwable ignore) {
        }
        previewView = null;
    }

    public static void preload(Context context) {
        if (context == null) {
            return;
        }
        ensurePreload(context.getApplicationContext());
    }

    private static void ensurePreload(final Context app) {
        synchronized (LOCK) {
            if (preloadStarted) {
                return;
            }
            preloadStarted = true;
        }
        Thread thread = new Thread(() -> {
            for (int i = 1; i <= COUNT; i++) {
                boolean have;
                synchronized (LOCK) {
                    have = audioCache.containsKey(i);
                }
                if (have) {
                    continue;
                }
                short[] data = decodeResource(app, i);
                if (data == null || data.length == 0) {
                    continue;
                }
                synchronized (LOCK) {
                    audioCache.put(i, data);
                    if (playing && activeIndex == i && activeClip == null && mixPos == 0) {
                        activeClip = data;
                    }
                }
            }
        }, "NoctaScreamerPreload");
        thread.setDaemon(true);
        thread.start();
    }

    private static void startPreviewPlayback(final Context app, final long myToken, final int index) {
        synchronized (LOCK) {
            if (token != myToken || !playing) {
                return;
            }
        }
        releasePreviewResources();
        final TextureView view = previewView;
        if (view == null) {
            return;
        }
        previewVideoWidth = 0;
        previewVideoHeight = 0;
        view.setTransform(identityMatrix);
        view.setAlpha(0f);
        view.setVisibility(View.VISIBLE);
        final TextureView.SurfaceTextureListener listener = new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                startPreviewOnSurface(app, myToken, index, view);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
                updatePreviewTransform(view);
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surface) {
            }
        };
        previewSurfaceListener = listener;
        view.setSurfaceTextureListener(listener);
        if (view.isAvailable()) {
            startPreviewOnSurface(app, myToken, index, view);
        }
    }

    private static void startPreviewOnSurface(final Context app, final long myToken, final int index, final TextureView view) {
        synchronized (LOCK) {
            if (token != myToken || !playing) {
                return;
            }
        }
        if (previewPlayer != null) {
            return;
        }
        try {
            SurfaceTexture texture = view.getSurfaceTexture();
            if (texture == null) {
                return;
            }
            final MediaPlayer player = new MediaPlayer();
            final Surface surface = new Surface(texture);
            previewPlayer = player;
            previewSurface = surface;
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build());
            player.setDataSource(app, Uri.parse("android.resource://" + app.getPackageName() + "/" + resIdFor(index)));
            player.setSurface(surface);
            player.setLooping(false);
            player.setVolume(1f, 1f);
            player.setOnVideoSizeChangedListener((mp, width, height) -> {
                if (previewPlayer != mp) return;
                previewVideoWidth = width;
                previewVideoHeight = height;
                updatePreviewTransform(view);
            });
            player.setOnPreparedListener(mp -> {
                if (previewPlayer != mp) return;
                synchronized (LOCK) {
                    if (token != myToken || !playing) return;
                }
                enableBassBoost(mp);
                try {
                    view.setAlpha(1f);
                    mp.start();
                } catch (Throwable e) {
                    FileLog.e(e);
                    finishPreview(myToken, false);
                }
            });
            player.setOnCompletionListener(mp -> {
                if (previewPlayer == mp) {
                    finishPreview(myToken, true);
                }
            });
            player.setOnErrorListener((mp, what, extra) -> {
                if (previewPlayer == mp) {
                    finishPreview(myToken, false);
                }
                return true;
            });
            player.prepareAsync();
        } catch (Throwable e) {
            FileLog.e(e);
            finishPreview(myToken, false);
        }
    }

    private static void enableBassBoost(MediaPlayer mp) {
        try {
            if (previewBass != null) {
                previewBass.release();
                previewBass = null;
            }
            if (previewLoudness != null) {
                previewLoudness.release();
                previewLoudness = null;
            }
            int session = mp.getAudioSessionId();
            if (session != 0) {
                BassBoost bass = new BassBoost(0, session);
                bass.setStrength((short) 1000);
                bass.setEnabled(true);
                previewBass = bass;
                LoudnessEnhancer loudness = new LoudnessEnhancer(session);
                loudness.setTargetGain(1500);
                loudness.setEnabled(true);
                previewLoudness = loudness;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void finishPreview(long myToken) {
        finishPreview(myToken, false);
    }

    private static void finishPreview(long myToken, boolean completed) {
        final Runnable callback;
        synchronized (LOCK) {
            if (token != myToken) {
                return;
            }
            playing = false;
            token++;
            callback = completed ? completionCallback : null;
            completionCallback = null;
        }
        releasePreviewResources();
        hidePreview();
        if (callback != null) {
            mainHandler.post(callback);
        }
    }

    private static void releasePreviewResources() {
        if (previewSurfaceListener != null && previewView != null) {
            try {
                previewView.setSurfaceTextureListener(null);
            } catch (Throwable ignore) {
            }
        }
        previewSurfaceListener = null;
        MediaPlayer player = previewPlayer;
        previewPlayer = null;
        if (player != null) {
            try {
                player.setOnPreparedListener(null);
                player.setOnCompletionListener(null);
                player.setOnErrorListener(null);
                player.setOnVideoSizeChangedListener(null);
                try {
                    player.stop();
                } catch (Throwable ignore) {
                }
                player.release();
            } catch (Throwable ignore) {
            }
        }
        if (previewBass != null) {
            try {
                previewBass.release();
            } catch (Throwable ignore) {
            }
            previewBass = null;
        }
        if (previewLoudness != null) {
            try {
                previewLoudness.release();
            } catch (Throwable ignore) {
            }
            previewLoudness = null;
        }
        Surface surface = previewSurface;
        previewSurface = null;
        if (surface != null) {
            try {
                surface.release();
            } catch (Throwable ignore) {
            }
        }
        previewVideoWidth = 0;
        previewVideoHeight = 0;
    }

    private static void hidePreview() {
        TextureView view = previewView;
        if (view != null) {
            try {
                view.setAlpha(0f);
                view.setTransform(identityMatrix);
                view.setVisibility(View.GONE);
            } catch (Throwable ignore) {
            }
        }
    }

    private static void updatePreviewTransform(TextureView view) {
        if (view == null) {
            return;
        }
        int viewWidth = view.getWidth();
        int viewHeight = view.getHeight();
        if (viewWidth <= 0 || viewHeight <= 0 || previewVideoWidth <= 0 || previewVideoHeight <= 0) {
            return;
        }
        float scale = Math.max((float) viewWidth / previewVideoWidth, (float) viewHeight / previewVideoHeight);
        float scaledWidth = previewVideoWidth * scale;
        float scaledHeight = previewVideoHeight * scale;
        previewMatrix.reset();
        previewMatrix.setScale(scale, scale);
        previewMatrix.postTranslate((viewWidth - scaledWidth) / 2f, (viewHeight - scaledHeight) / 2f);
        view.setTransform(previewMatrix);
    }

    /** Mixes screamer audio into a 16-bit mono PCM byte array captured from the microphone. */
    public static void mixAudio(byte[] data, int length) {
        if (data == null || length < 2) {
            return;
        }
        final short[] clip;
        final long myToken;
        int pos;
        synchronized (LOCK) {
            if (!playing || activeClip == null || mixPos >= activeClip.length) {
                return;
            }
            clip = activeClip;
            pos = mixPos;
            myToken = token;
        }
        int samples = length / 2;
        int i = 0;
        while (i < samples && pos < clip.length) {
            int index = i * 2;
            short mic = (short) ((data[index] & 0xff) | ((data[index + 1] & 0xff) << 8));
            int mixed = mic + (int) (clip[pos] * MIX_GAIN);
            if (mixed > 32767) mixed = 32767;
            if (mixed < -32768) mixed = -32768;
            data[index] = (byte) (mixed & 0xff);
            data[index + 1] = (byte) ((mixed >> 8) & 0xff);
            i++;
            pos++;
        }
        synchronized (LOCK) {
            if (token == myToken && activeClip == clip) {
                mixPos = pos;
            }
        }
    }

    /** Mixes screamer audio into a direct ByteBuffer holding 16-bit mono PCM. */
    public static void mixAudio(ByteBuffer buffer, int length) {
        if (buffer == null || length < 2) {
            return;
        }
        final short[] clip;
        final long myToken;
        int pos;
        synchronized (LOCK) {
            if (!playing || activeClip == null || mixPos >= activeClip.length) {
                return;
            }
            clip = activeClip;
            pos = mixPos;
            myToken = token;
        }
        int samples = length / 2;
        int i = 0;
        while (i < samples && pos < clip.length) {
            int index = i * 2;
            int lo = buffer.get(index) & 0xff;
            int hi = buffer.get(index + 1) & 0xff;
            short mic = (short) (lo | (hi << 8));
            int mixed = mic + (int) (clip[pos] * MIX_GAIN);
            if (mixed > 32767) mixed = 32767;
            if (mixed < -32768) mixed = -32768;
            buffer.put(index, (byte) (mixed & 0xff));
            buffer.put(index + 1, (byte) ((mixed >> 8) & 0xff));
            i++;
            pos++;
        }
        synchronized (LOCK) {
            if (token == myToken && activeClip == clip) {
                mixPos = pos;
            }
        }
    }

    private static short[] decodeResource(Context context, int index) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        AssetFileDescriptor afd = null;
        try {
            afd = context.getResources().openRawResourceFd(resIdFor(index));
            if (afd == null) {
                return null;
            }
            extractor.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    format = candidate;
                    break;
                }
            }
            if (track < 0 || format == null) {
                return null;
            }
            extractor.selectTrack(track);
            int sourceRate = SAMPLE_RATE;
            int channels = 1;
            try {
                sourceRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            } catch (Throwable ignore) {
            }
            try {
                channels = Math.max(1, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
            } catch (Throwable ignore) {
            }
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime == null) {
                return null;
            }
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            while (!outputDone) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer input = codec.getInputBuffer(inIndex);
                        int size = input == null ? -1 : extractor.readSampleData(input, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outIndex >= 0) {
                    ByteBuffer output = codec.getOutputBuffer(outIndex);
                    if (output != null && info.size > 0) {
                        byte[] chunk = new byte[info.size];
                        output.position(info.offset);
                        output.limit(info.offset + info.size);
                        output.get(chunk);
                        out.write(chunk);
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }
            byte[] raw = out.toByteArray();
            if (raw.length == 0) {
                return null;
            }
            int frames = raw.length / (2 * channels);
            if (frames <= 0) {
                return null;
            }
            short[] mono = new short[frames];
            ByteBuffer bytes = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < frames; i++) {
                int sum = 0;
                for (int c = 0; c < channels; c++) {
                    sum += bytes.getShort();
                }
                mono[i] = (short) (sum / channels);
            }
            return resample(mono, sourceRate, SAMPLE_RATE);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (afd != null) {
                try {
                    afd.close();
                } catch (Throwable ignore) {
                }
            }
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Throwable ignore) {
                }
                try {
                    codec.release();
                } catch (Throwable ignore) {
                }
            }
            try {
                extractor.release();
            } catch (Throwable ignore) {
            }
        }
    }

    private static short[] resample(short[] input, int from, int to) {
        if (from == to || from <= 0 || input.length == 0) {
            return input;
        }
        int outLength = (int) (input.length * (long) to / from);
        if (outLength <= 0) {
            return input;
        }
        short[] out = new short[outLength];
        double step = (double) from / to;
        for (int i = 0; i < outLength; i++) {
            double position = i * step;
            int base = Math.min(input.length - 1, (int) position);
            int next = Math.min(input.length - 1, base + 1);
            float frac = (float) (position - base);
            out[i] = (short) (input[base] * (1f - frac) + input[next] * frac);
        }
        return out;
    }
}
