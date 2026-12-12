package app.kyro.firewall.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.Flow

private val Context.dataStore by preferencesDataStore(name = "firewall_preferences")
enum class FirewallMode(val label: String) { BLACKLIST("Blacklist"), WHITELIST("Whitelist") }
data class FirewallPrefs(val mode: FirewallMode = FirewallMode.BLACKLIST, val blockedPackages: Set<String> = emptySet(), val enabled: Boolean = false, val lockdown: Boolean = false)

class RuleStore(private val context: Context) {
    private object Keys {
        val mode = stringPreferencesKey("mode")
        val blocked = stringSetPreferencesKey("blocked_packages")
        val enabled = booleanPreferencesKey("enabled")
        val lockdown = booleanPreferencesKey("lockdown")
    }
    val prefs: Flow<FirewallPrefs> = context.dataStore.data.map { p ->
        FirewallPrefs(
            mode = runCatching { FirewallMode.valueOf(p[Keys.mode] ?: "BLACKLIST") }.getOrDefault(FirewallMode.BLACKLIST),
            blockedPackages = p[Keys.blocked] ?: emptySet(), enabled = p[Keys.enabled] ?: false, lockdown = p[Keys.lockdown] ?: false
        )
    }
    suspend fun setMode(mode: FirewallMode) { context.dataStore.edit { it[Keys.mode] = mode.name } }
    suspend fun setBlocked(pkg: String, blocked: Boolean) { context.dataStore.edit { val s = (it[Keys.blocked] ?: emptySet()).toMutableSet(); if (blocked) s.add(pkg) else s.remove(pkg); it[Keys.blocked] = s } }
    suspend fun setEnabled(value: Boolean) { context.dataStore.edit { it[Keys.enabled] = value } }
    suspend fun setLockdown(value: Boolean) { context.dataStore.edit { it[Keys.lockdown] = value } }
}
