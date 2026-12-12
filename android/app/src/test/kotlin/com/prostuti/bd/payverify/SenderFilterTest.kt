package com.prostuti.bd.payverify

import com.prostuti.bd.payverify.filter.SenderFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SenderFilterTest {

    @Test
    fun defaultSendersMatchCaseInsensitively() {
        val defaults = SenderFilter.DEFAULT_SENDERS
        assertTrue(SenderFilter.matches("bKash", defaults))
        assertTrue(SenderFilter.matches("NAGAD", defaults))
        assertTrue(SenderFilter.matches("Rocket-DBBL", defaults))
        assertTrue(SenderFilter.matches("Upay", defaults))
        assertTrue(SenderFilter.matches("16216", defaults))
    }

    @Test
    fun nonMatchingOrBlankSendersAreIgnored() {
        val defaults = SenderFilter.DEFAULT_SENDERS
        assertFalse(SenderFilter.matches(null, defaults))
        assertFalse(SenderFilter.matches("   ", defaults))
        assertFalse(SenderFilter.matches("+8801711223344", defaults))
        assertFalse(SenderFilter.matches("GP-OFFER", defaults))
    }

    @Test
    fun normalizeListTrimsAndDeduplicatesCaseInsensitively() {
        val normalized = SenderFilter.normalizeList(
            listOf("  bKash ", "", "BKASH", "nagad", " 16216 ")
        )
        assertEquals(listOf("bKash", "nagad", "16216"), normalized)
    }
}
