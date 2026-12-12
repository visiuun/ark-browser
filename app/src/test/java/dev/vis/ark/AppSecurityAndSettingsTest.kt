package dev.vis.ark

import dev.vis.ark.browser.Search
import dev.vis.ark.security.AppLockStateMachine
import dev.vis.ark.security.AutoLockTimeout
import dev.vis.ark.security.HomeSettingsVisibility
import dev.vis.ark.security.WindowSecurityPolicy
import dev.vis.ark.security.WindowSecurityState
import dev.vis.ark.ui.ClearTimeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSecurityAndSettingsTest {

    // ------------------------------------------------------------------ App Lock State Machine

    @Test
    fun freshProcessLaunchAlwaysRequiresAuthWhenAppLockEnabled() {
        var now = 10_000L
        val sm = AppLockStateMachine { now }

        assertTrue(sm.onActivityCreated(appLockEnabled = true))
        assertTrue(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.THIRTY_MINUTES))

        sm.onUnlocked()
        assertFalse(sm.isLocked)
    }

    @Test
    fun immediateTimeoutLocksImmediatelyOnStopAndScreenOff() {
        var now = 1_000L
        val sm = AppLockStateMachine { now }
        sm.onActivityCreated(appLockEnabled = true)
        sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY)
        sm.onUnlocked()

        // Backgrounding with Immediately locks right away.
        assertTrue(sm.onActivityStopped(isChangingConfigurations = false, appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))
        assertTrue(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))

        // Unlock again and verify screen off also locks immediately.
        sm.onUnlocked()
        assertTrue(sm.onScreenOff(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))
    }

    @Test
    fun fiveMinuteTimeoutRespectsMonotonicElapsedDuration() {
        var now = 100_000L
        val sm = AppLockStateMachine { now }
        sm.onActivityCreated(appLockEnabled = true)
        sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.FIVE_MINUTES)
        sm.onUnlocked()

        // Go to background.
        assertFalse(sm.onActivityStopped(isChangingConfigurations = false, appLockEnabled = true, timeout = AutoLockTimeout.FIVE_MINUTES))

        // Return after 3 minutes -> should NOT lock.
        now += 3L * 60_000L
        assertFalse(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.FIVE_MINUTES))

        // Go to background again and return after 6 minutes -> MUST lock.
        assertFalse(sm.onActivityStopped(isChangingConfigurations = false, appLockEnabled = true, timeout = AutoLockTimeout.FIVE_MINUTES))
        now += 6L * 60_000L
        assertTrue(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.FIVE_MINUTES))
    }

    @Test
    fun negativeMonotonicDeltaDefensivelyLocks() {
        var now = 500_000L
        val sm = AppLockStateMachine { now }
        sm.onActivityCreated(appLockEnabled = true)
        sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.THIRTY_MINUTES)
        sm.onUnlocked()

        sm.onActivityStopped(isChangingConfigurations = false, appLockEnabled = true, timeout = AutoLockTimeout.THIRTY_MINUTES)
        // Simulate corrupted/backwards clock value.
        now = 100_000L
        assertTrue(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.THIRTY_MINUTES))
    }

    @Test
    fun configurationChangeAndExternalSheetsDoNotLock() {
        var now = 50_000L
        val sm = AppLockStateMachine { now }
        sm.onActivityCreated(appLockEnabled = true)
        sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY)
        sm.onUnlocked()

        // Rotation / configuration change does not lock.
        assertFalse(sm.onActivityStopped(isChangingConfigurations = true, appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))
        assertFalse(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))

        // File picker / permission dialog does not lock.
        sm.beginExternalFlow()
        assertFalse(sm.onActivityStopped(isChangingConfigurations = false, appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))
        now += 120_000L
        sm.endExternalFlow()
        assertFalse(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))
    }

    @Test
    fun switchingBetweenArkActivitiesDoesNotTriggerBackgroundLock() {
        val sm = AppLockStateMachine { 10_000L }
        sm.onActivityCreated(appLockEnabled = true)
        sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY)
        sm.onUnlocked()

        // Second Ark activity (e.g. PwaActivity) starts before MainActivity stops.
        assertFalse(sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))
        assertFalse(sm.onActivityStopped(isChangingConfigurations = false, appLockEnabled = true, timeout = AutoLockTimeout.IMMEDIATELY))
        assertFalse(sm.isLocked)
    }

    @Test
    fun deepLinkCheckLocksBeforeOnStartWhenTimeoutExpired() {
        var now = 10_000L
        val sm = AppLockStateMachine { now }
        sm.onActivityCreated(appLockEnabled = true)
        sm.onActivityStarted(appLockEnabled = true, timeout = AutoLockTimeout.ONE_MINUTE)
        sm.onUnlocked()

        sm.onActivityStopped(isChangingConfigurations = false, appLockEnabled = true, timeout = AutoLockTimeout.ONE_MINUTE)
        now += 90_000L // 1.5 minutes elapsed
        assertTrue(sm.checkLockIfNeeded(appLockEnabled = true, timeout = AutoLockTimeout.ONE_MINUTE))
    }

    @Test
    fun allTimeoutValuesAndDefaultMatchSpec() {
        assertEquals(AutoLockTimeout.IMMEDIATELY, AutoLockTimeout.fromId(0))
        assertEquals(AutoLockTimeout.IMMEDIATELY, AutoLockTimeout.fromId(-99))
        assertEquals(0L, AutoLockTimeout.IMMEDIATELY.durationMs)
        assertEquals(60_000L, AutoLockTimeout.ONE_MINUTE.durationMs)
        assertEquals(300_000L, AutoLockTimeout.FIVE_MINUTES.durationMs)
        assertEquals(900_000L, AutoLockTimeout.FIFTEEN_MINUTES.durationMs)
        assertEquals(1_800_000L, AutoLockTimeout.THIRTY_MINUTES.durationMs)
    }

    // ------------------------------------------------------------------ Window Security Policy

    @Test
    fun api33WindowSecurityCoordinatesIndependentPrivacySettings() {
        // 1. Only Hide preview in Recents (App Lock ON): Recents hidden, foreground screenshots still allowed.
        val recentsOnly = WindowSecurityPolicy.evaluate(
            WindowSecurityState(blockScreenshots = false, appLockEnabled = true, hideRecentsPreview = true, isLocked = false, sdkInt = 34),
        )
        assertFalse(recentsOnly.requireFlagSecure)
        assertTrue(recentsOnly.disableRecentsScreenshot)
        assertFalse(recentsOnly.usingLegacyRecentsFallback)

        // 2. Disabling Hide preview in Recents while Screenshot restriction is ON keeps FLAG_SECURE + Recents protected.
        val screenshotsOnly = WindowSecurityPolicy.evaluate(
            WindowSecurityState(blockScreenshots = true, appLockEnabled = true, hideRecentsPreview = false, isLocked = false, sdkInt = 34),
        )
        assertTrue(screenshotsOnly.requireFlagSecure)
        assertTrue(screenshotsOnly.disableRecentsScreenshot)

        // 3. Disabling App Lock does NOT remove independently enabled Screenshot restriction.
        val appLockOffScreenshotsOn = WindowSecurityPolicy.evaluate(
            WindowSecurityState(blockScreenshots = true, appLockEnabled = false, hideRecentsPreview = true, isLocked = false, sdkInt = 34),
        )
        assertTrue(appLockOffScreenshotsOn.requireFlagSecure)
        assertTrue(appLockOffScreenshotsOn.disableRecentsScreenshot)

        // 4. App Lock ON, Hide preview OFF, Screenshot restriction OFF, unlocked -> standard Recents preview allowed.
        val standardRecents = WindowSecurityPolicy.evaluate(
            WindowSecurityState(blockScreenshots = false, appLockEnabled = true, hideRecentsPreview = false, isLocked = false, sdkInt = 34),
        )
        assertFalse(standardRecents.requireFlagSecure)
        assertFalse(standardRecents.disableRecentsScreenshot)
    }

    @Test
    fun legacyApiUsesFlagSecureFallbackForRecentsPreview() {
        val fallback = WindowSecurityPolicy.evaluate(
            WindowSecurityState(blockScreenshots = false, appLockEnabled = true, hideRecentsPreview = true, isLocked = false, sdkInt = 31),
        )
        assertTrue(fallback.requireFlagSecure)
        assertTrue(fallback.usingLegacyRecentsFallback)

        val disabled = WindowSecurityPolicy.evaluate(
            WindowSecurityState(blockScreenshots = false, appLockEnabled = true, hideRecentsPreview = false, isLocked = false, sdkInt = 31),
        )
        assertFalse(disabled.requireFlagSecure)
        assertFalse(disabled.usingLegacyRecentsFallback)
    }

    // ------------------------------------------------------------------ Context-Aware Home Settings

    @Test
    fun homeSettingsVisibilityMatchesSelectedModeAndWeatherToggle() {
        val arkWeatherOn = HomeSettingsVisibility.forState(HomeSettingsVisibility.MODE_ARK_HOME, weatherEnabled = true)
        assertFalse(arkWeatherOn.showCustomHomepageUrl)
        assertTrue(arkWeatherOn.showArkHomeOptions)
        assertTrue(arkWeatherOn.showWeatherDetails)

        val arkWeatherOff = HomeSettingsVisibility.forState(HomeSettingsVisibility.MODE_ARK_HOME, weatherEnabled = false)
        assertFalse(arkWeatherOff.showCustomHomepageUrl)
        assertTrue(arkWeatherOff.showArkHomeOptions)
        assertFalse(arkWeatherOff.showWeatherDetails)

        val blank = HomeSettingsVisibility.forState(HomeSettingsVisibility.MODE_BLANK, weatherEnabled = true)
        assertFalse(blank.showCustomHomepageUrl)
        assertFalse(blank.showArkHomeOptions)
        assertFalse(blank.showWeatherDetails)

        val customPage = HomeSettingsVisibility.forState(HomeSettingsVisibility.MODE_CUSTOM_PAGE, weatherEnabled = true)
        assertTrue(customPage.showCustomHomepageUrl)
        assertFalse(customPage.showArkHomeOptions)
        assertFalse(customPage.showWeatherDetails)
    }

    @Test
    fun homepageUrlValidationAcceptsSafeUrlsAndBlocksInvalidOrDangerousSchemes() {
        assertTrue(Search.validateHomepageUrl("duckduckgo.com").isSuccess)
        assertTrue(Search.validateHomepageUrl("https://en.wikipedia.org/wiki/Main_Page").isSuccess)
        assertTrue(Search.validateHomepageUrl("http://localhost:8080").isSuccess)
        assertTrue(Search.validateHomepageUrl("192.168.1.1").isSuccess)
        assertTrue(Search.validateHomepageUrl("").isSuccess)

        assertTrue(Search.validateHomepageUrl("javascript:alert(1)").isFailure)
        assertTrue(Search.validateHomepageUrl("data:text/html,hi").isFailure)
        assertTrue(Search.validateHomepageUrl("file:///etc/hosts").isFailure)
        assertTrue(Search.validateHomepageUrl("ftp://example.com").isFailure)
        assertTrue(Search.validateHomepageUrl("hello world").isFailure)
        assertTrue(Search.validateHomepageUrl("notadomain").isFailure)
    }

    // ------------------------------------------------------------------ Clear Time Ranges

    @Test
    fun clearTimeRangeCutoffsAreAccurate() {
        val now = 10_000_000_000L
        assertEquals(now - 15L * 60_000L, ClearTimeRange.Last15Minutes.cutoffMs(now))
        assertEquals(now - 60L * 60_000L, ClearTimeRange.LastHour.cutoffMs(now))
        assertEquals(now - 24L * 60L * 60_000L, ClearTimeRange.Last24Hours.cutoffMs(now))
        assertEquals(now - 7L * 24L * 60L * 60_000L, ClearTimeRange.Last7Days.cutoffMs(now))
        assertEquals(now - 28L * 24L * 60L * 60_000L, ClearTimeRange.Last4Weeks.cutoffMs(now))
        assertEquals(0L, ClearTimeRange.AllTime.cutoffMs(now))
    }

    // ------------------------------------------------------------------ Context-Aware Ad Blocker Settings

    @Test
    fun adBlockSettingsHideDependentOptionsWhenDisabledAndShowWhenEnabled() {
        val disabled = dev.vis.ark.security.AdBlockSettingsVisibility.forState(adBlockEnabled = false)
        assertFalse(disabled.showFilters)
        assertFalse(disabled.showAllowedSites)

        val enabled = dev.vis.ark.security.AdBlockSettingsVisibility.forState(adBlockEnabled = true)
        assertTrue(enabled.showFilters)
        assertTrue(enabled.showAllowedSites)
    }

    @Test
    fun adBlockDashboardUrlsTargetFiltersAndAllowedSitesTabsSafely() {
        val base = "moz-extension://1234-5678/dashboard.html"
        assertEquals("$base#3p-filters.html", dev.vis.ark.security.AdBlockDashboardUrls.filtersUrl(base))
        assertEquals("$base#whitelist.html", dev.vis.ark.security.AdBlockDashboardUrls.allowedSitesUrl(base))

        // Existing fragments are replaced cleanly.
        val withFrag = "$base#settings.html"
        assertEquals("$base#3p-filters.html", dev.vis.ark.security.AdBlockDashboardUrls.filtersUrl(withFrag))
        assertEquals("$base#whitelist.html", dev.vis.ark.security.AdBlockDashboardUrls.allowedSitesUrl(withFrag))

        // Null or blank extension URLs return null rather than invalid strings.
        assertEquals(null, dev.vis.ark.security.AdBlockDashboardUrls.filtersUrl(null))
        assertEquals(null, dev.vis.ark.security.AdBlockDashboardUrls.allowedSitesUrl("   "))
    }

    // ------------------------------------------------------------------ Context-Aware AI Settings & Master Control

    @Test
    fun aiMasterToggleControlsVisibilityOfAllDependentAiSettings() {
        val enabled = dev.vis.ark.security.AiSettingsPolicy.visibilityFor(dev.vis.ark.security.AiSettingsPolicy.STATE_ENABLED)
        assertTrue(enabled.aiEnabled)
        assertTrue(enabled.showAiProvider)
        assertTrue(enabled.showBrowseForMe)
        assertTrue(enabled.showPinchToSummarize)

        val disabled = dev.vis.ark.security.AiSettingsPolicy.visibilityFor(dev.vis.ark.security.AiSettingsPolicy.STATE_DISABLED)
        assertFalse(disabled.aiEnabled)
        assertFalse(disabled.showAiProvider)
        assertFalse(disabled.showBrowseForMe)
        assertFalse(disabled.showPinchToSummarize)

        // Default unconsented / ask state keeps dependent AI settings hidden until explicitly enabled.
        val ask = dev.vis.ark.security.AiSettingsPolicy.visibilityFor(dev.vis.ark.security.AiSettingsPolicy.STATE_ASK)
        assertFalse(ask.aiEnabled)
        assertFalse(ask.showAiProvider)
        assertFalse(ask.showBrowseForMe)
        assertFalse(ask.showPinchToSummarize)
    }

    @Test
    fun aiMasterToggleEnforcesGatingAcrossSummariesBrowseForMePinchAndPrivateTabs() {
        val on = dev.vis.ark.security.AiSettingsPolicy.STATE_ENABLED
        val off = dev.vis.ark.security.AiSettingsPolicy.STATE_DISABLED
        val ask = dev.vis.ark.security.AiSettingsPolicy.STATE_ASK

        // Summaries & follow-up chat
        assertTrue(dev.vis.ark.security.AiSettingsPolicy.canRunAi(on, isPrivateTab = false))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canRunAi(on, isPrivateTab = true))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canRunAi(off, isPrivateTab = false))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canRunAi(ask, isPrivateTab = false))

        // Browse for me requires master AI ON + browseForMe toggle ON + non-private tab
        assertTrue(dev.vis.ark.security.AiSettingsPolicy.canUseBrowseForMe(on, browseForMePref = true, isPrivateTab = false))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canUseBrowseForMe(on, browseForMePref = false, isPrivateTab = false))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canUseBrowseForMe(on, browseForMePref = true, isPrivateTab = true))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canUseBrowseForMe(off, browseForMePref = true, isPrivateTab = false))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canUseBrowseForMe(ask, browseForMePref = true, isPrivateTab = false))

        // Pinch to summarize requires master AI ON + pinch toggle ON
        assertTrue(dev.vis.ark.security.AiSettingsPolicy.canUsePinchToSummarize(on, pinchPref = true))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canUsePinchToSummarize(on, pinchPref = false))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canUsePinchToSummarize(off, pinchPref = true))
        assertFalse(dev.vis.ark.security.AiSettingsPolicy.canUsePinchToSummarize(ask, pinchPref = true))
    }

    @Test
    fun screenshotRestrictionEnforcesFlagSecureAcrossApiLevelsAndStates() {
        // Enabled screenshot restriction enforces FLAG_SECURE and disables Recents screenshot on API 33+
        val api34Protected = WindowSecurityPolicy.evaluate(
            WindowSecurityState(
                blockScreenshots = true,
                appLockEnabled = false,
                hideRecentsPreview = false,
                isLocked = false,
                isPrivateTabActive = true,
                sdkInt = 34,
            ),
        )
        assertTrue(api34Protected.requireFlagSecure)
        assertTrue(api34Protected.disableRecentsScreenshot)

        // Enabled screenshot restriction enforces FLAG_SECURE on legacy APIs (Android 12 and below)
        val legacyProtected = WindowSecurityPolicy.evaluate(
            WindowSecurityState(
                blockScreenshots = true,
                appLockEnabled = false,
                hideRecentsPreview = false,
                isLocked = false,
                sdkInt = 30,
            ),
        )
        assertTrue(legacyProtected.requireFlagSecure)
        assertFalse(legacyProtected.usingLegacyRecentsFallback)

        // Disabling screenshot restriction with App Lock & Recents OFF clears FLAG_SECURE
        val unprotected = WindowSecurityPolicy.evaluate(
            WindowSecurityState(
                blockScreenshots = false,
                appLockEnabled = false,
                hideRecentsPreview = false,
                isLocked = false,
                sdkInt = 34,
            ),
        )
        assertFalse(unprotected.requireFlagSecure)
        assertFalse(unprotected.disableRecentsScreenshot)
    }

    // ------------------------------------------------------------------ Screen Capture & Recording Notices

    @Test
    fun captureNoticesNeverAppearWhenProtectionIsDisabled() {
        var now = 10_000L
        val sm = dev.vis.ark.security.ScreenCaptureNoticeStateMachine(clock = { now })

        assertEquals(null, sm.onScreenshotDetected(protectionEnabled = false))
        assertEquals(null, sm.onScreenRecordingVisibilityChanged(visible = true, protectionEnabled = false))
        assertEquals(null, sm.activeNotice)
        assertTrue(sm.isRecordingOrSharingVisible)
    }

    @Test
    fun screenshotNoticeAppliesCooldownAndAvoidsDuplicateSpam() {
        var now = 20_000L
        val sm = dev.vis.ark.security.ScreenCaptureNoticeStateMachine(clock = { now }, screenshotCooldownMs = 3_000L)

        val first = sm.onScreenshotDetected(protectionEnabled = true)
        assertEquals(dev.vis.ark.security.CaptureRestrictionEvent.SCREENSHOT_ATTEMPT, first?.event)

        // Rapid duplicate callback within cooldown is suppressed.
        now += 1_000L
        assertEquals(null, sm.onScreenshotDetected(protectionEnabled = true))

        // After cooldown elapses, a genuine new attempt notifies again.
        now += 2_500L
        val second = sm.onScreenshotDetected(protectionEnabled = true)
        assertEquals(dev.vis.ark.security.CaptureRestrictionEvent.SCREENSHOT_ATTEMPT, second?.event)
        assertTrue(second!!.id > first!!.id)
    }

    @Test
    fun recordingAndSharingNoticeFiresOncePerActiveSessionAndResetsAfterStop() {
        val sm = dev.vis.ark.security.ScreenCaptureNoticeStateMachine(clock = { 50_000L })

        // Session starts (or was already active before Ark opened): fires once.
        val first = sm.onScreenRecordingVisibilityChanged(visible = true, protectionEnabled = true)
        assertEquals(dev.vis.ark.security.CaptureRestrictionEvent.SCREEN_CAPTURE_OR_SHARING_ACTIVE, first?.event)

        // Repeated visible callbacks (e.g. tab switches / activity transitions) do NOT duplicate the banner.
        assertEquals(null, sm.onScreenRecordingVisibilityChanged(visible = true, protectionEnabled = true))

        // Manual/auto dismiss clears the banner without re-triggering during the same active session.
        sm.dismiss(first!!.id)
        assertEquals(null, sm.activeNotice)
        assertEquals(null, sm.onScreenRecordingVisibilityChanged(visible = true, protectionEnabled = true))

        // Recording stops -> state resets -> a brand new recording/sharing session notifies again.
        sm.onScreenRecordingVisibilityChanged(visible = false, protectionEnabled = true)
        assertFalse(sm.isRecordingOrSharingVisible)
        val next = sm.onScreenRecordingVisibilityChanged(visible = true, protectionEnabled = true)
        assertEquals(dev.vis.ark.security.CaptureRestrictionEvent.SCREEN_CAPTURE_OR_SHARING_ACTIVE, next?.event)
    }

    @Test
    fun disablingProtectionClearsActiveRestrictionNoticeImmediately() {
        val sm = dev.vis.ark.security.ScreenCaptureNoticeStateMachine(clock = { 10_000L })
        sm.onScreenRecordingVisibilityChanged(visible = true, protectionEnabled = true)
        assertTrue(sm.activeNotice != null)

        sm.onProtectionChanged(protectionEnabled = false)
        assertEquals(null, sm.activeNotice)

        // Turning protection back on while recording is still active notifies again.
        val resumed = sm.onScreenRecordingVisibilityChanged(visible = true, protectionEnabled = true)
        assertEquals(dev.vis.ark.security.CaptureRestrictionEvent.SCREEN_CAPTURE_OR_SHARING_ACTIVE, resumed?.event)
    }
}
