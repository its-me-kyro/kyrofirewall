package app.kyro.firewall.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "firewall_preferences")
enum class FirewallMode(val label: String) { BLACKLIST("Blacklist"), WHITELIST("Whitelist") }
enum class ThemeMode(val label: String) { SYSTEM("Follow system"), LIGHT("Light"), DARK("Dark") }
enum class AppSort(val label: String) { NAME("Name"), UID("UID") }

data class FirewallPrefs(
    val mode: FirewallMode = FirewallMode.BLACKLIST,
    val blockedPackages: Set<String> = emptySet(),
    val wifiBlockedPackages: Set<String> = emptySet(),
    val mobileBlockedPackages: Set<String> = emptySet(),
    val enabled: Boolean = false,
    val lockdown: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val sort: AppSort = AppSort.NAME,
    val showNoInternet: Boolean = false,
    val showDisabled: Boolean = false,
    val defaultWifiBlock: Boolean = false,
    val defaultMobileBlock: Boolean = false,
    val applyWhenScreenOn: Boolean = false,
    val allowWifiWhenScreenOn: Boolean = false,
    val allowMobileWhenScreenOn: Boolean = false,
    val blockRoaming: Boolean = false,
    val notifier: Boolean = true,
    val autoEnableMinutes: Int = 0,
    val screenOffDelayMinutes: Int = 0,
    val advancedOptions: Boolean = false,
    val manageSystemApps: Boolean = false,
    val logInternetAccess: Boolean = false,
    val filterTraffic: Boolean = false,
    val vpnAddress: String = "10.111.0.1"
)

class RuleStore(private val context: Context) {
    private object K {
        val mode = stringPreferencesKey("mode")
        val blocked = stringSetPreferencesKey("blocked_packages")
        val wifi = stringSetPreferencesKey("wifi_blocked_packages")
        val mobile = stringSetPreferencesKey("mobile_blocked_packages")
        val enabled = booleanPreferencesKey("enabled")
        val lockdown = booleanPreferencesKey("lockdown")
        val theme = stringPreferencesKey("theme")
        val sort = stringPreferencesKey("sort")
        val noInternet = booleanPreferencesKey("show_no_internet")
        val disabled = booleanPreferencesKey("show_disabled")
        val defaultWifi = booleanPreferencesKey("default_wifi_block")
        val defaultMobile = booleanPreferencesKey("default_mobile_block")
        val screenOn = booleanPreferencesKey("apply_when_screen_on")
        val allowWifiScreen = booleanPreferencesKey("allow_wifi_screen_on")
        val allowMobileScreen = booleanPreferencesKey("allow_mobile_screen_on")
        val roaming = booleanPreferencesKey("block_roaming")
        val notifier = booleanPreferencesKey("notifier")
        val autoEnable = intPreferencesKey("auto_enable_minutes")
        val screenDelay = intPreferencesKey("screen_off_delay_minutes")
        val advanced = booleanPreferencesKey("advanced_options")
        val systemApps = booleanPreferencesKey("manage_system_apps")
        val log = booleanPreferencesKey("log_internet_access")
        val filter = booleanPreferencesKey("filter_traffic")
        val vpnAddress = stringPreferencesKey("vpn_address")
    }

    val prefs: Flow<FirewallPrefs> = context.dataStore.data.map { p ->
        fun bool(key: Preferences.Key<Boolean>, default: Boolean = false) = p[key] ?: default
        FirewallPrefs(
            mode = runCatching { FirewallMode.valueOf(p[K.mode] ?: "BLACKLIST") }.getOrDefault(FirewallMode.BLACKLIST),
            blockedPackages = p[K.blocked] ?: emptySet(),
            wifiBlockedPackages = p[K.wifi] ?: emptySet(),
            mobileBlockedPackages = p[K.mobile] ?: emptySet(),
            enabled = bool(K.enabled), lockdown = bool(K.lockdown),
            theme = runCatching { ThemeMode.valueOf(p[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            sort = runCatching { AppSort.valueOf(p[K.sort] ?: "NAME") }.getOrDefault(AppSort.NAME),
            showNoInternet = bool(K.noInternet), showDisabled = bool(K.disabled),
            defaultWifiBlock = bool(K.defaultWifi), defaultMobileBlock = bool(K.defaultMobile),
            applyWhenScreenOn = bool(K.screenOn), allowWifiWhenScreenOn = bool(K.allowWifiScreen),
            allowMobileWhenScreenOn = bool(K.allowMobileScreen), blockRoaming = bool(K.roaming),
            notifier = bool(K.notifier, true), autoEnableMinutes = p[K.autoEnable] ?: 0,
            screenOffDelayMinutes = p[K.screenDelay] ?: 0, advancedOptions = bool(K.advanced),
            manageSystemApps = bool(K.systemApps), logInternetAccess = bool(K.log),
            filterTraffic = bool(K.filter), vpnAddress = p[K.vpnAddress] ?: "10.111.0.1"
        )
    }

    suspend fun setMode(v: FirewallMode) = context.dataStore.edit { it[K.mode] = v.name }
    suspend fun setBlocked(pkg: String, value: Boolean) = updateSet(K.blocked, pkg, value)
    suspend fun setWifiBlocked(pkg: String, value: Boolean) = updateSet(K.wifi, pkg, value)
    suspend fun setMobileBlocked(pkg: String, value: Boolean) = updateSet(K.mobile, pkg, value)
    private suspend fun updateSet(key: Preferences.Key<Set<String>>, pkg: String, value: Boolean) {
        context.dataStore.edit { p -> val s = (p[key] ?: emptySet()).toMutableSet(); if (value) s.add(pkg) else s.remove(pkg); p[key] = s }
    }
    suspend fun setEnabled(v: Boolean) = context.dataStore.edit { it[K.enabled] = v }
    suspend fun setLockdown(v: Boolean) = context.dataStore.edit { it[K.lockdown] = v }
    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[K.theme] = v.name }
    suspend fun setSort(v: AppSort) = context.dataStore.edit { it[K.sort] = v.name }
    suspend fun setShowNoInternet(v: Boolean) = context.dataStore.edit { it[K.noInternet] = v }
    suspend fun setShowDisabled(v: Boolean) = context.dataStore.edit { it[K.disabled] = v }
    suspend fun setDefaultWifiBlock(v: Boolean) = context.dataStore.edit { it[K.defaultWifi] = v }
    suspend fun setDefaultMobileBlock(v: Boolean) = context.dataStore.edit { it[K.defaultMobile] = v }
    suspend fun setApplyWhenScreenOn(v: Boolean) = context.dataStore.edit { it[K.screenOn] = v }
    suspend fun setAllowWifiWhenScreenOn(v: Boolean) = context.dataStore.edit { it[K.allowWifiScreen] = v }
    suspend fun setAllowMobileWhenScreenOn(v: Boolean) = context.dataStore.edit { it[K.allowMobileScreen] = v }
    suspend fun setBlockRoaming(v: Boolean) = context.dataStore.edit { it[K.roaming] = v }
    suspend fun setNotifier(v: Boolean) = context.dataStore.edit { it[K.notifier] = v }
    suspend fun setAutoEnableMinutes(v: Int) = context.dataStore.edit { it[K.autoEnable] = v.coerceIn(0, 1440) }
    suspend fun setScreenOffDelayMinutes(v: Int) = context.dataStore.edit { it[K.screenDelay] = v.coerceIn(0, 120) }
    suspend fun setAdvancedOptions(v: Boolean) = context.dataStore.edit { it[K.advanced] = v }
    suspend fun setManageSystemApps(v: Boolean) = context.dataStore.edit { it[K.systemApps] = v }
    suspend fun setLogInternetAccess(v: Boolean) = context.dataStore.edit { it[K.log] = v }
    suspend fun setFilterTraffic(v: Boolean) = context.dataStore.edit { it[K.filter] = v }
    suspend fun setVpnAddress(v: String) = context.dataStore.edit { it[K.vpnAddress] = v }

    suspend fun importBackup(json: org.json.JSONObject) {
        context.dataStore.edit { p ->
            p[K.mode] = json.optString("mode", "BLACKLIST")
            p[K.theme] = json.optString("theme", "SYSTEM")
            p[K.sort] = json.optString("sort", "NAME")
            p[K.blocked] = json.stringSet("blockedPackages")
            p[K.wifi] = json.stringSet("wifiBlockedPackages")
            p[K.mobile] = json.stringSet("mobileBlockedPackages")
            p[K.lockdown] = json.optBoolean("lockdown", false)
            p[K.noInternet] = json.optBoolean("showNoInternet", false)
            p[K.disabled] = json.optBoolean("showDisabled", false)
            p[K.defaultWifi] = json.optBoolean("defaultWifiBlock", false)
            p[K.defaultMobile] = json.optBoolean("defaultMobileBlock", false)
            p[K.screenOn] = json.optBoolean("applyWhenScreenOn", false)
            p[K.allowWifiScreen] = json.optBoolean("allowWifiWhenScreenOn", false)
            p[K.allowMobileScreen] = json.optBoolean("allowMobileWhenScreenOn", false)
            p[K.roaming] = json.optBoolean("blockRoaming", false)
            p[K.notifier] = json.optBoolean("notifier", true)
            p[K.autoEnable] = json.optInt("autoEnableMinutes", 0).coerceIn(0, 1440)
            p[K.screenDelay] = json.optInt("screenOffDelayMinutes", 0).coerceIn(0, 120)
            p[K.advanced] = json.optBoolean("advancedOptions", false)
            p[K.systemApps] = json.optBoolean("manageSystemApps", false)
            p[K.log] = json.optBoolean("logInternetAccess", false)
            p[K.filter] = json.optBoolean("filterTraffic", false)
            p[K.vpnAddress] = json.optString("vpnAddress", "10.111.0.1")
        }
    }

    suspend fun exportBackup(): org.json.JSONObject {
        val p = prefsToSnapshot()
        return org.json.JSONObject().apply {
            put("format", "KyroFirewallBackup")
            put("version", 2)
            put("mode", p.mode.name); put("theme", p.theme.name); put("sort", p.sort.name)
            put("blockedPackages", org.json.JSONArray(p.blockedPackages))
            put("wifiBlockedPackages", org.json.JSONArray(p.wifiBlockedPackages))
            put("mobileBlockedPackages", org.json.JSONArray(p.mobileBlockedPackages))
            put("lockdown", p.lockdown); put("showNoInternet", p.showNoInternet); put("showDisabled", p.showDisabled)
            put("defaultWifiBlock", p.defaultWifiBlock); put("defaultMobileBlock", p.defaultMobileBlock)
            put("applyWhenScreenOn", p.applyWhenScreenOn); put("allowWifiWhenScreenOn", p.allowWifiWhenScreenOn)
            put("allowMobileWhenScreenOn", p.allowMobileWhenScreenOn); put("blockRoaming", p.blockRoaming)
            put("notifier", p.notifier); put("autoEnableMinutes", p.autoEnableMinutes)
            put("screenOffDelayMinutes", p.screenOffDelayMinutes); put("advancedOptions", p.advancedOptions)
            put("manageSystemApps", p.manageSystemApps); put("logInternetAccess", p.logInternetAccess)
            put("filterTraffic", p.filterTraffic); put("vpnAddress", p.vpnAddress)
        }
    }
    private suspend fun prefsToSnapshot() = prefs.first()
    private fun org.json.JSONObject.stringSet(key: String): Set<String> {
        val a = optJSONArray(key) ?: return emptySet()
        return buildSet { for (i in 0 until a.length()) add(a.optString(i)) }
    }
}

