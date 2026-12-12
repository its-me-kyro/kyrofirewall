package app.kyro.firewall.firewall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.core.app.NotificationCompat
import app.kyro.firewall.data.FirewallMode
import app.kyro.firewall.data.RuleStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicBoolean

/** Local drop-filter. It intentionally does not forward packets or contact a remote VPN server. */
class LocalFirewallService : VpnService() {
    companion object {
        const val ACTION_START = "app.kyro.firewall.START"
        private const val CHANNEL = "firewall_status"
        private const val NOTIFICATION_ID = 41
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tun: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_START) { stopSelf(); return START_NOT_STICKY }
        createChannel()
        startForeground(NOTIFICATION_ID, notification("Starting local firewall…"))
        scope.launch {
            runCatching { startFilter() }.onFailure {
                stopFilter(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }
        }
        return START_STICKY
    }

    private suspend fun startFilter() {
        stopFilter(updatePreference = false)
        val prefs = RuleStore(this).prefs.first()
        val builder = Builder().setSession("Kyro Firewall").setMtu(1500)
            .addAddress("10.111.0.1", 32).addAddress("fd00:111:111::1", 128)
            .addRoute("0.0.0.0", 0).addRoute("::", 0)
        val self = packageName
        if (prefs.lockdown || prefs.mode == FirewallMode.WHITELIST) {
            // Selected packages are excluded from this local VPN and retain direct connectivity.
            (prefs.blockedPackages + self).forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
        } else {
            // Only selected blocked packages enter this VPN; all their packets are dropped.
            if (prefs.blockedPackages.isEmpty()) builder.addAllowedApplication(self)
            else prefs.blockedPackages.forEach { pkg -> runCatching { builder.addAllowedApplication(pkg) } }
        }
        val fd = builder.establish() ?: error("Android did not establish the VPN interface")
        tun = fd
        running.set(true)
        RuleStore(this).setEnabled(true)
        val packet = ByteArray(32767)
        try {
            while (running.get()) {
                try {
                    val count = Os.read(fd.fileDescriptor, packet, 0, packet.size)
                    if (count < 0) break
                    // Deliberate fail-closed policy: packets are discarded, never forwarded or written back.
                } catch (e: ErrnoException) {
                    if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR) delay(8)
                    else throw e
                }
            }
        } finally { stopFilter() }
    }

    private fun stopFilter(updatePreference: Boolean = true) {
        running.set(false)
        runCatching { tun?.close() }
        tun = null
        if (updatePreference) scope.launch { runCatching { RuleStore(this@LocalFirewallService).setEnabled(false) } }
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Firewall status", NotificationManager.IMPORTANCE_LOW)
        )
    }
    private fun notification(message: String): Notification = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("Kyro Firewall")
        .setContentText(message).setOngoing(true).setCategory(NotificationCompat.CATEGORY_SERVICE).build()

    override fun onRevoke() { stopFilter(); stopSelf(); super.onRevoke() }
    override fun onDestroy() {
        stopFilter(updatePreference = false)
        runBlocking(Dispatchers.IO) { runCatching { RuleStore(this@LocalFirewallService).setEnabled(false) } }
        scope.cancel()
        super.onDestroy()
    }
}
