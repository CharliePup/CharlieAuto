package app.layby

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process

/**
 * "Phone screen on the car" with sound (GitHub #27): screen sharing only carries the picture, so an app's sound
 * stayed on the phone. With this on, Layby also takes the shared apps' sound (Android 10+, from the same sharing
 * permission) and plays it as its own media, which Android Auto sends to the car. Nothing is recorded or kept:
 * the sound goes straight from one to the other. Apps that forbid it (many streaming apps) stay silent here.
 */
object MirrorAudio {
    private const val KEY = "mirror_sound"
    fun on(c: Context) = Prefs.sp(c).getBoolean(KEY, false)
    fun set(c: Context, v: Boolean) = Prefs.sp(c).edit().putBoolean(KEY, v).apply()
    fun supported() = Build.VERSION.SDK_INT >= 29
    fun allowed(c: Context) = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @Volatile private var thread: Thread? = null
    @Volatile private var running = false

    // Each start has its own number: an earlier capture still finishing (stuck in read() on a silent app) ends
    // instead of carrying on next to the new one, and its clean-up can't switch the new one off.
    @Volatile private var gen = 0
    @Volatile private var rec: AudioRecord? = null

    fun start(c: Context, p: MediaProjection) {
        if (!supported() || !on(c) || !allowed(c) || running) return
        running = true
        val g = ++gen
        thread = Thread({ pump(c, p, g) }, "Layby-mirror-sound").apply { priority = Thread.MAX_PRIORITY; start() }
    }

    fun stop() {
        running = false; thread = null; gen++
        try { rec?.stop() } catch (_: Exception) {} // wakes a read() that waits for sound
    }

    @android.annotation.SuppressLint("MissingPermission", "NewApi")
    private fun pump(c: Context, p: MediaProjection, g: Int) {
        val rate = 48000
        val inFmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
        val outFmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
        var rec: AudioRecord? = null; var out: AudioTrack? = null
        val mine = { running && g == gen }
        try {
            val cfg = AudioPlaybackCaptureConfiguration.Builder(p)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .excludeUid(Process.myUid()) // never Layby's own sound (it would loop)
                .build()
            rec = AudioRecord.Builder().setAudioFormat(inFmt).setBufferSizeInBytes(min * 2).setAudioPlaybackCaptureConfig(cfg).build()
            if (!mine()) return
            MirrorAudio.rec = rec
            out = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(outFmt).setBufferSizeInBytes(min * 2).setTransferMode(AudioTrack.MODE_STREAM)
                .apply { if (Build.VERSION.SDK_INT >= 26) setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY) }
                .build()
            rec.startRecording(); out.play()
            val buf = ByteArray(min)
            while (mine() && Mirror.isRunning) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) out.write(buf, 0, n) else if (n < 0) break
            }
        } catch (e: Exception) {
            CrashLog.note("Mirror sound: ${e.javaClass.simpleName}")
        } finally {
            try { rec?.stop() } catch (_: Exception) {}; try { rec?.release() } catch (_: Exception) {}
            try { out?.stop() } catch (_: Exception) {}; try { out?.release() } catch (_: Exception) {}
            if (g == gen) { running = false; if (MirrorAudio.rec === rec) MirrorAudio.rec = null }
        }
    }
}
