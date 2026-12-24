package com.mikmy.emberdepth.monetize

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewTreeObserver
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.mikmy.emberdepth.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object AdManager {

    private const val TAG = "AdManager"
    private var rewardedAd: RewardedAd? = null

    private val _adReady = MutableStateFlow(false)
    val adReady: StateFlow<Boolean> = _adReady

    var adFree: Boolean = false

    private var sequence: AdStartSequence? = null

    /** Runs [block] on the main thread the next time it has nothing else to do. */
    private fun onMainIdle(block: () -> Unit) {
        Handler(Looper.getMainLooper()).post {
            Looper.myQueue().addIdleHandler {
                block()
                false
            }
        }
    }

    /** [start], once the first frame has been drawn and the main thread is idle. */
    fun startAfterFirstFrame(activity: Activity) {
        val view = activity.window.decorView
        view.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                view.viewTreeObserver.removeOnPreDrawListener(this)
                onMainIdle { if (!activity.isDestroyed) start(activity) }
                return true
            }
        })
    }

    /**
     * Asks for EEA/UK/Swiss ad consent (Google's User Messaging Platform) when it
     * is required, and only then starts the Mobile Ads SDK and loads the first ad.
     * No ad is requested until consent allows it.
     */
    private fun start(activity: Activity) {
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        val context = activity.applicationContext
        val ads = sequence ?: AdStartSequence(
            canRequestAds = { consent.canRequestAds() },
            adFree = { adFree },
            initialize = { done ->
                // Off the main thread, as Google advises; it can take seconds.
                Thread { MobileAds.initialize(context) { done() } }.start()
            },
            // The first ad waits for another quiet moment after initialisation.
            loadFirstAd = { onMainIdle { loadAd(context) } },
        ).also { sequence = it }
        val begin = { ads.begin() }
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            { UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { begin() } },
            { error ->
                Log.w(TAG, "Consent info update failed: ${error.message}")
                begin()
            },
        )
        // Consent given in an earlier session lets ads start without waiting.
        begin()
    }

    /** True when the player must be offered a way to change their ad-consent choice. */
    fun privacyOptionsRequired(activity: Activity): Boolean =
        UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /** Reopens Google's consent form so the player can change their answer. */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(TAG, "Privacy options form: ${error.message}")
        }
    }

    private fun loadAd(context: Context) {
        if (adFree) return
        if (sequence?.initialized != true) return
        if (rewardedAd != null) return

        val request = AdRequest.Builder().build()
        RewardedAd.load(context, BuildConfig.AD_REWARDED_ID, request,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    _adReady.value = true
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() {
                            rewardedAd = null
                            _adReady.value = false
                            loadAd(context)
                        }
                        override fun onAdFailedToShowFullScreenContent(error: AdError) {
                            rewardedAd = null
                            _adReady.value = false
                            loadAd(context)
                        }
                    }
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Ad failed to load: ${error.message}")
                    rewardedAd = null
                    _adReady.value = false
                }
            }
        )
    }

    fun showAd(activity: Activity, onReward: () -> Unit, onDismiss: () -> Unit = {}) {
        if (adFree) {
            onReward()
            return
        }
        val ad = rewardedAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    rewardedAd = null
                    _adReady.value = false
                    loadAd(activity)
                    onDismiss()
                }
                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    rewardedAd = null
                    _adReady.value = false
                    loadAd(activity)
                    onDismiss()
                }
            }
            ad.show(activity) { onReward() }
        } else {
            onDismiss()
        }
    }
}
