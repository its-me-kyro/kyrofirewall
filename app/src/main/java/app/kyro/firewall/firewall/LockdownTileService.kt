package app.kyro.firewall.firewall

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.content.Intent
import androidx.core.content.ContextCompat
import app.kyro.firewall.data.RuleStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

class LockdownTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    override fun onClick() {
        super.onClick()
        scope.launch {
            val store = RuleStore(this@LockdownTileService)
            val current = store.prefs.first()
            val enabled = !current.lockdown
            store.setLockdown(enabled)
            stopService(Intent(this@LockdownTileService, LocalFirewallService::class.java))
            ContextCompat.startForegroundService(
                this@LockdownTileService,
                Intent(this@LockdownTileService, LocalFirewallService::class.java).setAction(LocalFirewallService.ACTION_START)
            )
            qsTile?.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            qsTile?.updateTile()
        }
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
