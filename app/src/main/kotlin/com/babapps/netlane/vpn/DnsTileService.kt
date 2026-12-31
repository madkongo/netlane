package com.babapps.netlane.vpn

import com.babapps.netlane.core.model.locksTurnOff
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.ui.MainActivity

/** Quick-settings tile: one tap turns Netlane on or off. Opens the app when the VPN still needs the user's approval. */
class DnsTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        AppGraph.init(this)
        AppLog.i("Netlane", "tile tapped: running=${TunnelControl.isRunning} approved=${VpnAccess.isApproved(this)}")
        when {
            // Parent lock: the tile can't switch it off; it opens the app, which asks for the PIN.
            TunnelControl.isRunning && AppGraph.config.config.value.locksTurnOff -> openApp()
            TunnelControl.isRunning -> TunnelControl.stop(this)
            VpnAccess.isApproved(this) -> { // a tap also takes over from another VPN
                AppGraph.config.update { it.copy(enabled = true) }
                TunnelControl.start(this)
            }
            else -> openApp()
        }
        refresh()
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated") // the old overload is only used below Android 14
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.state = if (TunnelControl.isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
