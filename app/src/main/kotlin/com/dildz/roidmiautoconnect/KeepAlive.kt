package com.dildz.roidmiautoconnect

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Plays an inaudible 10 Hz tone while the Roidmi is connected, so the Bluetooth stream never goes
 * idle and Maps prompts aren't delayed by the stream (or the Roidmi's silence gate) waking up.
 * No audio focus is taken, so Android just mixes it under whatever else is playing.
 * White noise was also tried: it was audible as extra hiss, the 10 Hz tone wasn't.
 */
object KeepAlive {
  private const val RATE = 48_000
  private var track: AudioTrack? = null

  fun start() {
    if (track != null) return
    try {
      // One second, so the 10 Hz sine loops seamlessly (10 whole cycles). ~2%, about -34 dBFS.
      val samples = ShortArray(RATE) { i -> (sin(2 * PI * 10 * i / RATE) * 650).roundToInt().toShort() }
      val t = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build())
        .setAudioFormat(AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(RATE)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build())
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(samples.size * 2)
        .build()
      t.write(samples, 0, samples.size)
      t.setLoopPoints(0, samples.size, -1)
      t.play()
      track = t
      Connector.log("keep-alive on")
    } catch (e: Exception) {
      Connector.log("keep-alive failed", e)
    }
  }

  fun stop() {
    val t = track ?: return
    try {
      t.stop()
    } catch (_: IllegalStateException) {
    }
    t.release()
    Connector.log("keep-alive off")
    track = null
  }
}
