package dev.amaan.anchor.block

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.view.accessibility.AccessibilityEvent
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.notify.StatusNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * Whole-app blocker. A blocked app may stay while its budget lasts; foreground time is counted
 * from window changes. When the budget is spent, a stop overlay covers the app and "ok" goes home.
 * Best-effort and user-controlled: the service can be switched off in system settings at any time.
 */
class AnchorBlockAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store by lazy { BlockStore(applicationContext) }
    private val handler by lazy { Handler(mainLooper) }
    private val overlay by lazy { StopOverlay(this) { dismissStop() } }

    @Volatile private var active: ActiveBlock? = null
    @Volatile private var usage: BudgetUsage = BudgetUsage()
    private var homePackage: String? = null

    private var foreground: String? = null
    private var since: Long = 0L
    private var lastNotifyAt: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        homePackage = BlockPolicy.homePackage(this)
        scope.launch { store.active.collect { active = it } }
        scope.launch { store.usage.collect { usage = it } }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == applicationContext.packageName) return
        val blocked = active?.let { packageName in it.packages } == true
        if (overlay.isShowing && !blocked) overlay.hide()
        if (packageName == foreground) return
        val now = System.currentTimeMillis()
        settle(now)
        if (BlockPolicy.isProtected(packageName, applicationContext.packageName, homePackage)) return
        evaluate(packageName, now)
    }

    /** Close the previous blocked-app session and book its time. */
    private fun settle(now: Long) {
        handler.removeCallbacksAndMessages(null)
        val previous = foreground ?: return
        foreground = null
        val block = active ?: return
        if (previous !in block.packages) return
        val elapsed = now - since
        usage = BlockBudget.accumulate(block, usage, elapsed, now)
        scope.launch { store.addUsage(elapsed, now) }
        maybeNotify(now)
    }

    private fun evaluate(packageName: String, now: Long) {
        val block = active ?: return
        if (packageName !in block.packages) return
        val allowance = BlockBudget.allowanceMillis(block, usage, now) ?: return
        if (allowance <= 0L) {
            foreground = null
            stop(block, packageName, now)
            return
        }
        foreground = packageName
        since = now
        handler.postDelayed({ settle(System.currentTimeMillis()); evaluate(packageName, System.currentTimeMillis()) }, allowance + 250L)
    }

    private fun stop(block: ActiveBlock, packageName: String, now: Long) {
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName.substringAfterLast('.'))
        val backAt = Instant.ofEpochMilli(BlockBudget.nextAllowanceAt(block, now)).atZone(ZoneId.systemDefault())
        val tomorrow = backAt.toLocalDate().isAfter(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate())
        val back = formatClock(backAt.hour * 60 + backAt.minute) + if (tomorrow) " tomorrow" else ""
        overlay.show(label, back, BlockBudget.summary(block, usage, now))
        maybeNotify(now)
    }

    private fun dismissStop() {
        overlay.hide()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun maybeNotify(now: Long) {
        if (now - lastNotifyAt < 60_000L) return
        lastNotifyAt = now
        StatusNotifier.refresh(applicationContext)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        overlay.hide()
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        super.onDestroy()
    }
}
