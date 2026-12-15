package com.dildz.roidmiautoconnect

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings toggle: tap to connect, tap again to disconnect. Only awake while the shade is open. */
class RoidmiTileService : TileService() {
  private val listener: () -> Unit = { update() }

  override fun onStartListening() {
    Connector.init(this)
    Connector.listeners += listener
    update()
  }

  override fun onStopListening() {
    Connector.listeners -= listener
  }

  override fun onClick() {
    try {
      if (Connector.isConnected()) Connector.disconnect(this) else Connector.connect(this, "tile", manual = true)
    } catch (e: Exception) {
      Connector.log("tile tap failed", e)
    }
    update()
  }

  private fun update() {
    val tile = qsTile ?: return
    val connected = Connector.isConnected()
    tile.state = if (connected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.subtitle = when {
      connected -> "Connected"
      Connector.busy -> "Connecting…"
      else -> "Not connected"
    }
    tile.updateTile()
  }
}
