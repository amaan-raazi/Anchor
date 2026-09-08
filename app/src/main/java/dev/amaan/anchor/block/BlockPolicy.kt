package dev.amaan.anchor.block

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityManager

object BlockPolicy {
    private val protected = setOf(
        "com.android.phone", "com.android.dialer", "com.android.settings", "com.android.systemui",
        "com.google.android.dialer", "com.android.emergency",
    )

    fun isProtected(packageName: String, ownPackage: String, homePackage: String? = null): Boolean =
        packageName.isBlank() || packageName == ownPackage || packageName in protected || packageName == homePackage

    fun isActive(untilMillis: Long, now: Long): Boolean = untilMillis > now

    fun homePackage(context: Context): String? = context.packageManager
        .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        ?.activityInfo?.packageName

    /** True when the user has switched Anchor's accessibility service on. */
    fun serviceEnabled(context: Context): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == context.packageName }
    }
}
