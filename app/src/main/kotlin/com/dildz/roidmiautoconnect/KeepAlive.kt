package com.dildz.roidmiautoconnect

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plays an inaudible signal while the Roidmi is connected, so the Bluetooth stream never goes
 * idle and Maps prompts aren't delayed by the stream (or the Roidmi's silence gate) waking up.
 * No audio focus is taken, so Android just mixes it under whatever else is playing.
 *
 * ponytail: the mode picker exists only to find out which signal the Roidmi needs. Once one wins,
 * hardcode it and drop the picker.
 */
object KeepAlive {
  private const val RATE = 48_000
  private var track: AudioTrack? = null
  private var playing: String? = null

  /** Starts the mode from Prefs, or stops if it's off. Restarts if the mode changed. */
  fun start(context: Context) {
    val mode = Prefs.keepAlive(context)
    if (mode == playing) return
    stop()
    if (mode == Prefs.KEEPALIVE_OFF) return
    try {
      val samples = buffer(mode)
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
      playing = mode
      Connector.log("keep-alive: $mode on")
    } catch (e: Exception) {
      Connector.log("keep-alive: $mode failed", e)
    }
  }

  fun stop() {
    val t = track ?: return
    try {
      t.stop()
    } catch (_: IllegalStateException) {
    }
    t.release()
    Connector.log("keep-alive: $playing off")
    track = null
    playing = null
  }

  /** One second, so a 10 Hz sine loops seamlessly (10 whole cycles). */
  private fun buffer(mode: String) = ShortArray(RATE) { i ->
    when (mode) {
      Prefs.KEEPALIVE_SINE -> (sin(2 * PI * 10 * i / RATE) * 650).roundToInt() // ~2%, about -34 dBFS
      else -> Random.nextInt(-33, 34) // white noise, about -60 dBFS peak
    }.toShort()
  }
}
