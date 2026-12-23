package dev.pschmitt.jellyfin.work

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadNetworkTest {
    private val wifi = NetworkState(metered = false, roaming = false)
    private val mobile = NetworkState(metered = true, roaming = false)
    private val abroad = NetworkState(metered = true, roaming = true)

    private fun allows(
        network: NetworkState?,
        overMetered: Boolean = false,
        whenRoaming: Boolean = false,
        anyNetwork: Boolean = false,
    ) = DownloadNetwork(network, overMetered, whenRoaming).allows(anyNetwork)

    @Test
    fun `mobile data needs the setting`() {
        assertTrue(allows(wifi))
        assertFalse(allows(mobile))
        assertTrue(allows(mobile, overMetered = true))
    }

    @Test
    fun `roaming needs its own setting`() {
        assertFalse(allows(abroad, overMetered = true))
        assertTrue(allows(abroad, overMetered = true, whenRoaming = true))
    }

    @Test
    fun `an explicit start uses any network but needs one`() {
        assertTrue(allows(abroad, anyNetwork = true))
        assertFalse(allows(null, overMetered = true, whenRoaming = true, anyNetwork = true))
    }
}
