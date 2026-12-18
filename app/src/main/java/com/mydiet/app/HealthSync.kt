package com.mydiet.app

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import com.mydiet.app.core.Entry
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Wysyłka dziennika do Health Connect, skąd czyta go m.in. Samsung Health. Tylko w jedną stronę.
 * Każdy wpis to jeden NutritionRecord z clientRecordId "entry-<id>", więc ponowna wysyłka nadpisuje, a nie dubluje.
 * Węglowodany idą tak, jak liczy je aplikacja: bez błonnika.
 */
object HealthSync {
    const val PROVIDER = "com.google.android.apps.healthdata"
    val permissions = setOf(HealthPermission.getWritePermission(NutritionRecord::class))

    enum class Outcome { DONE, NO_PERMISSION, FAILED }

    private val mutex = Mutex()

    fun status(context: Context) = HealthConnectClient.getSdkStatus(context, PROVIDER)

    suspend fun granted(context: Context) =
        HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().containsAll(permissions)

    /** Wysyła zakolejkowane zmiany; nieudane zostają w kolejce na następny raz. */
    suspend fun flush(context: Context): Outcome = mutex.withLock {
        val store = Store.get(context)
        if (!store.healthSync) return Outcome.DONE
        val pending = store.healthPending()
        if (pending.isEmpty()) return Outcome.DONE
        if (status(context) != HealthConnectClient.SDK_AVAILABLE) return Outcome.FAILED
        val client = HealthConnectClient.getOrCreate(context)
        val zone = ZoneId.systemDefault()
        val version = System.currentTimeMillis()
        val entries = pending.keys.map { it to store.entry(it) }
        try {
            if (!granted(context)) return Outcome.NO_PERMISSION
            entries.mapNotNull { it.second }.chunked(500).forEach { chunk ->
                client.insertRecords(chunk.map { record(it, zone, version) })
            }
            val gone = entries.filter { it.second == null }.map { clientId(it.first) }
            if (gone.isNotEmpty()) client.deleteRecords(NutritionRecord::class, emptyList(), gone)
        } catch (_: SecurityException) {
            return Outcome.NO_PERMISSION
        } catch (_: Exception) {
            return Outcome.FAILED
        }
        store.healthSent(pending)
        return Outcome.DONE
    }

    private fun clientId(id: Long) = "entry-$id"

    private fun record(e: Entry, zone: ZoneId, version: Long): NutritionRecord {
        val day = LocalDate.parse(e.date)
        // Godzina dodania, jeśli wpis dodano tego dnia, którego dotyczy; wpisy na inny dzień trafiają na południe.
        val start = e.at?.let(Instant::ofEpochMilli)?.takeIf { it.atZone(zone).toLocalDate() == day }
            ?: day.atTime(12, 0).atZone(zone).toInstant()
        val offset = zone.rules.getOffset(start)
        val t = e.total
        return NutritionRecord(
            startTime = start, startZoneOffset = offset,
            endTime = start.plusSeconds(60), endZoneOffset = offset,
            metadata = Metadata.manualEntry(clientRecordId = clientId(e.id), clientRecordVersion = version),
            name = if (e.direct) e.name else "${e.name} ${e.grams.whole()} g",
            mealType = mealType(start.atZone(zone).toLocalTime()),
            energy = Energy.kilocalories(t.kcal),
            protein = Mass.grams(t.protein),
            totalFat = Mass.grams(t.fat),
            totalCarbohydrate = Mass.grams(t.carbs),
        )
    }

    /** Pora posiłku z godziny: Samsung Health grupuje po niej dziennik. */
    private fun mealType(time: LocalTime) = when {
        time < LocalTime.of(11, 0) -> MealType.MEAL_TYPE_BREAKFAST
        time < LocalTime.of(16, 0) -> MealType.MEAL_TYPE_LUNCH
        time < LocalTime.of(21, 0) -> MealType.MEAL_TYPE_DINNER
        else -> MealType.MEAL_TYPE_SNACK
    }
}
