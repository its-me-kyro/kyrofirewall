package app.kyro.firewall.firewall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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

/** Local package filter. Traffic routed into this TUN is intentionally discarded, not forwarded. */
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
        startForeground(NOTIFICATION_ID, notification("Applying app network rules…"))
        scope.launch {
            runCatching { startFilter() }.onFailure {
                stopFilter()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private suspend fun startFilter() {
        stopFilter(updatePreference = false)
        val prefs = RuleStore(this).prefs.first()
        val connectivity = getSystemService(ConnectivityManager::class.java)

        // VpnService does not expose an `underlyingNetworks` property. Inspect the
        // active network first, then fall back to connected physical networks.
        // The active network may be this VPN itself, so accept only Wi-Fi/mobile.
        val activeNetwork = connectivity.activeNetwork
        val activeCapabilities = activeNetwork?.let { network ->
            connectivity.getNetworkCapabilities(network)
        }
        val activeIsPhysical =
            activeCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                activeCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        val network = if (activeIsPhysical) {
            activeNetwork
        } else {
            connectivity.allNetworks.firstOrNull { candidate ->
                val candidateCaps = connectivity.getNetworkCapabilities(candidate)
                candidateCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                    candidateCaps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            }
        }
        val caps = network?.let { connectivity.getNetworkCapabilities(it) }
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val mobile = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val selectedRules = when {
            wifi -> prefs.wifiBlockedPackages + prefs.blockedPackages
            mobile -> prefs.mobileBlockedPackages + prefs.blockedPackages
            else -> prefs.wifiBlockedPackages + prefs.mobileBlockedPackages + prefs.blockedPackages
        }

        val address = prefs.vpnAddress.takeIf { isValidIpv4(it) } ?: "10.111.0.1"
        val builder = Builder()
            .setSession("Kyro Firewall")
            .setMtu(1500)
            .addAddress(address, 32)
            .addAddress("fd00:111:111::1", 128)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)

        if (prefs.lockdown || prefs.mode == FirewallMode.WHITELIST) {
            // In whitelist mode, the configured package rules are bypass exceptions.
            (selectedRules + packageName).forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
        } else {
            // In blacklist mode, only configured packages are routed into the drop interface.
            if (selectedRules.isEmpty()) builder.addAllowedApplication(packageName)
            else selectedRules.forEach { pkg -> runCatching { builder.addAllowedApplication(pkg) } }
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
                    // Deliberate fail-closed behavior: routed packets are discarded.
                } catch (e: ErrnoException) {
                    if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR) delay(8)
                    else throw e
                }
            }
        } finally {
            stopFilter()
        }
    }

    private fun isValidIpv4(value: String): Boolean {
        val parts = value.split('.')
        if (parts.size != 4) return false
        return parts.all { part -> part.toIntOrNull()?.let { it in 1..254 } == true }
    }

    private fun stopFilter(updatePreference: Boolean = true) {
        running.set(false)
        runCatching { tun?.close() }
        tun = null
        if (updatePreference) scope.launch { runCatching { RuleStore(this@LocalFirewallService).setEnabled(false) } }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Firewall status", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun notification(message: String): Notification = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_lock_lock)
        .setContentTitle("Kyro Firewall")
        .setContentText(message)
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .build()

    override fun onRevoke() { stopFilter(); stopSelf(); super.onRevoke() }

    override fun onDestroy() {
        stopFilter(updatePreference = false)
        runBlocking(Dispatchers.IO) { runCatching { RuleStore(this@LocalFirewallService).setEnabled(false) } }
        scope.cancel()
        super.onDestroy()
    }
}
