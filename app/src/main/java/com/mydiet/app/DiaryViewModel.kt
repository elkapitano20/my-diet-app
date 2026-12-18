package com.mydiet.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mydiet.app.core.Entry
import com.mydiet.app.core.Macros
import com.mydiet.app.core.MealParser
import com.mydiet.app.core.Product
import com.mydiet.app.core.ProductMatcher
import com.mydiet.app.core.Resolved
import com.mydiet.app.core.resolve
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToLong

fun Double.whole() = roundToLong().toString()

/** Pozycja, o którą trzeba dopytać; [date] to dzień, do którego trafi. */
data class Question(val id: Long, val date: LocalDate, val spoken: String, val product: Product?, val grams: Double?)

/** Cel kaloryczny oglądanego dnia; [ownDay]: ustawiony tylko dla tego dnia. */
data class Goal(val kcal: Double, val ownDay: Boolean)

data class Notice(val text: String, val undoIds: List<Long> = emptyList())

class DiaryViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store.get(app)

    var date: LocalDate by mutableStateOf(LocalDate.now()); private set
    var entries: List<Entry> by mutableStateOf(emptyList()); private set
    var questions: List<Question> by mutableStateOf(emptyList()); private set
    var custom: List<Product> by mutableStateOf(store.customProducts()); private set
    var goal: Goal? by mutableStateOf(null); private set
    var notice: Notice? by mutableStateOf(null)
    var healthSync: Boolean by mutableStateOf(store.healthSync); private set

    private var followsToday = true
    private var nextQuestion = 0L

    init { reload() }

    fun show(day: LocalDate) {
        date = day
        followsToday = day == LocalDate.now()
        reload()
    }

    /** Aplikacja otwarta wczoraj i wznowiona dziś ma pokazywać dzisiejszy dzień. */
    fun onResume() {
        if (followsToday) show(LocalDate.now())
        sync()
    }

    /** [alternatives]: warianty rozpoznanej mowy, od najbardziej prawdopodobnego. */
    fun addSpoken(alternatives: List<String>) {
        if (alternatives.firstOrNull()?.let(MealParser::mentionsKcal) == true) {
            val meal = alternatives.firstNotNullOfOrNull(MealParser::parseDirect)
            if (meal == null) {
                notice = Notice("Nie zrozumiałem. Powiedz np. „obiad 650 kcal, 40 g białka, 20 g tłuszczu, 60 g węglowodanów”, a składniki dodaj osobno.")
                return
            }
            meal.daysAgo?.let { show(LocalDate.now().minusDays(it.toLong())) }
            val missing = listOfNotNull("białka".takeIf { meal.protein == null }, "tłuszczu".takeIf { meal.fat == null },
                "węglowodanów".takeIf { meal.carbs == null })
            addDirect(meal.name, Macros(meal.kcal, meal.protein ?: 0.0, meal.fat ?: 0.0, meal.carbs ?: 0.0),
                if (missing.isEmpty()) "" else ". Nie podano: ${missing.joinToString(", ")} – liczę jako 0")
            return
        }
        val parsed = alternatives.map { MealParser.parse(it) }.filter { it.items.isNotEmpty() }
        if (parsed.isEmpty()) {
            notice = Notice("Nie rozpoznałem składników. Powiedz np. „200 g ryżu i 150 g kurczaka”.")
            return
        }
        fun resolved(i: Int) = parsed[i].items.map { resolve(it, custom, store.builtIn) }
        // Kolejny wariant tylko wtedy, gdy jest rozpoznany w całości, a pierwszy nie.
        val best = parsed.indices.firstOrNull { i -> resolved(i).all { it is Resolved.Ready } } ?: 0
        val day = parsed[best].daysAgo?.let { LocalDate.now().minusDays(it.toLong()) } ?: date

        val added = mutableListOf<Long>()
        val names = mutableListOf<String>()
        val asks = mutableListOf<Question>()
        for (r in resolved(best)) when (r) {
            is Resolved.Ready -> {
                added += store.add(day.toString(), r.product, r.grams)
                names += "${r.product.name} ${r.grams.whole()} g"
            }
            is Resolved.NeedsInput -> asks += Question(nextQuestion++, day, r.spoken, r.product, r.grams)
        }
        questions = questions + asks
        if (added.isNotEmpty()) notice = Notice("Dodano: " + names.joinToString(", "), added)
        show(day)
        TodayWidget.refresh(getApplication())
        sync()
    }

    fun addDirect(name: String, total: Macros, remark: String = "") {
        val id = store.addDirect(date.toString(), name, total)
        notice = Notice("Dodano: $name ${total.kcal.whole()} kcal$remark", listOf(id))
        changed()
    }

    fun updateDirect(entry: Entry, name: String, total: Macros) { store.updateDirect(entry.id, name, total); changed() }

    fun suggestions(query: String) = ProductMatcher.suggest(query, custom + store.builtIn).distinctBy { it.name to it.per100 }

    fun answer(q: Question, product: Product, grams: Double, remember: Boolean) {
        if (remember && q.product == null && q.spoken.isNotBlank()) {
            store.remember(q.spoken, product)
            custom = store.customProducts()
        }
        val id = store.add(q.date.toString(), product, grams)
        notice = Notice("Dodano: ${product.name} ${grams.whole()} g", listOf(id))
        skip(q)
        changed()
    }

    fun skip(q: Question) { questions = questions.filter { it.id != q.id } }

    fun setGrams(entry: Entry, grams: Double) { store.setGrams(entry.id, grams); changed() }
    fun delete(ids: List<Long>) { store.delete(ids); changed() }
    fun forget(product: Product) { product.aliases.forEach(store::forget); custom = store.customProducts() }

    private val prefs = app.getSharedPreferences("ui", Application.MODE_PRIVATE)

    /** O cel pytamy sami tylko raz, przy pierwszym uruchomieniu. */
    fun shouldAskForGoal() = goal == null && !prefs.getBoolean("askedForGoal", false)
    fun goalAsked() = prefs.edit().putBoolean("askedForGoal", true).apply()

    /** Cel domyślny działa od dziś, więc nie zmienia minionych dni. */
    fun setDefaultGoal(kcal: Double) {
        store.setDefaultGoal(LocalDate.now().toString(), kcal)
        if (!date.isBefore(LocalDate.now())) store.clearDayGoal(date.toString())
        reload()
    }

    fun setDayGoal(kcal: Double) { store.setDayGoal(date.toString(), kcal); reload() }
    fun clearDayGoal() { store.clearDayGoal(date.toString()); reload() }

    /** Włączenie wysyła cały dziennik; wyłączenie zostawia w Health Connect to, co już tam trafiło. */
    fun switchHealthSync(on: Boolean) {
        store.healthSync = on
        healthSync = on
        notice = Notice(if (on) "Posiłki będą wysyłane do Health Connect" else "Wysyłanie do Health Connect wyłączone")
        sync()
    }

    private fun sync() {
        if (!store.healthSync) return
        viewModelScope.launch {
            if (HealthSync.flush(getApplication()) == HealthSync.Outcome.NO_PERMISSION && store.healthSync) {
                store.healthSync = false
                healthSync = false
                notice = Notice("Health Connect nie ma zgody na zapis posiłków. Włącz wysyłanie ponownie w menu.")
            }
        }
    }

    private fun changed() { reload(); TodayWidget.refresh(getApplication()); sync() }
    private fun reload() {
        val day = date.toString()
        entries = store.entries(day)
        goal = store.dayGoal(day)?.let { Goal(it, true) } ?: store.defaultGoal(day)?.let { Goal(it, false) }
    }
}
