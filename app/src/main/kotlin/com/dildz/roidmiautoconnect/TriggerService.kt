package com.dildz.roidmiautoconnect

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityEvent

/**
 * Wakes only when one of the picked apps comes to the front: Android filters by package
 * (set from Prefs below) before calling us, so there's no polling.
 */
class TriggerService : AccessibilityService() {
  private var apps: Set<String> = emptySet()

  private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
    if (key == Prefs.KEY_APPS) applyFilter()
  }

  override fun onServiceConnected() {
    applyFilter()
    Prefs.of(this).registerOnSharedPreferenceChangeListener(prefsListener)
    Connector.init(this)
  }

  override fun onDestroy() {
    Prefs.of(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
    super.onDestroy()
  }

  private fun applyFilter() {
    apps = Prefs.apps(this)
    val info = serviceInfo ?: return
    // An empty packageNames means "every app", so with nothing picked, ask for no events at all.
    info.eventTypes = if (apps.isEmpty()) 0 else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
    info.packageNames = apps.toTypedArray().ifEmpty { null }
    serviceInfo = info
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent) {
    val pkg = event.packageName?.toString() ?: return
    if (pkg !in apps) return
    try {
      Connector.connect(this, "trigger $pkg", manual = false)
    } catch (e: Exception) {
      // Android disables a service that keeps crashing, so nothing may escape from here.
      Connector.log("trigger failed", e)
    }
  }

  override fun onInterrupt() {}
}
