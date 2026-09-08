package dev.amaan.anchor.block

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.blockDataStore: DataStore<Preferences> by preferencesDataStore(name = "anchor_blocks")

class BlockStore(private val context: Context) {
    private object Keys {
        val SET_PACKAGES = stringSetPreferencesKey("set_packages")
        val MODE = stringPreferencesKey("budget_mode")
        val MINUTES = intPreferencesKey("budget_minutes")

        val ACTIVE_DATE = stringPreferencesKey("active_date")
        val ACTIVE_UNTIL = longPreferencesKey("active_until")
        val ACTIVE_PACKAGES = stringSetPreferencesKey("active_packages")
        val ACTIVE_MODE = stringPreferencesKey("active_budget_mode")
        val ACTIVE_MINUTES = intPreferencesKey("active_budget_minutes")

        val USAGE_DATE = stringPreferencesKey("usage_date")
        val USAGE_DAY = longPreferencesKey("usage_day_millis")
        val USAGE_HOUR_KEY = longPreferencesKey("usage_hour_key")
        val USAGE_HOUR = longPreferencesKey("usage_hour_millis")

        val RETIRED = listOf(
            stringSetPreferencesKey("rules"), intPreferencesKey("set_duration"), intPreferencesKey("hold_hours"),
            stringPreferencesKey("default_mode"), stringPreferencesKey("active_mode"),
            intPreferencesKey("per_hour_minutes"), intPreferencesKey("per_day_minutes"),
            intPreferencesKey("active_per_hour"), intPreferencesKey("active_per_day"),
        )
    }

    val defaults: Flow<BlockDefaults> = context.blockDataStore.data.map { p ->
        val base = BlockDefaults()
        BlockDefaults(
            packages = p[Keys.SET_PACKAGES].orEmpty(),
            mode = p[Keys.MODE]?.let { runCatching { BudgetMode.valueOf(it) }.getOrNull() } ?: base.mode,
            minutes = p[Keys.MINUTES] ?: base.minutes,
        )
    }

    val active: Flow<ActiveBlock?> = context.blockDataStore.data.map { p ->
        val date = p[Keys.ACTIVE_DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@map null
        ActiveBlock(
            date = date,
            untilMillis = p[Keys.ACTIVE_UNTIL] ?: return@map null,
            packages = p[Keys.ACTIVE_PACKAGES].orEmpty(),
            mode = p[Keys.ACTIVE_MODE]?.let { runCatching { BudgetMode.valueOf(it) }.getOrNull() } ?: BudgetMode.HOURLY,
            minutes = p[Keys.ACTIVE_MINUTES] ?: 0,
        )
    }

    val usage: Flow<BudgetUsage> = context.blockDataStore.data.map { p ->
        BudgetUsage(
            date = p[Keys.USAGE_DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            dayMillis = p[Keys.USAGE_DAY] ?: 0L,
            hourKey = p[Keys.USAGE_HOUR_KEY] ?: 0L,
            hourMillis = p[Keys.USAGE_HOUR] ?: 0L,
        )
    }

    suspend fun saveDefaults(defaults: BlockDefaults) {
        val own = context.packageName
        val home = BlockPolicy.homePackage(context)
        val clean = defaults.packages.map(String::trim).filterNot { BlockPolicy.isProtected(it, own, home) }.toSet()
        context.blockDataStore.edit { p ->
            p[Keys.SET_PACKAGES] = clean
            p[Keys.MODE] = defaults.mode.name
            p[Keys.MINUTES] = defaults.minutes.coerceIn(1, 24 * 60)
            // A change in settings applies to today's block straight away; usage so far is kept.
            if (p[Keys.ACTIVE_DATE] != null) {
                p[Keys.ACTIVE_PACKAGES] = clean
                p[Keys.ACTIVE_MODE] = defaults.mode.name
                p[Keys.ACTIVE_MINUTES] = defaults.minutes.coerceIn(1, 24 * 60)
            }
        }
    }

    /** Freeze the defaults into today's block. Returns false when there are no apps to block. */
    suspend fun start(date: LocalDate, untilMillis: Long): Boolean {
        val d = defaults.first()
        if (d.isEmpty || untilMillis <= System.currentTimeMillis()) return false
        context.blockDataStore.edit { p ->
            p[Keys.ACTIVE_DATE] = date.toString()
            p[Keys.ACTIVE_UNTIL] = untilMillis
            p[Keys.ACTIVE_PACKAGES] = d.packages
            p[Keys.ACTIVE_MODE] = d.mode.name
            p[Keys.ACTIVE_MINUTES] = d.minutes
            listOf(Keys.USAGE_DATE, Keys.USAGE_DAY, Keys.USAGE_HOUR_KEY, Keys.USAGE_HOUR).forEach { p.remove(it) }
        }
        return true
    }

    suspend fun clear() {
        context.blockDataStore.edit { p ->
            listOf(Keys.ACTIVE_DATE, Keys.ACTIVE_UNTIL, Keys.ACTIVE_PACKAGES, Keys.ACTIVE_MODE, Keys.ACTIVE_MINUTES).forEach { p.remove(it) }
        }
    }

    suspend fun clearRetiredData() {
        context.blockDataStore.edit { p -> Keys.RETIRED.forEach { p.remove(it) } }
    }

    /** Drops an expired block so the surfaces stop showing it. */
    suspend fun clearExpired(nowMillis: Long = System.currentTimeMillis()) {
        val current = active.first() ?: return
        if (!BlockBudget.isActive(current, nowMillis)) clear()
    }

    suspend fun addUsage(elapsedMillis: Long, nowMillis: Long = System.currentTimeMillis()) {
        val current = active.first() ?: return
        val next = BlockBudget.accumulate(current, usage.first(), elapsedMillis, nowMillis)
        context.blockDataStore.edit { p ->
            p[Keys.USAGE_DATE] = next.date.toString()
            p[Keys.USAGE_DAY] = next.dayMillis
            p[Keys.USAGE_HOUR_KEY] = next.hourKey
            p[Keys.USAGE_HOUR] = next.hourMillis
        }
    }
}
