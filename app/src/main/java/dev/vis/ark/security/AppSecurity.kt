package dev.vis.ark.security

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.vis.ark.data.Prefs
import java.lang.ref.WeakReference

/**
 * Configurable inactivity grace period before App Lock re-engages after Ark leaves the foreground.
 */
enum class AutoLockTimeout(val id: Int, val label: String, val durationMs: Long) {
    IMMEDIATELY(0, "Immediately", 0L),
    ONE_MINUTE(1, "After 1 minute", 60_000L),
    FIVE_MINUTES(2, "After 5 minutes", 5L * 60_000L),
    FIFTEEN_MINUTES(3, "After 15 minutes", 15L * 60_000L),
    THIRTY_MINUTES(4, "After 30 minutes", 30L * 60_000L),
    ;

    companion object {
        fun fromId(id: Int): AutoLockTimeout = entries.firstOrNull { it.id == id } ?: IMMEDIATELY
    }
}

/**
 * Inputs used to compute window-level privacy flags without conflicting features.
 */
data class WindowSecurityState(
    val blockScreenshots: Boolean,
    val appLockEnabled: Boolean,
    val hideRecentsPreview: Boolean,
    val isLocked: Boolean,
    val isPrivateTabActive: Boolean = false,
    val sdkInt: Int = Build.VERSION.SDK_INT,
)

/**
 * Resulting Android window privacy configuration for an Activity, Dialog, Popup, or SurfaceView.
 */
data class WindowSecurityDecision(
    /** True when WindowManager.LayoutParams.FLAG_SECURE and SurfaceView.setSecure(true) must be active. */
    val requireFlagSecure: Boolean,
    /** True when Activity.setRecentsScreenshotEnabled(false) must be applied (Android 13+). */
    val disableRecentsScreenshot: Boolean,
    /** True on Android 12 and below when Recents preview protection relies on FLAG_SECURE fallback. */
    val usingLegacyRecentsFallback: Boolean,
)

/**
 * Centralized window security policy coordinating Screenshot, Screen Recording & Screen Sharing
 * restriction, App Lock, Hide preview in Recents, and private browsing without conflicting flags.
 */
object WindowSecurityPolicy {
    private val trackedActivities = mutableListOf<WeakReference<Activity>>()
    private val surfaceSecureStates = java.util.WeakHashMap<SurfaceView, Boolean>()
    @Volatile
    private var lifecycleGuardInstalled = false

    fun evaluate(state: WindowSecurityState): WindowSecurityDecision {
        val recentsHiddenByAppLock = state.appLockEnabled && state.hideRecentsPreview
        val supportsRecentsApi = state.sdkInt >= Build.VERSION_CODES.TIRAMISU

        return if (supportsRecentsApi) {
            WindowSecurityDecision(
                requireFlagSecure = state.blockScreenshots,
                disableRecentsScreenshot = state.blockScreenshots || recentsHiddenByAppLock || state.isLocked,
                usingLegacyRecentsFallback = false,
            )
        } else {
            val needSecure = state.blockScreenshots || recentsHiddenByAppLock
            WindowSecurityDecision(
                requireFlagSecure = needSecure,
                disableRecentsScreenshot = false,
                usingLegacyRecentsFallback = recentsHiddenByAppLock && !state.blockScreenshots,
            )
        }
    }

    fun currentDecision(
        isLocked: Boolean = AppLockController.locked,
        isPrivateTabActive: Boolean = false,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): WindowSecurityDecision = evaluate(
        WindowSecurityState(
            blockScreenshots = Prefs.blockScreenshots,
            appLockEnabled = Prefs.appLock,
            hideRecentsPreview = Prefs.hideRecentsPreview,
            isLocked = isLocked,
            isPrivateTabActive = isPrivateTabActive,
            sdkInt = sdkInt,
        ),
    )

    /**
     * Registers a process-wide [Application.ActivityLifecycleCallbacks] guard so every Activity
     * (MainActivity, PwaActivity, PwaShareActivity, etc.) receives FLAG_SECURE and Android 15+
     * sensitive-content protection before its first frame, and attaches/detaches Android 14+/15+
     * capture detection callbacks cleanly across lifecycle transitions.
     */
    fun installGlobalActivityGuard(app: Application) {
        if (lifecycleGuardInstalled) return
        lifecycleGuardInstalled = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                trackActivity(activity)
                runCatching { applyTo(activity) }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                trackActivity(activity)
                runCatching { applyTo(activity) }
            }

            override fun onActivityStarted(activity: Activity) {
                val decision = runCatching { applyTo(activity) }.getOrNull()
                if (decision != null) {
                    ScreenCaptureCallbackRegistry.onActivityStarted(activity, decision.requireFlagSecure)
                }
            }

            override fun onActivityResumed(activity: Activity) {
                runCatching { applyTo(activity) }
            }

            override fun onActivityPaused(activity: Activity) {}

            override fun onActivityStopped(activity: Activity) {
                ScreenCaptureCallbackRegistry.onActivityStopped(activity)
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {
                ScreenCaptureCallbackRegistry.onActivityDestroyed(activity)
                untrackActivity(activity)
            }
        })
    }

    private fun trackActivity(activity: Activity) {
        synchronized(trackedActivities) {
            trackedActivities.removeAll { it.get() == null || it.get() === activity }
            trackedActivities.add(WeakReference(activity))
        }
    }

    private fun untrackActivity(activity: Activity) {
        synchronized(trackedActivities) {
            trackedActivities.removeAll { it.get() == null || it.get() === activity }
        }
    }

    /** Re-applies the active window security policy immediately to all live Ark activities. */
    fun reapplyAllActiveActivities(
        isLocked: Boolean = AppLockController.locked,
        isPrivateTabActive: Boolean = false,
    ) {
        val decision = currentDecision(isLocked = isLocked, isPrivateTabActive = isPrivateTabActive)
        ScreenCaptureNoticeController.onProtectionChanged(decision.requireFlagSecure)
        val live = synchronized(trackedActivities) {
            trackedActivities.removeAll { it.get() == null }
            trackedActivities.mapNotNull { it.get() }
        }
        live.forEach { act ->
            if (!act.isFinishing && !act.isDestroyed) {
                act.runOnUiThread {
                    runCatching { applyTo(act, isLocked = isLocked, isPrivateTabActive = isPrivateTabActive) }
                }
            }
        }
    }

    fun applyTo(
        activity: Activity,
        isLocked: Boolean = AppLockController.locked,
        isPrivateTabActive: Boolean = false,
    ): WindowSecurityDecision {
        val decision = currentDecision(isLocked = isLocked, isPrivateTabActive = isPrivateTabActive)
        val window = activity.window
        if (window != null) {
            if (decision.requireFlagSecure) {
                window.setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE,
                )
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            val decor = window.peekDecorView()
            if (decor != null) {
                applyContentSensitivity(decor, decision.requireFlagSecure)
                applySecureToSurfaceViews(decor, decision.requireFlagSecure)
                if (decor.isAttachedToWindow) {
                    runCatching { activity.windowManager.updateViewLayout(decor, window.attributes) }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { activity.setRecentsScreenshotEnabled(!decision.disableRecentsScreenshot) }
        }
        ScreenCaptureCallbackRegistry.sync(activity, decision.requireFlagSecure)
        if (!decision.requireFlagSecure) {
            ScreenCaptureNoticeController.onProtectionChanged(false)
        }
        return decision
    }

    /**
     * Marks a view (such as the Activity decorView or GeckoView) with Android 15+'s official
     * [View.CONTENT_SENSITIVITY_SENSITIVE] flag so the OS screen-sharing / MediaProjection
     * sensitive-content protection pipeline reinforces FLAG_SECURE.
     */
    fun applyContentSensitivity(view: View?, sensitive: Boolean) {
        if (view == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val target = if (sensitive) View.CONTENT_SENSITIVITY_SENSITIVE else View.CONTENT_SENSITIVITY_AUTO
                if (view.contentSensitivity != target) {
                    view.contentSensitivity = target
                }
            }
        }
    }

    /**
     * Marks all [SurfaceView] descendants (including GeckoView's compositor and fullscreen video layers)
     * as secure so SurfaceFlinger blocks screenshots, screen recordings, and MediaProjection capture
     * on hardware-accelerated web content layers as well as the host window.
     *
     * When the secure flag changes on a visible, already-attached [SurfaceView] (e.g. toggling the
     * setting in split-screen), cycles visibility once so Android recreates the underlying Surface
     * immediately without restarting the app or reloading the page.
     */
    fun applySecureToSurfaceViews(root: View?, secure: Boolean) {
        if (root == null) return
        applyContentSensitivity(root, secure)
        if (root is SurfaceView) {
            val prev = synchronized(surfaceSecureStates) {
                val old = surfaceSecureStates[root]
                surfaceSecureStates[root] = secure
                old
            }
            runCatching { root.setSecure(secure) }
            if (prev != null && prev != secure && root.isAttachedToWindow && root.visibility == View.VISIBLE) {
                runCatching {
                    root.visibility = View.INVISIBLE
                    root.post {
                        if (root.isAttachedToWindow) root.visibility = View.VISIBLE
                    }
                }
            }
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                applySecureToSurfaceViews(root.getChildAt(i), secure)
            }
        }
    }

    fun shouldSecureDialogs(isLocked: Boolean = AppLockController.locked): Boolean =
        currentDecision(isLocked = isLocked).requireFlagSecure

    fun shouldSecureSurfaces(isLocked: Boolean = AppLockController.locked): Boolean =
        currentDecision(isLocked = isLocked).requireFlagSecure
}

/**
 * Pure monotonic-clock App Lock state machine.
 *
 * Security invariants:
 * - Uses [clock] (`SystemClock.elapsedRealtime()`) so changing the wall clock cannot bypass timeout.
 * - Requires authentication after every fresh process launch or device restart ([unlockedInProcess] starts false).
 * - Preserves unlocked state across configuration changes and Ark-initiated system sheets (file picker, permissions, auth).
 * - Tracks started Ark activities so moving between MainActivity and PwaActivity does not falsely trigger background lock.
 */
class AppLockStateMachine(
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private var _locked: Boolean = false
    val isLocked: Boolean get() = _locked

    private var unlockedInProcess: Boolean = false
    private var backgroundedAtElapsedMs: Long? = null
    private var startedActivities: Int = 0
    private var externalFlowDepth: Int = 0
    private var authInFlight: Boolean = false

    val hasExternalFlow: Boolean get() = externalFlowDepth > 0 || authInFlight

    fun onActivityCreated(appLockEnabled: Boolean): Boolean {
        if (!appLockEnabled) {
            _locked = false
            unlockedInProcess = true
            backgroundedAtElapsedMs = null
        } else if (!unlockedInProcess) {
            _locked = true
        }
        return _locked
    }

    fun onActivityStarted(appLockEnabled: Boolean, timeout: AutoLockTimeout): Boolean {
        startedActivities++
        if (!appLockEnabled) {
            _locked = false
            backgroundedAtElapsedMs = null
            return false
        }
        if (!unlockedInProcess) {
            _locked = true
            return true
        }
        if (_locked) {
            return true
        }
        val bgAt = backgroundedAtElapsedMs
        if (bgAt != null) {
            val elapsed = clock() - bgAt
            if (elapsed < 0L || elapsed >= timeout.durationMs) {
                _locked = true
            }
            backgroundedAtElapsedMs = null
        }
        return _locked
    }

    fun onActivityStopped(
        isChangingConfigurations: Boolean,
        appLockEnabled: Boolean,
        timeout: AutoLockTimeout,
    ): Boolean {
        if (isChangingConfigurations) {
            startedActivities = (startedActivities - 1).coerceAtLeast(0)
            return _locked
        }
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities > 0) {
            // Another Ark activity (e.g. MainActivity <-> PwaActivity) is still foreground.
            return _locked
        }
        if (hasExternalFlow) {
            // Returning from our own file picker, permission dialog, or auth prompt should not re-lock.
            return _locked
        }
        if (!appLockEnabled) {
            backgroundedAtElapsedMs = null
            return false
        }
        if (backgroundedAtElapsedMs == null) {
            backgroundedAtElapsedMs = clock()
        }
        if (timeout == AutoLockTimeout.IMMEDIATELY) {
            _locked = true
        }
        return _locked
    }

    /** Called when Android broadcasts ACTION_SCREEN_OFF. */
    fun onScreenOff(appLockEnabled: Boolean, timeout: AutoLockTimeout): Boolean {
        if (!appLockEnabled) return false
        if (backgroundedAtElapsedMs == null) {
            backgroundedAtElapsedMs = clock()
        }
        if (timeout == AutoLockTimeout.IMMEDIATELY) {
            _locked = true
        }
        return _locked
    }

    /** Evaluates timeout immediately (e.g., onNewIntent before onStart) without mutating activity counters. */
    fun checkLockIfNeeded(appLockEnabled: Boolean, timeout: AutoLockTimeout): Boolean {
        if (!appLockEnabled) {
            _locked = false
            return false
        }
        if (!unlockedInProcess || _locked) {
            _locked = true
            return true
        }
        val bgAt = backgroundedAtElapsedMs
        if (bgAt != null) {
            val elapsed = clock() - bgAt
            if (elapsed < 0L || elapsed >= timeout.durationMs) {
                _locked = true
            }
        }
        return _locked
    }

    fun onUnlocked() {
        _locked = false
        unlockedInProcess = true
        backgroundedAtElapsedMs = null
    }

    fun onAppLockEnabled() {
        // User just authenticated to turn App Lock on; keep the active session unlocked.
        _locked = false
        unlockedInProcess = true
        backgroundedAtElapsedMs = null
    }

    fun onAppLockDisabled() {
        _locked = false
        unlockedInProcess = true
        backgroundedAtElapsedMs = null
    }

    fun beginExternalFlow() {
        externalFlowDepth++
    }

    fun endExternalFlow() {
        externalFlowDepth = (externalFlowDepth - 1).coerceAtLeast(0)
    }

    fun setAuthInFlight(active: Boolean) {
        authInFlight = active
    }

    fun resetForTest() {
        _locked = false
        unlockedInProcess = false
        backgroundedAtElapsedMs = null
        startedActivities = 0
        externalFlowDepth = 0
        authInFlight = false
    }
}

/**
 * Process-wide singleton exposing [AppLockStateMachine] as Compose observable state
 * across both MainActivity and PwaActivity.
 */
object AppLockController {
    private val machine = AppLockStateMachine()

    var locked by mutableStateOf(false)
        private set

    val hasExternalFlow: Boolean get() = machine.hasExternalFlow

    fun currentTimeout(): AutoLockTimeout = AutoLockTimeout.fromId(Prefs.appLockTimeout)

    fun onActivityCreated() {
        locked = machine.onActivityCreated(Prefs.appLock)
    }

    fun onActivityStarted(): Boolean {
        locked = machine.onActivityStarted(Prefs.appLock, currentTimeout())
        return locked
    }

    fun checkLockIfNeeded(): Boolean {
        locked = machine.checkLockIfNeeded(Prefs.appLock, currentTimeout())
        return locked
    }

    fun onActivityStopped(isChangingConfigurations: Boolean) {
        locked = machine.onActivityStopped(isChangingConfigurations, Prefs.appLock, currentTimeout())
    }

    fun onScreenOff() {
        locked = machine.onScreenOff(Prefs.appLock, currentTimeout())
    }

    fun onUnlocked() {
        machine.onUnlocked()
        locked = false
    }

    fun onAppLockEnabled() {
        machine.onAppLockEnabled()
        locked = false
    }

    fun onAppLockDisabled() {
        machine.onAppLockDisabled()
        locked = false
    }

    fun beginExternalFlow() = machine.beginExternalFlow()

    fun endExternalFlow() = machine.endExternalFlow()

    fun setAuthInFlight(active: Boolean) = machine.setAuthInFlight(active)
}

/**
 * Pure visibility policy for context-aware Home settings (used by UI and unit tests).
 */
data class HomeSettingsVisibility(
    val showCustomHomepageUrl: Boolean,
    val showArkHomeOptions: Boolean,
    val showWeatherDetails: Boolean,
) {
    companion object {
        const val MODE_ARK_HOME = 0
        const val MODE_BLANK = 1
        const val MODE_CUSTOM_PAGE = 2

        fun forState(homeMode: Int, weatherEnabled: Boolean): HomeSettingsVisibility =
            when (homeMode) {
                MODE_ARK_HOME -> HomeSettingsVisibility(
                    showCustomHomepageUrl = false,
                    showArkHomeOptions = true,
                    showWeatherDetails = weatherEnabled,
                )
                MODE_CUSTOM_PAGE -> HomeSettingsVisibility(
                    showCustomHomepageUrl = true,
                    showArkHomeOptions = false,
                    showWeatherDetails = false,
                )
                else -> HomeSettingsVisibility(
                    showCustomHomepageUrl = false,
                    showArkHomeOptions = false,
                    showWeatherDetails = false,
                )
            }
    }
}

/**
 * Pure visibility policy for context-aware Ad Blocker settings (used by UI and unit tests).
 */
data class AdBlockSettingsVisibility(
    val showFilters: Boolean,
    val showAllowedSites: Boolean,
) {
    companion object {
        fun forState(adBlockEnabled: Boolean): AdBlockSettingsVisibility = AdBlockSettingsVisibility(
            showFilters = adBlockEnabled,
            showAllowedSites = adBlockEnabled,
        )
    }
}

/**
 * Pure helper building uBlock Origin dashboard section URLs for Filters and Allowed sites.
 */
object AdBlockDashboardUrls {
    private const val FRAGMENT_FILTERS = "3p-filters.html"
    private const val FRAGMENT_ALLOWED_SITES = "whitelist.html"

    fun filtersUrl(optionsPageUrl: String?): String? = withFragment(optionsPageUrl, FRAGMENT_FILTERS)

    fun allowedSitesUrl(optionsPageUrl: String?): String? = withFragment(optionsPageUrl, FRAGMENT_ALLOWED_SITES)

    private fun withFragment(optionsPageUrl: String?, fragment: String): String? {
        val raw = optionsPageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val base = raw.substringBefore('#')
        return "$base#$fragment"
    }
}

/**
 * Pure visibility policy for context-aware AI settings (used by UI and unit tests).
 */
data class AiSettingsVisibility(
    val aiEnabled: Boolean,
    val showAiProvider: Boolean,
    val showBrowseForMe: Boolean,
    val showPinchToSummarize: Boolean,
)

/**
 * Centralized AI master toggle policy coordinating Settings visibility and browser AI entry points.
 */
object AiSettingsPolicy {
    const val STATE_ASK = 0
    const val STATE_ENABLED = 1
    const val STATE_DISABLED = 2

    fun isAiEnabled(aiSummaryPref: Int): Boolean = aiSummaryPref == STATE_ENABLED

    fun visibilityFor(aiSummaryPref: Int): AiSettingsVisibility {
        val enabled = isAiEnabled(aiSummaryPref)
        return AiSettingsVisibility(
            aiEnabled = enabled,
            showAiProvider = enabled,
            showBrowseForMe = enabled,
            showPinchToSummarize = enabled,
        )
    }

    fun canRunAi(aiSummaryPref: Int, isPrivateTab: Boolean): Boolean =
        !isPrivateTab && isAiEnabled(aiSummaryPref)

    fun canUseBrowseForMe(aiSummaryPref: Int, browseForMePref: Boolean, isPrivateTab: Boolean): Boolean =
        !isPrivateTab && isAiEnabled(aiSummaryPref) && browseForMePref

    fun canUsePinchToSummarize(aiSummaryPref: Int, pinchPref: Boolean): Boolean =
        isAiEnabled(aiSummaryPref) && pinchPref
}
