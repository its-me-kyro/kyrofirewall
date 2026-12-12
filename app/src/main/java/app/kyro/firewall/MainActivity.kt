package app.kyro.firewall

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import app.kyro.firewall.data.FirewallMode
import app.kyro.firewall.data.FirewallPrefs
import app.kyro.firewall.data.RuleStore
import app.kyro.firewall.firewall.LocalFirewallService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val store by lazy { RuleStore(this) }
    private var pendingStart by mutableStateOf(false)

    private val vpnConsent =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && pendingStart) {
                startFirewall()
            }
            pendingStart = false
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val prefs by store.prefs.collectAsState(initial = FirewallPrefs())

            val apps by produceState(initialValue = emptyList<AppEntry>()) {
                value = loadApps()
            }

            KyroTheme {
                FirewallScreen(
                    prefs = prefs,
                    apps = apps,

                    onMode = { mode ->
                        lifecycleScope.launch {
                            store.setMode(mode)
                            if (prefs.enabled) startFirewall()
                        }
                    },

                    onToggleApp = { pkg, blocked ->
                        lifecycleScope.launch {
                            store.setBlocked(pkg, blocked)
                            if (prefs.enabled) startFirewall()
                        }
                    },

                    onStart = {
                        requestStart()
                    },

                    onStop = {
                        stopFirewall()
                    },

                    onLockdown = { enabled ->
                        lifecycleScope.launch {
                            store.setLockdown(enabled)
                            if (prefs.enabled) {
                                startFirewall()
                            } else {
                                requestStart()
                            }
                        }
                    }
                )
            }
        }
    }

    private fun loadApps(): List<AppEntry> {
        val pm = packageManager

        @Suppress("DEPRECATION")
        val installed = pm.getInstalledApplications(0)

        return installed.mapNotNull { info ->

            val name = runCatching {
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(info.packageName)

            val hasInternet = runCatching {
                val packageInfo = pm.getPackageInfo(
                    info.packageName,
                    android.content.pm.PackageManager.GET_PERMISSIONS
                )

                packageInfo.requestedPermissions?.contains(
                    android.Manifest.permission.INTERNET
                ) == true

            }.getOrDefault(false)

            AppEntry(
                name = name,
                packageName = info.packageName,
                uid = info.uid,
                system = (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                internetPermission = hasInternet
            )

        }.sortedBy { it.name.lowercase() }
    }

    private fun requestStart() {
        val intent = VpnService.prepare(this)

        if (intent != null) {
            pendingStart = true
            vpnConsent.launch(intent)
        } else {
            startFirewall()
        }
    }

    private fun startFirewall() {
        val intent = Intent(
            this,
            LocalFirewallService::class.java
        ).setAction(LocalFirewallService.ACTION_START)

        androidx.core.content.ContextCompat.startForegroundService(
            this,
            intent
        )
    }

    private fun stopFirewall() {
        stopService(
            Intent(this, LocalFirewallService::class.java)
        )
    }
}

data class AppEntry(
    val name: String,
    val packageName: String,
    val uid: Int,
    val system: Boolean,
    val internetPermission: Boolean
)

@Composable
private fun KyroTheme(
    content: @Composable () -> Unit
) {
    val dark = isSystemInDarkTheme()

    MaterialTheme(
        colorScheme = if (dark) {
            darkColorScheme(
                primary = androidx.compose.ui.graphics.Color(0xFF8AB4F8)
            )
        } else {
            lightColorScheme(
                primary = androidx.compose.ui.graphics.Color(0xFF2457C5)
            )
        },
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FirewallScreen(
    prefs: FirewallPrefs,
    apps: List<AppEntry>,
    onMode: (FirewallMode) -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onLockdown: (Boolean) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }

    val blockedCount = prefs.blockedPackages.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Kyro Firewall",
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "Private · On-device",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            )
        },

        bottomBar = {
            NavigationBar {
                listOf("Dashboard", "Apps", "Settings").forEachIndexed { i, label ->

                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },

                        icon = {
                            Icon(
                                when (i) {
                                    0 -> Icons.Default.Dashboard
                                    1 -> Icons.Default.Apps
                                    else -> Icons.Default.Settings
                                },
                                contentDescription = label
                            )
                        },

                        label = {
                            Text(label)
                        }
                    )
                }
            }
        }
    ) { padding ->

        when (tab) {

            // DASHBOARD
            0 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),

                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),

                        colors = CardDefaults.cardColors(
                            containerColor = if (prefs.enabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                    ) {

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),

                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {

                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp)
                            )

                            Spacer(Modifier.height(8.dp))

                            Text(
                                if (prefs.enabled) {
                                    "Firewall service requested"
                                } else {
                                    "Firewall stopped"
                                },

                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "${prefs.mode.label} · $blockedCount selected package(s)"
                            )

                            Spacer(Modifier.height(14.dp))

                            Button(
                                onClick = if (prefs.enabled) onStop else onStart,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (prefs.enabled) {
                                        "Stop firewall"
                                    } else {
                                        "Start firewall"
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        "Protection mode",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FirewallMode.entries.forEach { mode ->

                            FilterChip(
                                selected = prefs.mode == mode,
                                onClick = { onMode(mode) },

                                label = {
                                    Text(mode.label)
                                },

                                leadingIcon = {
                                    Icon(
                                        if (mode == FirewallMode.BLACKLIST) {
                                            Icons.Default.Block
                                        } else {
                                            Icons.Default.VerifiedUser
                                        },
                                        contentDescription = null
                                    )
                                }
                            )
                        }
                    }
                }

                item {
                    Card {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),

                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Column(
                                modifier = Modifier.weight(1f)
                            ) {

                                Text(
                                    "Emergency lockdown",
                                    fontWeight = FontWeight.SemiBold
                                )

                                Text(
                                    "Only packages in the exception list bypass the VPN filter.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Switch(
                                checked = prefs.lockdown,
                                onCheckedChange = onLockdown
                            )
                        }
                    }
                }

                item {
                    Text(
                        "Important",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Text(
                        "This initial build performs package-level blocking by routing selected apps into a local VPN interface and dropping their packets. It does not proxy or inspect traffic from apps that bypass the interface.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // APPS
            1 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 12.dp)
            ) {

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },

                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),

                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null
                        )
                    },

                    label = {
                        Text("Search apps or package names")
                    },

                    singleLine = true
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Checkbox(
                        checked = showSystem,
                        onCheckedChange = { showSystem = it }
                    )

                    Text("Show system applications")
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {

                    items(
                        apps.filter {
                            (showSystem || !it.system) &&
                                (
                                    it.name.contains(query, true) ||
                                    it.packageName.contains(query, true)
                                )
                        },

                        key = { it.packageName }

                    ) { app ->

                        val blocked =
                            app.packageName in prefs.blockedPackages

                        ListItem(
                            headlineContent = {
                                Text(
                                    app.name,
                                    maxLines = 1
                                )
                            },

                            supportingContent = {
                                Text(
                                    "${app.packageName}\nUID ${app.uid} · " +
                                        "${if (app.system) "System" else "User"} · " +
                                        "${if (app.internetPermission) "Internet permission" else "No Internet permission"}",

                                    maxLines = 2
                                )
                            },

                            trailingContent = {
                                Switch(
                                    checked = blocked,
                                    onCheckedChange = {
                                        onToggleApp(app.packageName, it)
                                    }
                                )
                            }
                        )

                        HorizontalDivider()
                    }
                }
            }

            // SETTINGS
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),

                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                item {
                    Text(
                        "Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Text("Mode: ${prefs.mode.label}")
                }

                item {
                    Text(
                        "Blocked package rules: ${prefs.blockedPackages.size}"
                    )
                }

                item {
                    Text(
                        "All rules and preferences are stored locally using Android DataStore."
                    )
                }

                item {
                    Text(
                        "Privacy: no account, analytics, ad SDK, remote VPN server, or external IP lookup is included in this build."
                    )
                }

                item {
                    Text(
                        "Limitations: Wi-Fi/mobile split rules, traffic forwarding, detailed packet logs, PCAP, hosts lists, SOCKS5, port forwarding, schedules and per-IP rules are not implemented in this starter release."
                    )
                }
            }
        }
    }
}
