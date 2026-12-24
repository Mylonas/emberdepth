package com.mikmy.emberdepth.monetize

/**
 * The order ads start in: consent allows requests, then the SDK initialises,
 * then the first ad loads. Ad-free owners get neither of the last two.
 */
class AdStartSequence(
    private val canRequestAds: () -> Boolean,
    private val adFree: () -> Boolean,
    private val initialize: (done: () -> Unit) -> Unit,
    private val loadFirstAd: () -> Unit,
) {
    private var started = false

    @Volatile
    var initialized = false
        private set

    /** Safe to call repeatedly; does nothing until consent allows ad requests. */
    fun begin() {
        if (started || adFree() || !canRequestAds()) return
        started = true
        initialize {
            initialized = true
            loadFirstAd()
        }
    }
}
