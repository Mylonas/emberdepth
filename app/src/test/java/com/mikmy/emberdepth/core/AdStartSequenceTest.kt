package com.mikmy.emberdepth.core

import com.mikmy.emberdepth.monetize.AdStartSequence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AdStartSequenceTest {
    private val calls = mutableListOf<String>()
    private var consent = false
    private var adFree = false
    private var done: () -> Unit = {}
    private val sequence = AdStartSequence(
        canRequestAds = { consent },
        adFree = { adFree },
        initialize = { calls += "init"; done = it },
        loadFirstAd = { calls += "load" },
    )

    @Test
    fun nothingStartsWithoutConsent() {
        sequence.begin()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun adLoadsOnlyAfterInitialisationFinishes() {
        consent = true
        sequence.begin()
        assertEquals(listOf("init"), calls)
        assertFalse(sequence.initialized)
        done()
        assertEquals(listOf("init", "load"), calls)
    }

    @Test
    fun startsOnceWhenConsentArrivesLater() {
        sequence.begin()
        consent = true
        sequence.begin()
        sequence.begin()
        assertEquals(listOf("init"), calls)
    }

    @Test
    fun adFreeOwnersStartNothing() {
        consent = true
        adFree = true
        sequence.begin()
        assertEquals(emptyList<String>(), calls)
    }
}
