package com.dildz.roidmiautoconnect

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Connects the Roidmi over A2DP, using the hidden connect()/disconnect() by reflection
 * (proven on the A36 by the spike, see docs/research.md).
 *
 * One attempt: it waits for the stack to finish (~2 s when the Roidmi is on, ~13 s paging when
 * it's off), then after a failure automatic triggers are ignored for 30 s. Manual taps (tile,
 * button) skip the cooldown. Each failed attempt makes One UI show a "couldn't connect" toast,
 * which is why there's no retry.
 *
 * Everything runs on the main thread, so there's no locking.
 */
@SuppressLint("MissingPermission") // every Bluetooth call is in try/catch for SecurityException
object Connector {
  private const val TAG = "RoidmiConnector"
  private const val COOLDOWN_MS = 30_000L
  private const val MAX_WAIT_MS = 30_000L // cap on the attempt in case the state sticks at "connecting"

  private val main = Handler(Looper.getMainLooper())
  private lateinit var app: Context
  private var a2dp: BluetoothA2dp? = null
  private var requested = false
  private var pending: (() -> Unit)? = null
  private var cooldownUntil = 0L

  /** True while the attempt is running. */
  var busy = false
    private set(value) {
      field = value
      notifyChange()
    }

  /** The tile and the main screen add themselves while visible, so they redraw on changes. */
  val listeners = mutableSetOf<() -> Unit>()

  private fun notifyChange() = listeners.toList().forEach { it() }

  private val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

  /**
   * Logs to logcat and to events.log, which survives reboots and logcat's ring buffer.
   * Rotation: at 64 KB the file becomes events.1.log (replacing the old one), so 128 KB max.
   * It lives in the app's external files folder so adb can read it from a release build too:
   * adb pull /sdcard/Android/data/com.dildz.roidmiautoconnect/files/
   */
  fun log(msg: String, e: Throwable? = null) {
    if (e == null) Log.i(TAG, msg) else Log.e(TAG, msg, e)
    if (!::app.isInitialized) return
    try {
      val dir = app.getExternalFilesDir(null) ?: return
      val f = File(dir, "events.log")
      if (f.length() > 64 * 1024) f.renameTo(File(dir, "events.1.log"))
      f.appendText("${stamp.format(Date())} $msg${e?.let { " ($it)" } ?: ""}\n")
    } catch (_: Exception) {
      // logging must never break connecting
    }
  }

  /** Gets the A2DP proxy once for the life of the process. Safe to call repeatedly. */
  fun init(context: Context) {
    app = context.applicationContext
    if (requested) return
    requested = true
    try {
      app.getSystemService(BluetoothManager::class.java).adapter.getProfileProxy(app, object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
          log("service started")
          a2dp = proxy as BluetoothA2dp
          pending?.invoke()
          pending = null
          if (isConnected()) KeepAlive.start(app) // already connected when the process started
          notifyChange()
        }

        override fun onServiceDisconnected(profile: Int) {
          a2dp = null
        }
      }, BluetoothProfile.A2DP)
    } catch (e: SecurityException) {
      requested = false // no permission yet; try again next time
      log("getProfileProxy failed", e)
      return
    }
    // Records every Roidmi state change, including ones we didn't cause (key out, power cut).
    app.registerReceiver(object : BroadcastReceiver() {
      override fun onReceive(c: Context, i: Intent) {
        val dev = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        if (dev?.address != Prefs.device(app)) return
        val st = when (i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)) {
          BluetoothProfile.STATE_CONNECTED -> "connected"
          BluetoothProfile.STATE_CONNECTING -> "connecting"
          BluetoothProfile.STATE_DISCONNECTING -> "disconnecting"
          else -> "disconnected"
        }
        log("roidmi: $st")
        if (st == "connected") KeepAlive.start(app) else KeepAlive.stop()
      }
    }, IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED), Context.RECEIVER_EXPORTED) // sent by the Bluetooth app, not the system, so NOT_EXPORTED never receives it
  }

  private fun device(): BluetoothDevice? {
    val addr = Prefs.device(app) ?: return null
    return try {
      app.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(addr)
    } catch (e: IllegalArgumentException) {
      null
    }
  }

  fun isConnected(): Boolean = state() == BluetoothProfile.STATE_CONNECTED

  private fun state(): Int? {
    if (!::app.isInitialized) return null
    val proxy = a2dp ?: return null
    val dev = device() ?: return null
    return try {
      proxy.getConnectionState(dev)
    } catch (e: SecurityException) {
      null
    }
  }

  /** manual = a deliberate tap (tile or button), which skips the cooldown. */
  fun connect(context: Context, why: String, manual: Boolean) {
    init(context)
    if (a2dp == null) {
      pending = { connect(context, why, manual) }
      return
    }
    if (device() == null) {
      log("$why: no Roidmi picked")
      return
    }
    when {
      isConnected() -> return
      busy -> return
      !manual && SystemClock.elapsedRealtime() < cooldownUntil -> {
        log("$why: in cooldown")
        return
      }
    }
    log("$why: connecting")
    busy = true
    attempt()
  }

  fun disconnect(context: Context) {
    init(context)
    log("disconnect() returned ${callHidden("disconnect")}")
    // The stack finishes a disconnect in well under a second (measured ~70 ms); redraw after it.
    main.postDelayed(::notifyChange, 800)
  }

  private fun attempt() {
    if (isConnected()) return done(true)
    val ok = callHidden("connect")
    log("connect() returned $ok")
    if (ok != true) return done(false)
    awaitResult(SystemClock.elapsedRealtime())
  }

  // ponytail: 1 s state poll, only while an attempt is running (seconds per trip).
  // Switch to the A2DP state broadcast if this ever runs often enough to matter.
  private fun awaitResult(startedAt: Long) {
    main.postDelayed({
      val waited = SystemClock.elapsedRealtime() - startedAt
      when {
        isConnected() -> done(true)
        state() == BluetoothProfile.STATE_CONNECTING && waited < MAX_WAIT_MS -> awaitResult(startedAt)
        else -> done(isConnected())
      }
    }, 1_000)
  }

  private fun done(connected: Boolean) {
    if (!connected) cooldownUntil = SystemClock.elapsedRealtime() + COOLDOWN_MS
    log(if (connected) "connected" else "gave up, cooldown 30s")
    busy = false
  }

  /** Returns the hidden method's result, or null if the call itself failed. */
  private fun callHidden(method: String): Boolean? {
    val proxy = a2dp ?: return null
    val dev = device() ?: return null
    return try {
      BluetoothA2dp::class.java.getMethod(method, BluetoothDevice::class.java).invoke(proxy, dev) as Boolean
    } catch (e: Exception) {
      // NoSuchMethodException here would mean a future Android blocked the hidden API: see docs/plan.md fallbacks.
      log("$method failed", e)
      null
    }
  }
}
