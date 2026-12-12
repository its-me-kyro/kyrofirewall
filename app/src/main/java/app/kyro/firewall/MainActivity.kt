package app.kyro.firewall

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.VpnService
import android.net.TrafficStats
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import app.kyro.firewall.data.AppSort
import app.kyro.firewall.data.FirewallMode
import app.kyro.firewall.data.FirewallPrefs
import app.kyro.firewall.data.RuleStore
import app.kyro.firewall.data.ThemeMode
import app.kyro.firewall.firewall.LocalFirewallService
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private val store by lazy { RuleStore(this) }
    private var pendingStart by mutableStateOf(false)

    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingStart) startFirewall()
        pendingStart = false
    }
    private val exportBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch {
            runCatching {
                val output = contentResolver.openOutputStream(uri) ?: error("Unable to create backup file")
                output.use { it.write(store.exportBackup().toString(2).toByteArray()) }
            }.onSuccess { Toast.makeText(this@MainActivity, "Backup exported", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(this@MainActivity, "Export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    private val importBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            runCatching {
                val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { JSONObject(it.readText()) }
                    ?: error("Unable to read backup")
                require(json.optString("format") == "KyroFirewallBackup") { "This is not a Kyro Firewall backup." }
                store.importBackup(json)
                if (store.prefs.first().enabled) restartFirewall()
            }.onSuccess { Toast.makeText(this@MainActivity, "Backup imported", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(this@MainActivity, "Import failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val prefs by store.prefs.collectAsState(initial = FirewallPrefs())
            val apps by produceState(initialValue = emptyList<AppEntry>()) { value = loadApps() }
            KyroTheme(prefs.theme) {
                FirewallScreen(
                    prefs = prefs,
                    apps = apps,
                    onMode = { mode -> lifecycleScope.launch { store.setMode(mode); if (prefs.enabled) restartFirewall() } },
                    onWifiRule = { pkg, value -> lifecycleScope.launch { store.setWifiBlocked(pkg, value); if (prefs.enabled) restartFirewall() } },
                    onMobileRule = { pkg, value -> lifecycleScope.launch { store.setMobileBlocked(pkg, value); if (prefs.enabled) restartFirewall() } },
                    onManageSystemApps = { value -> lifecycleScope.launch { store.setManageSystemApps(value) } },
                    onStart = { requestStart() },
                    onStop = { stopFirewall() },
                    onLockdown = { enabled -> lifecycleScope.launch { store.setLockdown(enabled); if (prefs.enabled) restartFirewall() else requestStart() } },
                    onExport = { exportBackup.launch("kyro-firewall-backup.json") },
                    onImport = { importBackup.launch(arrayOf("application/json", "text/json", "*/*")) }
                )
            }
        }
    }

    private fun loadApps(): List<AppEntry> {
        val pm = packageManager

        @Suppress("DEPRECATION")
        val installed = pm.getInstalledApplications(PackageManager.GET_DISABLED_COMPONENTS)
        return installed.map { info ->
            val name = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
            val hasInternet = runCatching {
                @Suppress("DEPRECATION")
                val p = pm.getPackageInfo(info.packageName, PackageManager.GET_PERMISSIONS)
                p.requestedPermissions?.contains(android.Manifest.permission.INTERNET) == true
            }.getOrDefault(false)
            AppEntry(
                name = name,
                packageName = info.packageName,
                uid = info.uid,
                system = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                internetPermission = hasInternet,
                enabled = info.enabled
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

    private fun stopFirewall() {
        stopService(Intent(this, LocalFirewallService::class.java))
    }

    private fun restartFirewall() {
        stopFirewall()
        lifecycleScope.launch {
            delay(300)
            startFirewall()
        }
    }
}


data class AppEntry(
    val name: String,
    val packageName: String,
    val uid: Int,
    val system: Boolean,
    val internetPermission: Boolean,
    val enabled: Boolean
)

@Composable
private fun KyroTheme(theme: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF9ABEFF), secondary = androidx.compose.ui.graphics.Color(0xFF80CBC4))
        else lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF2457C5), secondary = androidx.compose.ui.graphics.Color(0xFF006B63)),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FirewallScreen(
    prefs: FirewallPrefs,
    apps: List<AppEntry>,
    onMode: (FirewallMode) -> Unit,
    onWifiRule: (String, Boolean) -> Unit,
    onMobileRule: (String, Boolean) -> Unit,
    onManageSystemApps: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onLockdown: (Boolean) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember(prefs.manageSystemApps) { mutableStateOf(prefs.manageSystemApps) }
    val uriHandler = LocalUriHandler.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, null, Modifier.size(27.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Kyro Firewall", fontWeight = FontWeight.Bold)
                        Text("Local network control", style = MaterialTheme.typography.labelSmall)
                    }
                } },
                actions = { IconButton(onClick = { tab = 2 }) { Icon(Icons.Default.Tune, "Settings") } }
            )
        },
        bottomBar = {
            NavigationBar {
                listOf("Dashboard", "Apps", "Settings").forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(when (i) { 0 -> Icons.Default.Dashboard; 1 -> Icons.Default.Apps; else -> Icons.Default.Settings }, label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        when (tab) {
            0 -> Dashboard(prefs, padding, onStart, onStop, onMode, onLockdown)
            1 -> AppsPage(
                prefs, apps, query, { query = it }, showSystem, { showSystem = it; onManageSystemApps(it) },
                onWifiRule, onMobileRule, padding
            )
            else -> SettingsPage(
                prefs = prefs,
                padding = padding,
                onExport = onExport,
                onImport = onImport,
                onOpenGithub = { uriHandler.openUri("https://github.com/its-me-kyro") }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dashboard(
    prefs: FirewallPrefs,
    padding: PaddingValues,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onMode: (FirewallMode) -> Unit,
    onLockdown: (Boolean) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = if (prefs.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Shield, null, Modifier.size(52.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(if (prefs.enabled) "Firewall service active" else "Firewall stopped", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${prefs.mode.label} · ${prefs.wifiBlockedPackages.size} Wi-Fi rules · ${prefs.mobileBlockedPackages.size} mobile rules")
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = if (prefs.enabled) onStop else onStart, modifier = Modifier.fillMaxWidth()) {
                        Icon(if (prefs.enabled) Icons.Default.Stop else Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(8.dp)); Text(if (prefs.enabled) "Stop firewall" else "Start firewall")
                    }
                }
            }
        }
        item { Text("Protection mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FirewallMode.entries.forEach { mode ->
                    FilterChip(selected = prefs.mode == mode, onClick = { onMode(mode) }, label = { Text(mode.label) }, leadingIcon = { Icon(if (mode == FirewallMode.BLACKLIST) Icons.Default.Block else Icons.Default.VerifiedUser, null) })
                }
            }
        }
        item {
            Card {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Emergency lockdown", fontWeight = FontWeight.SemiBold)
                        Text("Use whitelist-style VPN routing for a stricter policy.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = prefs.lockdown, onCheckedChange = onLockdown)
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelValue(Icons.Default.Wifi, "Wi-Fi rules", prefs.wifiBlockedPackages.size.toString())
                    LabelValue(Icons.Default.SignalCellularAlt, "Mobile data rules", prefs.mobileBlockedPackages.size.toString())
                    LabelValue(Icons.Default.Palette, "Theme", prefs.theme.label)
                }
            }
        }
        item {
            Text("Important: this release drops packets routed into its local VPN interface. It does not forward allowed traffic through a proxy, inspect payloads, or provide a full NetGuard-equivalent TCP/IP stack.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LabelValue(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp)); Text(label, Modifier.weight(1f)); Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppsPage(
    prefs: FirewallPrefs,
    apps: List<AppEntry>,
    query: String,
    onQuery: (String) -> Unit,
    showSystem: Boolean,
    onShowSystem: (Boolean) -> Unit,
    onWifiRule: (String, Boolean) -> Unit,
    onMobileRule: (String, Boolean) -> Unit,
    padding: PaddingValues
) {
    val filtered = apps.filter { app ->
        (showSystem || !app.system) &&
            (prefs.showDisabled || app.enabled) &&
            (!prefs.showNoInternet || !app.internetPermission) &&
            (app.name.contains(query, true) || app.packageName.contains(query, true) || app.uid.toString().contains(query))
    }.let { list -> if (prefs.sort == AppSort.UID) list.sortedBy { it.uid } else list.sortedBy { it.name.lowercase() } }

    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
        OutlinedTextField(
            value = query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            leadingIcon = { Icon(Icons.Default.Search, null) }, label = { Text("Search apps, package names or UID") }, singleLine = true
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = showSystem, onClick = { onShowSystem(!showSystem) }, label = { Text("System apps") }, leadingIcon = { Icon(Icons.Default.SettingsSuggest, null) })
            Text("${filtered.size} apps", style = MaterialTheme.typography.labelMedium)
        }
        Text(if (prefs.lockdown || prefs.mode == FirewallMode.WHITELIST) "Enabled rules are bypass exceptions for that network type. Other app traffic is routed into the local drop filter." else "Toggle Wi-Fi and mobile data independently. Enabled rules block that network type in Blacklist mode.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(filtered, key = { it.packageName }) { app ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (app.system) Icons.Default.Android else Icons.Default.Apps, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(app.name, maxLines = 1, fontWeight = FontWeight.SemiBold)
                                Text("${app.packageName} · UID ${app.uid}", style = MaterialTheme.typography.labelSmall, maxLines = 2)
                            }
                            if (!app.enabled) Icon(Icons.Default.PauseCircle, "Disabled app", tint = MaterialTheme.colorScheme.tertiary)
                            if (!app.internetPermission) Icon(Icons.Default.WifiOff, "No Internet permission", tint = MaterialTheme.colorScheme.secondary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Wifi, null, Modifier.size(18.dp)); Text("Wi-Fi", style = MaterialTheme.typography.labelMedium)
                                Switch(checked = app.packageName in prefs.wifiBlockedPackages, onCheckedChange = { onWifiRule(app.packageName, it) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SignalCellularAlt, null, Modifier.size(18.dp)); Text("Mobile", style = MaterialTheme.typography.labelMedium)
                                Switch(checked = app.packageName in prefs.mobileBlockedPackages, onCheckedChange = { onMobileRule(app.packageName, it) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(
    prefs: FirewallPrefs,
    padding: PaddingValues,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onOpenGithub: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember(context) { RuleStore(context) }
    var autoEnable by remember(prefs.autoEnableMinutes) { mutableStateOf(prefs.autoEnableMinutes.toString()) }
    var screenDelay by remember(prefs.screenOffDelayMinutes) { mutableStateOf(prefs.screenOffDelayMinutes.toString()) }
    var vpnAddress by remember(prefs.vpnAddress) { mutableStateOf(prefs.vpnAddress) }

    LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item { SectionTitle("Appearance", Icons.Default.Palette) }
        item {
            Text("App theme", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(selected = prefs.theme == mode, onClick = { scope.launch { store.setTheme(mode) } }, shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size)) { Text(when (mode) { ThemeMode.SYSTEM -> "System"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" }) }
                }
            }
        }
        item { SectionTitle("App list", Icons.Default.Apps) }
        item { SettingSwitch("Sort by UID", "Sort installed apps numerically by UID instead of name.", Icons.Default.Sort, prefs.sort == AppSort.UID) { scope.launch { store.setSort(if (it) AppSort.UID else AppSort.NAME) } } }
        item { SettingSwitch("Show apps without Internet", "Only show apps that do not request the INTERNET permission.", Icons.Default.WifiOff, prefs.showNoInternet) { scope.launch { store.setShowNoInternet(it) } } }
        item { SettingSwitch("Show disabled apps", "Include packages disabled in Android settings.", Icons.Default.PauseCircle, prefs.showDisabled) { scope.launch { store.setShowDisabled(it) } } }
        item { SettingSwitch("Manage system apps", "Show system packages in the Apps screen by default.", Icons.Default.SettingsSuggest, prefs.manageSystemApps) { scope.launch { store.setManageSystemApps(it) } } }
        item { SectionTitle("Default network policy", Icons.Default.Router) }
        item { SettingSwitch("Default Wi-Fi block", "Saved preference. Per-app Wi-Fi switches remain the effective rules in this build.", Icons.Default.Wifi, prefs.defaultWifiBlock) { scope.launch { store.setDefaultWifiBlock(it) } } }
        item { SettingSwitch("Default mobile block", "Saved preference. Per-app mobile switches remain the effective rules in this build.", Icons.Default.SignalCellularAlt, prefs.defaultMobileBlock) { scope.launch { store.setDefaultMobileBlock(it) } } }
        item { SettingSwitch("Block roaming", "Preference saved; roaming detection is not yet enforced by the packet engine.", Icons.Default.Public, prefs.blockRoaming) { scope.launch { store.setBlockRoaming(it) } } }
        item { SectionTitle("Screen and automation", Icons.Default.Brightness6) }
        item { SettingSwitch("Apply when screen is on", "Preference saved; screen-state automation is not yet connected to the VPN service.", Icons.Default.ScreenLockPortrait, prefs.applyWhenScreenOn) { scope.launch { store.setApplyWhenScreenOn(it) } } }
        item { SettingSwitch("Allow Wi-Fi when screen is on", "Requires screen-state policy support, not active in this release.", Icons.Default.Wifi, prefs.allowWifiWhenScreenOn) { scope.launch { store.setAllowWifiWhenScreenOn(it) } } }
        item { SettingSwitch("Allow mobile when screen is on", "Requires screen-state policy support, not active in this release.", Icons.Default.SignalCellularAlt, prefs.allowMobileWhenScreenOn) { scope.launch { store.setAllowMobileWhenScreenOn(it) } } }
        item {
            OutlinedTextField(value = autoEnable, onValueChange = { autoEnable = it.filter(Char::isDigit).take(4) }, label = { Text("Auto-enable after minutes (0 = off)") }, leadingIcon = { Icon(Icons.Default.Timer, null) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { scope.launch { store.setAutoEnableMinutes(autoEnable.toIntOrNull() ?: 0) } }) { Text("Save auto-enable delay") }
            Text("The value is stored, but the timed auto-enable scheduler is not connected yet.", style = MaterialTheme.typography.bodySmall)
        }
        item {
            OutlinedTextField(value = screenDelay, onValueChange = { screenDelay = it.filter(Char::isDigit).take(3) }, label = { Text("Screen-off delay minutes (0 = off)") }, leadingIcon = { Icon(Icons.Default.Schedule, null) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { scope.launch { store.setScreenOffDelayMinutes(screenDelay.toIntOrNull() ?: 0) } }) { Text("Save screen-off delay") }
            Text("The value is stored, but screen-off delay automation is not connected yet.", style = MaterialTheme.typography.bodySmall)
        }
        item { SectionTitle("Notifications and diagnostics", Icons.Default.Notifications) }
        item { SettingSwitch("Firewall notifier preference", "Android requires a foreground-service notification while the VPN is running; this switch is saved but cannot hide that required notification.", Icons.Default.NotificationsActive, prefs.notifier) { scope.launch { store.setNotifier(it) } } }
        item { SettingSwitch("Log Internet access", "Not available yet: packet-level connection logging is not implemented.", Icons.Default.Article, prefs.logInternetAccess) { scope.launch { store.setLogInternetAccess(it) } } }
        item { SettingSwitch("Filter traffic", "Not available yet: the current VPN engine drops routed packets and does not inspect or forward traffic.", Icons.Default.FilterAlt, prefs.filterTraffic) { scope.launch { store.setFilterTraffic(it) } } }
        item { SettingSwitch("Advanced options", "Show advanced network configuration options below.", Icons.Default.Tune, prefs.advancedOptions) { scope.launch { store.setAdvancedOptions(it) } } }
        if (prefs.advancedOptions) {
            item {
                OutlinedTextField(value = vpnAddress, onValueChange = { vpnAddress = it }, label = { Text("VPN interface IPv4 address") }, leadingIcon = { Icon(Icons.Default.Lan, null) }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { scope.launch { store.setVpnAddress(vpnAddress) } }) { Text("Save VPN address") }
            }
            item { Text("The address is used when the VPN is next started. Use a valid private IPv4 address.", style = MaterialTheme.typography.bodySmall) }
        }
        item { SectionTitle("Backup and restore", Icons.Default.Backup) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) { Icon(Icons.Default.FileUpload, null); Spacer(Modifier.width(6.dp)); Text("Export") }
                OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Icon(Icons.Default.FileDownload, null); Spacer(Modifier.width(6.dp)); Text("Import") }
            }
            Text("Backups contain app rules and preferences in JSON. They do not include APKs or packet logs.", style = MaterialTheme.typography.bodySmall)
        }
        item { SectionTitle("Technical information", Icons.Default.Info) }
        item {
            InfoRow("Android version", android.os.Build.VERSION.RELEASE ?: "Unknown")
            InfoRow("API level", android.os.Build.VERSION.SDK_INT.toString())
            InfoRow("Device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            InfoRow("Package", context.packageName)
            InfoRow("VPN interface", prefs.vpnAddress)
            InfoRow("Mode", prefs.mode.label)
            InfoRow("Wi-Fi rules", prefs.wifiBlockedPackages.size.toString())
            InfoRow("Mobile rules", prefs.mobileBlockedPackages.size.toString())
            InfoRow("Service state", if (prefs.enabled) "Requested / persisted active" else "Stopped")
            InfoRow("Received since boot", formatBytes(TrafficStats.getTotalRxBytes()))
            InfoRow("Sent since boot", formatBytes(TrafficStats.getTotalTxBytes()))
            InfoRow("Live speed", "Not implemented")
        }
        item { SectionTitle("About", Icons.Default.Favorite) }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Shield, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(10.dp)); Column { Text("Kyro Firewall", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium); Text("Created by ItsMeKyro", style = MaterialTheme.typography.bodySmall) } }
                    Text("A privacy-focused, on-device Android firewall project.")
                    TextButton(onClick = onOpenGithub) { Icon(Icons.Default.Code, null); Spacer(Modifier.width(6.dp)); Text("GitHub · its-me-kyro") }
                    Text("This build is an early package-filtering prototype, not a complete NetGuard replacement. Unsupported controls are identified in their descriptions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(9.dp)); Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingSwitch(title: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "Unavailable"
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = -1
    do { value /= 1024.0; index++ } while (value >= 1024.0 && index < units.lastIndex)
    return "%.2f %s".format(value, units[index])
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
