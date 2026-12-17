package com.dildz.roidmiautoconnect

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@SuppressLint("MissingPermission") // Bluetooth calls only run after hasPermission()
class MainActivity : ComponentActivity() {

  private var granted by mutableStateOf(false)
  private val devices = mutableStateListOf<BluetoothDevice>()
  private var device by mutableStateOf<String?>(null)
  private var apps by mutableStateOf<Set<String>>(emptySet())
  private var serviceOn by mutableStateOf(false)
  private var unrestricted by mutableStateOf(false)
  private var connection by mutableStateOf("-")
  private var connected by mutableStateOf(false)
  private var tileMessage by mutableStateOf<String?>(null)
  private var picking by mutableStateOf(false)
  private var keepAlive by mutableStateOf(Prefs.KEEPALIVE_OFF)

  private val connectorListener: () -> Unit = { refreshConnection() }

  private val permissionLauncher = registerForActivityResult(RequestPermission()) { ok ->
    if (ok) {
      refresh()
    } else if (!shouldShowRequestPermissionRationale(BLUETOOTH_CONNECT)) {
      // Denied for good: the only way back is the app's settings page.
      startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
      MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize()) { Screen() }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    Connector.listeners += connectorListener
    refresh()
  }

  override fun onPause() {
    Connector.listeners -= connectorListener
    super.onPause()
  }

  private fun hasPermission() =
    ContextCompat.checkSelfPermission(this, BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

  private fun refresh() {
    granted = hasPermission()
    device = Prefs.device(this)
    apps = Prefs.apps(this)
    keepAlive = Prefs.keepAlive(this)
    serviceOn = getSystemService(AccessibilityManager::class.java)
      .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
      .any { it.resolveInfo.serviceInfo.packageName == packageName }
    unrestricted = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
    devices.clear()
    if (granted) {
      devices.addAll(getSystemService(BluetoothManager::class.java).adapter.bondedDevices.sortedBy { it.name ?: it.address })
      Connector.init(this)
    }
    refreshConnection()
  }

  private fun refreshConnection() {
    connected = granted && Connector.isConnected()
    connection = when {
      !granted || device == null -> "-"
      connected -> "Connected"
      Connector.busy -> "Connecting…"
      else -> "Not connected"
    }
  }

  private fun saveApps(new: Set<String>) {
    Prefs.setApps(this, new) // the running TriggerService picks this up through its prefs listener
    apps = new
  }

  private fun addTile() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      tileMessage = "Add it from the Quick Settings edit screen."
      return
    }
    getSystemService(StatusBarManager::class.java).requestAddTileService(
      ComponentName(this, RoidmiTileService::class.java),
      getString(R.string.tile_label),
      Icon.createWithResource(this, R.drawable.ic_tile),
      mainExecutor,
    ) { result ->
      tileMessage = when (result) {
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Tile added."
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "The tile is already in Quick Settings."
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "Not added."
        else -> "Couldn't add it here. Use the Quick Settings edit screen instead."
      }
    }
  }

  @Composable
  private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      content()
    }
  }

  @Composable
  private fun Screen() {
    Column(
      Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(getString(R.string.app_name), style = MaterialTheme.typography.headlineSmall)

      if (!granted) {
        Section("Nearby devices") {
          Text("Needed to see paired devices and connect the Roidmi.")
          Button(onClick = { permissionLauncher.launch(BLUETOOTH_CONNECT) }) { Text("Allow Nearby devices") }
        }
        return@Column
      }

      Section("Roidmi") {
        if (devices.isEmpty()) Text("No paired devices. Pair the Roidmi in Bluetooth settings first.")
        devices.forEach { dev ->
          Row(
            Modifier.fillMaxWidth().selectable(selected = dev.address == device, role = Role.RadioButton) {
              Prefs.setDevice(this@MainActivity, dev.address)
              device = dev.address
              refreshConnection()
            },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = dev.address == device, onClick = null)
            Text(dev.name ?: dev.address, Modifier.padding(start = 8.dp))
          }
        }
        if (device != null) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(connection)
            OutlinedButton(onClick = {
              if (connected) Connector.disconnect(this@MainActivity) else Connector.connect(this@MainActivity, "button", manual = true)
            }) { Text(if (connected) "Disconnect" else "Connect") }
          }
        }
      }
      HorizontalDivider()

      Section("Trigger apps") {
        Text("Opening one of these connects the Roidmi.", style = MaterialTheme.typography.bodySmall)
        if (apps.isEmpty()) Text("None yet.")
        apps.map { it to (appLabel(this@MainActivity, it)) }.sortedBy { (pkg, label) -> (label ?: pkg).lowercase() }
          .forEach { (pkg, label) ->
            Row(
              Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              AppIcon(pkg, 32.dp)
              Text(label ?: "$pkg (not installed)", Modifier.weight(1f))
              TextButton(onClick = { saveApps(apps - pkg) }) { Text("Remove") }
            }
          }
        Button(onClick = { picking = true }) { Text("+ Add apps") }
      }
      HorizontalDivider()

      Section("Keep-alive (test)") {
        Text("Plays an inaudible signal while connected, so Maps prompts aren't delayed.", style = MaterialTheme.typography.bodySmall)
        listOf(
          Prefs.KEEPALIVE_OFF to "Off",
          Prefs.KEEPALIVE_SINE to "10 Hz tone",
          Prefs.KEEPALIVE_NOISE to "Noise",
        ).forEach { (mode, label) ->
          Row(
            Modifier.fillMaxWidth().selectable(selected = mode == keepAlive, role = Role.RadioButton) {
              Prefs.setKeepAlive(this@MainActivity, mode)
              keepAlive = mode
              if (connected) KeepAlive.start(this@MainActivity) else KeepAlive.stop()
            },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = mode == keepAlive, onClick = null)
            Text(label, Modifier.padding(start = 8.dp))
          }
        }
      }
      HorizontalDivider()

      Section("Auto-connect service") {
        if (serviceOn) {
          Text("On")
        } else {
          Text("Off. Android restricts this for sideloaded apps, so it takes three steps:")
          Text("1. Tap Accessibility settings, find Roidmi Auto-Connect (Samsung: under Installed apps) and tap it. It will be greyed out, which is expected: tap it anyway and close the \"App was denied access\" (or \"Restricted setting\") message.")
          OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Accessibility settings") }
          Text("2. Tap App info, then ⋮ (top right) > Allow restricted settings. That option only appears after step 1.")
          OutlinedButton(onClick = {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
          }) { Text("App info") }
          Text("3. Tap Accessibility settings again and turn it on.")
        }
      }
      HorizontalDivider()

      Section("Battery") {
        Text(if (unrestricted) "Unrestricted" else "Optimised. Samsung may stop the auto-connect in the background.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (!unrestricted) {
            @SuppressLint("BatteryLife") // sideloaded, so Play's policy on this prompt doesn't apply
            val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", packageName, null))
            Button(onClick = { startActivity(ask) }) { Text("Allow unrestricted") }
          }
          OutlinedButton(onClick = {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
          }) { Text("App battery settings") }
        }
        Text("Samsung: also add the app to Never sleeping apps (Settings > Battery > Background usage limits).", style = MaterialTheme.typography.bodySmall)
      }
      HorizontalDivider()

      Section("Quick Settings tile") {
        Text("Tap the Roidmi tile to connect or disconnect from anywhere.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { addTile() }) { Text("Add tile") }
        tileMessage?.let { Text(it) }
      }
    }

    if (picking) {
      AppPickerDialog(
        selected = apps,
        onDismiss = { picking = false },
        onConfirm = { saveApps(it); picking = false },
      )
    }
  }
}
