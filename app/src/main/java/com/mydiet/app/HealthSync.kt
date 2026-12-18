package com.mydiet.app

import android.content.Context
import android.util.Log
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
        if (status(context) != HealthConnectClient.SDK_AVAILABLE) {
            Log.w(TAG, "Health Connect niedostępny: status ${status(context)}")
            return Outcome.FAILED
        }
        val client = HealthConnectClient.getOrCreate(context)
        val zone = ZoneId.systemDefault()
        val version = System.currentTimeMillis()
        val now = Instant.now()
        val entries = pending.keys.map { it to store.entry(it) }
        // Rekord, którego Health Connect nie przyjmie (np. wpis na jutro), czeka w kolejce i nie blokuje reszty.
        val held = mutableSetOf<Long>()
        val records = entries.mapNotNull { it.second }.mapNotNull { e ->
            try {
                record(e, zone, version, now)
            } catch (ex: IllegalArgumentException) {
                Log.i(TAG, "Wpis ${e.id} z ${e.date} czeka: ${ex.message}")
                held += e.id
                null
            }
        }
        try {
            if (!granted(context)) return Outcome.NO_PERMISSION
            records.chunked(500).forEach { client.insertRecords(it) }
            val gone = entries.filter { it.second == null }.map { clientId(it.first) }
            if (gone.isNotEmpty()) client.deleteRecords(NutritionRecord::class, emptyList(), gone)
        } catch (e: SecurityException) {
            Log.w(TAG, "Brak zgody na zapis", e)
            return Outcome.NO_PERMISSION
        } catch (e: Exception) {
            Log.w(TAG, "Wysyłka ${pending.size} wpisów nie powiodła się", e)
            return Outcome.FAILED
        }
        store.healthSent(pending - held)
        return Outcome.DONE
    }

    private const val TAG = "HealthSync"

    private fun clientId(id: Long) = "entry-$id"

    /** Rzuca IllegalArgumentException, gdy wypada w przyszłości: Health Connect takich rekordów nie przyjmuje. */
    private fun record(e: Entry, zone: ZoneId, version: Long, now: Instant): NutritionRecord {
        val day = LocalDate.parse(e.date)
        val noon = day.atTime(12, 0).atZone(zone).toInstant()
        // Godzina dodania, jeśli wpis dodano tego dnia, którego dotyczy. Pozostałe trafiają na południe,
        // a dzisiejsze bez godziny najpóźniej na teraz.
        val end = e.at?.let(Instant::ofEpochMilli)?.takeIf { it.atZone(zone).toLocalDate() == day }
            ?: if (day == LocalDate.now(zone)) minOf(noon, now) else noon
        val start = end.minusSeconds(60)
        val offset = zone.rules.getOffset(start)
        val t = e.total
        return NutritionRecord(
            startTime = start, startZoneOffset = offset,
            endTime = end, endZoneOffset = offset,
            metadata = Metadata.manualEntry(clientRecordId = clientId(e.id), clientRecordVersion = version),
            name = if (e.direct) e.name else "${e.name} ${e.grams.whole()} g",
            mealType = mealType(end.atZone(zone).toLocalTime()),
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
