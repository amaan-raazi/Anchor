package dev.amaan.anchor

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.amaan.anchor.block.BlockDefaults
import dev.amaan.anchor.block.BlockStore
import dev.amaan.anchor.block.BudgetMode
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.reminder.AnchorReceiver
import dev.amaan.anchor.reminder.ReminderBootReceiver
import dev.amaan.anchor.tick.TickReceiver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AnchorAndroidTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun sensitiveDataAndActionReceiversStayPrivate() {
        val info = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertFalse(info.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0)
        listOf(ReminderBootReceiver::class.java, AnchorReceiver::class.java, TickReceiver::class.java).forEach { receiver ->
            assertFalse(context.packageManager.getReceiverInfo(ComponentName(context, receiver), 0).exported)
        }
    }

    @Test
    fun pauseHistorySurvivesPauseAndResumeRemovesFutureDays() = runBlocking {
        val store = AnchorStore(context)
        val from = LocalDate.now().plusDays(100)
        val until = from.plusDays(2)

        store.pauseUntil(until, from)
        assertTrue(dates(from, until).all { it in store.pausedDays.first() })
        store.resume()
        assertTrue(dates(from, until).none { it in store.pausedDays.first() })
    }

    @Test
    fun blockDefaultsSkipProtectedPackagesAndStartFreezesThem() = runBlocking {
        val store = BlockStore(context)
        store.saveDefaults(BlockDefaults(setOf("com.example.social", "com.android.settings", context.packageName), BudgetMode.DAILY, 45))
        val defaults = store.defaults.first()
        assertEquals(setOf("com.example.social"), defaults.packages)

        val until = System.currentTimeMillis() + 60_000L
        assertTrue(store.start(LocalDate.now(), until))
        val active = store.active.first()!!
        assertEquals(until, active.untilMillis)
        assertEquals(BudgetMode.DAILY, active.mode)
        assertEquals(45, active.minutes)

        store.addUsage(30_000L)
        assertEquals(30_000L, store.usage.first().dayMillis)

        store.clear()
        assertNull(store.active.first())
        store.saveDefaults(BlockDefaults())
    }

    @Test
    fun settingsAreReachable() {
        composeRule.onNodeWithText("settings").performClick()
        composeRule.onNodeWithText("sleep").performScrollTo().assertIsDisplayed()
    }

    private fun dates(from: LocalDate, until: LocalDate): Sequence<LocalDate> =
        generateSequence(from) { date -> date.plusDays(1).takeUnless { it.isAfter(until) } }
}
