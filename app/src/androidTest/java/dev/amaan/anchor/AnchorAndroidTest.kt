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
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.data.WidgetColour
import dev.amaan.anchor.focus.FocusActionReceiver
import dev.amaan.anchor.reminder.OutOfBedReceiver
import dev.amaan.anchor.reminder.ReminderBootReceiver
import dev.amaan.anchor.reminder.ReminderReceiver
import dev.amaan.anchor.widget.WidgetPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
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

        val receivers = listOf(
            ReminderBootReceiver::class.java,
            FocusActionReceiver::class.java,
            ReminderReceiver::class.java,
            OutOfBedReceiver::class.java,
        )
        receivers.forEach { receiver ->
            val infoForReceiver = context.packageManager.getReceiverInfo(ComponentName(context, receiver), 0)
            assertFalse(infoForReceiver.exported)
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
    fun nestedAnchorSettingsAreReachable() {
        composeRule.onNodeWithText("settings").performClick()
        composeRule.onNodeWithText("edit").performClick()
        composeRule.onNodeWithText("gradually move my anchor").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("advanced schedule").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun widgetTextColoursAreStoredPerWidget() {
        val first = 901
        val second = 902
        WidgetPreferences.set(context, first, WidgetColour.WHITE)
        WidgetPreferences.set(context, second, WidgetColour.BLACK)

        assertEquals(WidgetColour.WHITE, WidgetPreferences.get(context, first))
        assertEquals(WidgetColour.BLACK, WidgetPreferences.get(context, second))

        WidgetPreferences.remove(context, first)
        WidgetPreferences.remove(context, second)
    }

    private fun dates(from: LocalDate, until: LocalDate): Sequence<LocalDate> =
        generateSequence(from) { date -> date.plusDays(1).takeUnless { it.isAfter(until) } }
}
