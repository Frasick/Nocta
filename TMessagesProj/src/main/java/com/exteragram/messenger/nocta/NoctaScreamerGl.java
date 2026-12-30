/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Draws the active screamer video over a square encoder frame. One instance is
 * owned by each GL renderer and must only be used on that renderer's thread.
 */
public final class NoctaScreamerGl {

    private static final String VERTEX_SHADER =
            "attribute vec2 aPosition;\n" +
            "attribute vec2 aTextureCoord;\n" +
            "uniform mat4 uSTMatrix;\n" +
            "varying vec2 vTextureCoord;\n" +
            "void main() {\n" +
            "   gl_Position = vec4(aPosition, 0.0, 1.0);\n" +
            "   vTextureCoord = (uSTMatrix * vec4(aTextureCoord, 0.0, 1.0)).xy;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 vTextureCoord;\n" +
            "uniform samplerExternalOES sTexture;\n" +
            "void main() {\n" +
            "   gl_FragColor = texture2D(sTexture, vTextureCoord);\n" +
            "}\n";

    private final FloatBuffer positions = ByteBuffer.allocateDirect(8 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final FloatBuffer texCoords = ByteBuffer.allocateDirect(8 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final float[] stMatrix = new float[16];

    private int program;
    private int positionHandle;
    private int textureCoordHandle;
    private int stMatrixHandle;
    private int samplerHandle;
    private int textureId;
    private SurfaceTexture surfaceTexture;
    private Surface surface;
    private MediaPlayer player;
    private long playerToken = -1;
    private int playerIndex = -1;
    private volatile boolean frameAvailable;
    private boolean prepared;
    private boolean hasFrame;
    private boolean finished;
    private int videoWidth;
    private int videoHeight;

    public NoctaScreamerGl() {
        texCoords.put(0f).put(0f)
                .put(1f).put(0f)
                .put(0f).put(1f)
                .put(1f).put(1f);
        texCoords.position(0);
    }

    public void draw(int width, int height) {
        if (!NoctaScreamer.isPlaying()) {
            stopPlayer();
            return;
        }
        long token = NoctaScreamer.currentToken();
        int index = NoctaScreamer.currentActiveIndex();
        if (token != playerToken || index != playerIndex) {
            stopPlayer();
            startPlayer(token, index);
        }
        if (surfaceTexture == null) {
            return;
        }
        try {
            if (frameAvailable) {
                frameAvailable = false;
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
                surfaceTexture.updateTexImage();
                surfaceTexture.getTransformMatrix(stMatrix);
                hasFrame = true;
            }
        } catch (Throwable e) {
            FileLog.e(e);
            stopPlayer();
            return;
        }
        if (!hasFrame || !prepared || program == 0) {
            return;
        }
        float aspect = videoWidth > 0 && videoHeight > 0
                ? (float) videoWidth / (float) videoHeight : 1f;
        float scaleX = aspect > 1f ? aspect : 1f;
        float scaleY = aspect < 1f ? 1f / aspect : 1f;
        positions.clear();
        positions.put(-scaleX).put(-scaleY)
                .put(scaleX).put(-scaleY)
                .put(-scaleX).put(scaleY)
                .put(scaleX).put(scaleY);
        positions.position(0);

        boolean blend = GLES20.glIsEnabled(GLES20.GL_BLEND);
        if (blend) {
            GLES20.glDisable(GLES20.GL_BLEND);
        }
        GLES20.glViewport(0, 0, width, height);
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glUniform1i(samplerHandle, 0);
        GLES20.glUniformMatrix4fv(stMatrixHandle, 1, false, stMatrix, 0);
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, positions);
        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glVertexAttribPointer(textureCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texCoords);
        GLES20.glEnableVertexAttribArray(textureCoordHandle);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(positionHandle);
        GLES20.glDisableVertexAttribArray(textureCoordHandle);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0);
        GLES20.glUseProgram(0);
        if (blend) {
            GLES20.glEnable(GLES20.GL_BLEND);
        }
    }

    public void release() {
        stopPlayer();
        if (program != 0) {
            GLES20.glDeleteProgram(program);
            program = 0;
        }
    }

    private void ensureProgram() {
        if (program != 0) {
            return;
        }
        int vertexShader = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragmentShader = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        if (vertexShader == 0 || fragmentShader == 0) {
            return;
        }
        int created = GLES20.glCreateProgram();
        GLES20.glAttachShader(created, vertexShader);
        GLES20.glAttachShader(created, fragmentShader);
        GLES20.glLinkProgram(created);
        int[] linked = new int[1];
        GLES20.glGetProgramiv(created, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) {
            FileLog.e("Nocta screamer link: " + GLES20.glGetProgramInfoLog(created));
            GLES20.glDeleteProgram(created);
            return;
        }
        program = created;
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
        textureCoordHandle = GLES20.glGetAttribLocation(program, "aTextureCoord");
        stMatrixHandle = GLES20.glGetUniformLocation(program, "uSTMatrix");
        samplerHandle = GLES20.glGetUniformLocation(program, "sTexture");
    }

    private void startPlayer(long token, int index) {
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        try {
            ensureProgram();
            int[] textures = new int[1];
            GLES20.glGenTextures(1, textures, 0);
            textureId = textures[0];
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0);

            final SurfaceTexture st = new SurfaceTexture(textureId);
            st.setDefaultBufferSize(720, 720);
            Looper looper = Looper.myLooper();
            if (looper != null) {
                Handler callbackHandler = new Handler(looper);
                st.setOnFrameAvailableListener(surface -> frameAvailable = true, callbackHandler);
            } else {
                st.setOnFrameAvailableListener(surface -> frameAvailable = true);
            }
            surfaceTexture = st;
            surface = new Surface(st);
            final MediaPlayer mp = new MediaPlayer();
            player = mp;
            playerToken = token;
            playerIndex = index;
            prepared = false;
            finished = false;
            hasFrame = false;
            frameAvailable = false;
            videoWidth = 0;
            videoHeight = 0;
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build());
            mp.setDataSource(context, Uri.parse("android.resource://" + context.getPackageName() + "/" + NoctaScreamer.resIdFor(index)));
            mp.setSurface(surface);
            mp.setVolume(0f, 0f);
            mp.setLooping(false);
            mp.setOnPreparedListener(mediaPlayer -> {
                if (player != mediaPlayer) return;
                prepared = true;
                try {
                    mediaPlayer.start();
                } catch (Throwable e) {
                    FileLog.e(e);
                    finished = true;
                }
            });
            mp.setOnVideoSizeChangedListener((mediaPlayer, width, height) -> {
                if (player != mediaPlayer) return;
                videoWidth = width;
                videoHeight = height;
            });
            mp.setOnCompletionListener(mediaPlayer -> {
                if (player == mediaPlayer) {
                    finished = true;
                }
            });
            mp.setOnErrorListener((mediaPlayer, what, extra) -> {
                if (player == mediaPlayer) {
                    finished = true;
                }
                return true;
            });
            mp.prepareAsync();
        } catch (Throwable e) {
            FileLog.e(e);
            stopPlayer();
        }
    }

    private void stopPlayer() {
        frameAvailable = false;
        MediaPlayer mp = player;
        player = null;
        if (mp != null) {
            try {
                mp.setOnPreparedListener(null);
                mp.setOnCompletionListener(null);
                mp.setOnErrorListener(null);
                mp.setOnVideoSizeChangedListener(null);
                try {
                    mp.stop();
                } catch (Throwable ignore) {
                }
                mp.release();
            } catch (Throwable ignore) {
            }
        }
        Surface s = surface;
        surface = null;
        if (s != null) {
            try {
                s.release();
            } catch (Throwable ignore) {
            }
        }
        SurfaceTexture st = surfaceTexture;
        surfaceTexture = null;
        if (st != null) {
            try {
                st.setOnFrameAvailableListener(null);
                st.release();
            } catch (Throwable ignore) {
            }
        }
        if (textureId != 0) {
            try {
                GLES20.glDeleteTextures(1, new int[]{textureId}, 0);
            } catch (Throwable ignore) {
            }
            textureId = 0;
        }
        prepared = false;
        finished = false;
        hasFrame = false;
        playerToken = -1;
        playerIndex = -1;
    }

    private static int compile(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        if (shader == 0) {
            return 0;
        }
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            FileLog.e("Nocta screamer shader: " + GLES20.glGetShaderInfoLog(shader));
            GLES20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }
}
