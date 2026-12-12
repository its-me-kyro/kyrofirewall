package app.kyro.firewall

import app.kyro.firewall.data.FirewallMode
import org.junit.Assert.assertEquals
import org.junit.Test

class FirewallModeTest {
    @Test fun modesAreStableForPersistence() {
        assertEquals(FirewallMode.BLACKLIST, FirewallMode.valueOf("BLACKLIST"))
        assertEquals(FirewallMode.WHITELIST, FirewallMode.valueOf("WHITELIST"))
    }
}
