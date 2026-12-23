package com.mobinshr.huaweinews

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkRulesTest {
    @Test
    fun imagesRespectDisabledPreference() {
        assertFalse(NetworkRules.canLoadImages(false, false, true))
        assertFalse(NetworkRules.canLoadImages(false, true, true))
    }

    @Test
    fun imagesCanBeRestrictedToUnmeteredNetworks() {
        assertTrue(NetworkRules.canLoadImages(true, false, false))
        assertFalse(NetworkRules.canLoadImages(true, true, false))
        assertTrue(NetworkRules.canLoadImages(true, true, true))
    }

    @Test
    fun onlineTranslationRequiresExplicitOptIn() {
        assertFalse(NetworkRules.canUseOnlineTranslation(false, false, true))
        assertFalse(NetworkRules.canUseOnlineTranslation(false, true, true))
    }

    @Test
    fun onlineTranslationCanBeRestrictedToUnmeteredNetworks() {
        assertTrue(NetworkRules.canUseOnlineTranslation(true, false, false))
        assertFalse(NetworkRules.canUseOnlineTranslation(true, true, false))
        assertTrue(NetworkRules.canUseOnlineTranslation(true, true, true))
    }
}
