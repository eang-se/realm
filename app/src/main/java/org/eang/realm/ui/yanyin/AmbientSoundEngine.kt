package org.eang.realm.ui.yanyin

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class AmbientSoundEngine {

    enum class Preset(val id: String, val title: String, val subtitle: String) {
        RAIN("rain", "细雨落檐", "轻柔雨声与粉红噪声"),
        OCEAN("ocean", "海潮汐声", "舒缓浪涌低频白噪"),
        WIND("wind", "松林清风", "柔和山风呼啸律动"),
        BROWN("brown", "暖棕专注", "沉浸阅读与助眠声景")
    }

    @Volatile
    private var playing = false

    @Volatile
    private var currentPreset: Preset? = null

    @Volatile
    private var volume: Float = 0.55f

    private var workerThread: Thread? = null

    fun activePreset(): Preset? = if (playing) currentPreset else null

    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
    }

    fun toggle(preset: Preset): Preset? {
        if (playing && currentPreset == preset) {
            stop()
            return null
        }
        start(preset)
        return preset
    }

    fun start(preset: Preset) {
        stop()
        currentPreset = preset
        playing = true

        workerThread = thread(start = true, name = "RealmAmbientAudio") {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: run {
                playing = false
                currentPreset = null
                return@thread
            }

            val buffer = ShortArray(2048)
            val rand = Random(System.nanoTime())
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var brown = 0.0
            var phase = 0.0

            try {
                track.play()
                while (playing) {
                    val gain = volume.toDouble()
                    for (i in buffer.indices) {
                        val white = rand.nextDouble() * 2.0 - 1.0
                        val sample = when (preset) {
                            Preset.RAIN -> {
                                b0 = 0.997 * b0 + white * 0.029
                                b1 = 0.985 * b1 + white * 0.032
                                b2 = 0.950 * b2 + white * 0.048
                                val drop = if (rand.nextInt(900) == 0) (rand.nextDouble() - 0.5) * 0.45 else 0.0
                                (b0 + b1 + b2 + white * 0.045 + drop) * 0.42
                            }
                            Preset.OCEAN -> {
                                brown = (brown + 0.025 * white) / 1.025
                                val lfo = 0.45 + 0.55 * (0.5 + 0.5 * sin(phase))
                                phase += 2.0 * PI * 0.11 / sampleRate
                                brown * 2.4 * lfo
                            }
                            Preset.WIND -> {
                                b0 = 0.992 * b0 + white * 0.045
                                b1 = 0.96 * b1 + b0 * 0.12
                                val gust = 0.5 + 0.5 * sin(phase)
                                phase += 2.0 * PI * 0.17 / sampleRate
                                b1 * (0.65 + 0.6 * gust)
                            }
                            Preset.BROWN -> {
                                brown = (brown + 0.02 * white) / 1.02
                                brown * 2.8
                            }
                        }
                        val scaled = (sample * gain * 24000.0).coerceIn(-32000.0, 32000.0)
                        buffer[i] = scaled.toInt().toShort()
                    }
                    track.write(buffer, 0, buffer.size)
                }
            } catch (_: Exception) {
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun stop() {
        playing = false
        currentPreset = null
        workerThread?.let { t ->
            runCatching { t.join(250) }
        }
        workerThread = null
    }
}
