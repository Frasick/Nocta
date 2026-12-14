/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Environment
import com.exteragram.messenger.soundpad
import org.telegram.messenger.FileLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Soundpad for voice messages: a sound picked from the soundpad folder is mixed straight into the
 * PCM the recorder is about to encode, so only the other side hears it. Nothing is played through
 * the speaker, and every sound is decoded once and cached as 48 kHz mono.
 */
object NoctaSoundpad {

    const val SAMPLE_RATE = 48000
    const val FOLDER_NAME = "Nocta/Soundpad"

    private val EXTENSIONS = setOf("mp3", "ogg", "oga", "opus", "wav", "m4a", "aac", "flac", "mp4", "3gp")

    private val lock = Any()
    private val cache = HashMap<String, ShortArray>()

    private var clip: ShortArray? = null
    private var clipName: String? = null
    private var position = 0
    private var playing = false
    private var paused = false
    private var looping = false

    /** True while the recorder has to mix our samples in. */
    @JvmStatic
    fun isMixNeeded(): Boolean = soundpad

    fun folder(): File {
        @Suppress("DEPRECATION")
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(dir, FOLDER_NAME)
    }

    fun ensureFolder(): File {
        val dir = folder()
        try {
            if (!dir.exists()) {
                dir.mkdirs()
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
        return dir
    }

    fun list(): List<File> {
        val dir = folder()
        val files = try {
            dir.listFiles()
        } catch (t: Throwable) {
            FileLog.e(t)
            null
        } ?: return emptyList()
        return files
            .filter { it.isFile && it.extension.lowercase() in EXTENSIONS }
            .sortedBy { it.name.lowercase() }
    }

    fun name(file: File): String = file.nameWithoutExtension

    fun label(): String? = synchronized(lock) { clipName }

    fun isPlaying(): Boolean = synchronized(lock) { playing && !paused }

    fun isPaused(): Boolean = synchronized(lock) { playing && paused }

    fun isLooping(): Boolean = synchronized(lock) { looping }

    fun setLooping(value: Boolean) {
        synchronized(lock) { looping = value }
    }

    fun positionMs(): Int = synchronized(lock) { position * 1000 / SAMPLE_RATE }

    fun durationMs(): Int = synchronized(lock) { (clip?.size ?: 0) * 1000 / SAMPLE_RATE }

    fun play(file: File) {
        val data = load(file) ?: return
        synchronized(lock) {
            clip = data
            clipName = name(file)
            position = 0
            playing = true
            paused = false
        }
    }

    fun togglePause() {
        synchronized(lock) {
            if (!playing) {
                return
            }
            paused = !paused
        }
    }

    fun stop() {
        synchronized(lock) {
            playing = false
            paused = false
            position = 0
        }
    }

    fun seekTo(ms: Int) {
        synchronized(lock) {
            val size = clip?.size ?: return
            position = (ms.toLong() * SAMPLE_RATE / 1000).toInt().coerceIn(0, size - 1)
        }
    }

    /** Switches to the neighbouring sound in the folder; used by the player buttons. */
    fun step(forward: Boolean): Boolean {
        val files = list()
        if (files.isEmpty()) {
            return false
        }
        val current = synchronized(lock) { clipName }
        var index = files.indexOfFirst { name(it) == current }
        if (index < 0) {
            index = if (forward) -1 else 0
        }
        val next = ((index + if (forward) 1 else -1) + files.size) % files.size
        play(files[next])
        return true
    }

    /**
     * Adds the sound into a raw 16-bit PCM buffer read from the microphone.
     * Sample values are clamped, so a loud sound never overdrives the encoder.
     */
    @JvmStatic
    fun mix(buffer: ByteBuffer, length: Int) {
        if (!soundpad) {
            return
        }
        val data: ShortArray
        var pos: Int
        var loop: Boolean
        synchronized(lock) {
            if (!playing || paused) {
                return
            }
            data = clip ?: return
            pos = position
            loop = looping
        }
        val samples = length / 2
        var consumed = 0
        for (i in 0 until samples) {
            if (pos >= data.size) {
                if (!loop) {
                    break
                }
                pos = 0
            }
            val index = i * 2
            val mixed = buffer.getShort(index) + data[pos]
            buffer.putShort(index, mixed.coerceIn(-32768, 32767).toShort())
            pos++
            consumed++
        }
        synchronized(lock) {
            position = pos
            if (pos >= data.size && !loop) {
                playing = false
            }
        }
        if (consumed == 0) {
            stop()
        }
    }

    private fun load(file: File): ShortArray? {
        val key = file.absolutePath + ":" + file.length() + ":" + file.lastModified()
        synchronized(cache) {
            cache[key]?.let { return it }
        }
        val decoded = decode(file) ?: return null
        synchronized(cache) {
            if (cache.size > 24) {
                cache.clear()
            }
            cache[key] = decoded
        }
        return decoded
    }

    private fun decode(file: File): ShortArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    track = i
                    format = candidate
                    break
                }
            }
            if (track < 0 || format == null) {
                return null
            }
            extractor.selectTrack(track)
            val sourceRate = runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(SAMPLE_RATE)
            val channels = runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(1).coerceAtLeast(1)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val out = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val input = codec.getInputBuffer(inIndex)
                        val size = if (input == null) -1 else extractor.readSampleData(input, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex >= 0) {
                    val output = codec.getOutputBuffer(outIndex)
                    if (output != null && info.size > 0) {
                        val chunk = ByteArray(info.size)
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        output.get(chunk)
                        out.write(chunk)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }

            val raw = out.toByteArray()
            if (raw.isEmpty()) {
                return null
            }
            val frames = raw.size / (2 * channels)
            if (frames <= 0) {
                return null
            }
            val mono = ShortArray(frames)
            val bytes = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                var sum = 0
                for (c in 0 until channels) {
                    sum += bytes.getShort()
                }
                mono[i] = (sum / channels).toShort()
            }
            return resample(mono, sourceRate, SAMPLE_RATE)
        } catch (t: Throwable) {
            FileLog.e(t)
            return null
        } finally {
            try {
                codec?.stop()
            } catch (_: Throwable) {
            }
            try {
                codec?.release()
            } catch (_: Throwable) {
            }
            try {
                extractor.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun resample(input: ShortArray, from: Int, to: Int): ShortArray {
        if (from == to || from <= 0 || input.isEmpty()) {
            return input
        }
        val out = ShortArray((input.size.toLong() * to / from).toInt())
        val step = from.toDouble() / to.toDouble()
        for (i in out.indices) {
            val pos = i * step
            val base = pos.toInt().coerceIn(0, input.size - 1)
            val next = (base + 1).coerceAtMost(input.size - 1)
            val frac = (pos - base).toFloat()
            out[i] = (input[base] * (1f - frac) + input[next] * frac).toInt().toShort()
        }
        return out
    }
}
