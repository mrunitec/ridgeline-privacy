package com.blackoutstudios.ridgeline;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.RequestConfiguration;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

/** Rewarded ads only. Nothing plays unless the rider taps a button that says so. */
class Ads {
    interface Done {
        void done(boolean earned);
    }

    private static final long FRESH = 55 * 60 * 1000L; // a loaded ad is good for an hour

    private final Activity host;
    private final Done done;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ConsentInformation consent;
    private RewardedAd ad;
    private long loadedAt;
    private boolean started, loading, showing, earned;
    private int fails;
    private volatile boolean ready;

    Ads(Activity host, Done done) {
        this.host = host;
        this.done = done;
    }

    /** Asks for consent where the law wants it, then loads the first ad. */
    void start() {
        if (BuildConfig.AD_UNIT.isEmpty()) return;
        consent = UserMessagingPlatform.getConsentInformation(host);
        consent.requestConsentInfoUpdate(host, new ConsentRequestParameters.Builder().build(),
            () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(host, e -> begin()),
            e -> begin());
        begin(); // the answer from last time may already allow ads
    }

    private void begin() {
        if (started || !consent.canRequestAds()) return;
        started = true;
        MobileAds.setRequestConfiguration(new RequestConfiguration.Builder()
            .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG).build());
        new Thread(() -> MobileAds.initialize(host, status -> main.post(this::load))).start();
    }

    private void load() {
        if (!started || loading || ad != null || host.isDestroyed()) return;
        loading = true;
        RewardedAd.load(host, BuildConfig.AD_UNIT, new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
            @Override
            public void onAdLoaded(RewardedAd a) {
                loading = false;
                fails = 0;
                ad = a;
                loadedAt = SystemClock.elapsedRealtime();
                ready = true;
            }

            @Override
            public void onAdFailedToLoad(LoadAdError e) {
                loading = false;
                fails = Math.min(fails + 1, 6);
                main.postDelayed(Ads.this::load, 15000L << fails); // 30 s, then longer and longer
            }
        });
    }

    /** Called when the game comes back to the front: swaps an ad that has gone stale. */
    void refresh() {
        if (!showing && ad != null && SystemClock.elapsedRealtime() - loadedAt > FRESH) {
            ad = null;
            ready = false;
        }
        load();
    }

    boolean ready() {
        return ready && SystemClock.elapsedRealtime() - loadedAt < FRESH;
    }

    void show() {
        if (ad == null || showing) {
            done.done(false);
            return;
        }
        final RewardedAd a = ad;
        ad = null;
        ready = false;
        showing = true;
        earned = false;
        a.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdDismissedFullScreenContent() {
                end();
            }

            @Override
            public void onAdFailedToShowFullScreenContent(AdError e) {
                end();
            }
        });
        a.show(host, item -> earned = true);
    }

    private void end() {
        if (!showing) return;
        showing = false;
        // the reward can arrive a moment after the ad closes
        main.postDelayed(() -> done.done(earned), 250);
        load();
    }

    boolean choices() {
        return consent != null && consent.getPrivacyOptionsRequirementStatus()
            == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    void openChoices() {
        UserMessagingPlatform.showPrivacyOptionsForm(host, e -> { });
    }
}
