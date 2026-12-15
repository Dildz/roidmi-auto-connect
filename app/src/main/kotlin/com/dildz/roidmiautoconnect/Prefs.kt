package com.dildz.roidmiautoconnect

import android.content.Context
import android.content.SharedPreferences

/** The two things the app remembers: which device is the Roidmi, and which apps trigger a connect. */
object Prefs {
  const val KEY_DEVICE = "device"
  const val KEY_APPS = "apps"

  private val DEFAULT_APPS = setOf(
    "com.google.android.apps.maps",
    "com.spotify.music",
    "com.futo.platformplayer", // Grayjay, GitHub build
  )

  fun of(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

  fun device(context: Context): String? = of(context).getString(KEY_DEVICE, null)

  fun setDevice(context: Context, address: String) = of(context).edit().putString(KEY_DEVICE, address).apply()

  // Copied because SharedPreferences forbids mutating the returned set.
  fun apps(context: Context): Set<String> = of(context).getStringSet(KEY_APPS, null)?.toSet() ?: DEFAULT_APPS

  fun setApps(context: Context, apps: Set<String>) = of(context).edit().putStringSet(KEY_APPS, apps.toSet()).apply()
}
