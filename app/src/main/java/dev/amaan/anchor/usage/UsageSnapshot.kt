package dev.amaan.anchor.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class UsageSnapshot(val date: LocalDate, val packageName: String, val label: String, val minutes: Long)

data class UsageEventPoint(val timestamp: Long, val packageName: String?, val foreground: Boolean, val screenOff: Boolean = false)

object UsageEventAggregator {
    fun aggregate(
        events: List<UsageEventPoint>,
        zone: ZoneId,
        firstDate: LocalDate,
        lastDate: LocalDate,
        endMillis: Long = lastDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
    ): Map<Pair<LocalDate, String>, Long> {
        if (lastDate.isBefore(firstDate)) return emptyMap()
        val start = firstDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = endMillis.coerceAtLeast(start)
        var active: String? = null
        var cursor = start
        val totals = mutableMapOf<Pair<LocalDate, String>, Long>()
        fun add(until: Long) {
            val pkg = active ?: return
            var from = cursor
            while (from < until) {
                val date = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
                val boundary = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli().coerceAtMost(until)
                totals[date to pkg] = (totals[date to pkg] ?: 0L) + boundary - from
                from = boundary
            }
        }
        events.sortedBy { it.timestamp }.forEach { point ->
            if (point.timestamp < start) {
                active = if (point.screenOff || !point.foreground) null else point.packageName ?: active
                return@forEach
            }
            if (point.timestamp > end) return@forEach
            val at = point.timestamp.coerceIn(start, end)
            add(at); cursor = at
            active = when {
                point.screenOff -> null
                point.foreground -> point.packageName
                point.packageName == active -> null
                else -> active // another app going to the background does not change who is in front
            }
        }
        add(end)
        return totals.mapValues { it.value / 60_000L }
    }
}

private val Context.usageDataStore: DataStore<Preferences> by preferencesDataStore(name = "anchor_usage")

class UsageSnapshotStore(private val context: Context) {
    private val key = stringSetPreferencesKey("daily")
    private val backfillKey = stringPreferencesKey("backfill_date")

    val snapshots: Flow<List<UsageSnapshot>> = context.usageDataStore.data.map { p ->
        p[key].orEmpty().mapNotNull { raw ->
            val parts = raw.split(SEP, limit = 4)
            if (parts.size != 4) return@mapNotNull null
            UsageSnapshot(
                runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@mapNotNull null,
                parts[1], parts[2], parts[3].toLongOrNull() ?: return@mapNotNull null,
            )
        }.sortedWith(compareByDescending<UsageSnapshot> { it.date }.thenByDescending { it.minutes })
    }

    fun hasAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        return appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    suspend fun record(date: LocalDate, packageName: String, label: String, minutes: Long) {
        context.usageDataStore.edit { p ->
            p[key] = p[key].orEmpty().filterNot { it.startsWith("$date$SEP$packageName$SEP") }
                .plus("$date$SEP$packageName$SEP${label.replace(SEP, " ")}$SEP${minutes.coerceAtLeast(0)}").toSet()
        }
    }

    /** Records today; the seven-day backfill runs once per calendar day. */
    suspend fun recordToday() {
        if (!hasAccess()) return
        val today = LocalDate.now().toString()
        val backfilled = context.usageDataStore.data.first()[backfillKey] == today
        recordRecentDays(if (backfilled) 1 else 7)
        if (!backfilled) context.usageDataStore.edit { it[backfillKey] = today }
    }

    suspend fun recordRecentDays(days: Int) {
        if (!hasAccess()) return
        val zone = ZoneId.systemDefault()
        val lastDate = LocalDate.now()
        val firstDate = lastDate.minusDays((days - 1).coerceAtLeast(0).toLong())
        val begin = firstDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = lastDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli().coerceAtMost(System.currentTimeMillis())
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return
        val events = manager.queryEvents(begin - 24 * 60 * 60_000L, end)
        val points = mutableListOf<UsageEventPoint>()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> points += UsageEventPoint(event.timeStamp, event.packageName, true)
                UsageEvents.Event.MOVE_TO_BACKGROUND -> points += UsageEventPoint(event.timeStamp, event.packageName, false)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN -> points += UsageEventPoint(event.timeStamp, null, false, true)
            }
        }
        val totals = UsageEventAggregator.aggregate(points, zone, firstDate, lastDate, end)
        val pm = context.packageManager
        val knownLabels = snapshots.first().associate { it.packageName to it.label }
        totals.filterValues { it > 0 }.forEach { (key, minutes) ->
            val (date, packageName) = key
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString() }
                .getOrElse { knownLabels[packageName] ?: packageName }
            record(date, packageName, label, minutes)
        }
    }

    companion object {
        /** ASCII unit separator; kept as a char code so no editor mangles the escape. */
        private val SEP = 31.toChar().toString()
    }
}
