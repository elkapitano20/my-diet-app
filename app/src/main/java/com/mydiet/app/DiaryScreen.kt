package com.mydiet.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mydiet.app.core.Entry
import com.mydiet.app.core.Macros
import com.mydiet.app.core.Product
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun MyDietTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF9AD3A6), onPrimary = Color(0xFF00391A),
        primaryContainer = Color(0xFF1F5130), onPrimaryContainer = Color(0xFFCDEBD2),
        background = Color(0xFF111612), surface = Color(0xFF111612),
    ) else lightColorScheme(
        primary = Color(0xFF2E6B3F), onPrimary = Color.White,
        primaryContainer = Color(0xFFD3EBD6), onPrimaryContainer = Color(0xFF0B2E17),
        background = Color(0xFFFAFCF8), surface = Color(0xFFFAFCF8),
    )
    MaterialTheme(colorScheme = colors, content = content)
}

private val PL = Locale.forLanguageTag("pl")
private fun Double.one() = String.format(PL, "%.1f", this).removeSuffix(",0")
private fun String.number() = replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() }
private fun Macros.line() = "B ${protein.one()} · T ${fat.one()} · W ${carbs.one()}"

private fun label(d: LocalDate): String {
    val day = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PL))
    return when (d) {
        LocalDate.now() -> "Dziś, " + d.format(DateTimeFormatter.ofPattern("d MMMM", PL))
        LocalDate.now().minusDays(1) -> "Wczoraj, " + d.format(DateTimeFormatter.ofPattern("d MMMM", PL))
        else -> day.replaceFirstChar { it.uppercase(PL) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen(model: DiaryViewModel, onDictate: () -> Unit, onHealthSync: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var addingDirect by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // null = zamknięte, true = domyślnie "tylko ten dzień"
    var goalForDay by rememberSaveable { mutableStateOf<Boolean?>(if (model.shouldAskForGoal()) false else null) }
    var showProducts by rememberSaveable { mutableStateOf(false) }

    val notice = model.notice
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        val undo = notice.undoIds.isNotEmpty()
        val r = snackbar.showSnackbar(notice.text, if (undo) "Cofnij" else null, duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) model.delete(notice.undoIds)
        if (model.notice === notice) model.notice = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(label(model.date), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton({ model.show(model.date.minusDays(1)) }) { Icon(painterResource(R.drawable.ic_prev), "Poprzedni dzień") }
                    IconButton({ model.show(model.date.plusDays(1)) }) { Icon(painterResource(R.drawable.ic_next), "Następny dzień") }
                    Box {
                        IconButton({ menuOpen = true }) { Icon(painterResource(R.drawable.ic_list), "Menu") }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            DropdownMenuItem({ Text("Cel kaloryczny") }, { menuOpen = false; goalForDay = false })
                            DropdownMenuItem({ Text("Zapamiętane produkty") }, { menuOpen = false; showProducts = true })
                            DropdownMenuItem({ Text("Wysyłaj do Health Connect") }, { menuOpen = false; onHealthSync() },
                                trailingIcon = { Checkbox(model.healthSync, null) })
                        }
                    }
                },
            )
        },
        bottomBar = { InputBar(onAdd = { model.addSpoken(listOf(it)) }, onDictate = onDictate) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp)) {
            item { Summary(model.entries.fold(Macros.ZERO) { a, e -> a + e.total }, model.goal) { goalForDay = model.goal != null } }
            if (model.entries.isEmpty()) item {
                Text(
                    "Nic tu jeszcze nie ma.\nNaciśnij mikrofon i powiedz np.\n„200 g ryżu i 150 g kurczaka”.",
                    Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
            items(model.entries, key = { it.id }) { e ->
                FoodRow(e.name, if (e.direct) e.total.line() else "${e.grams.one()} g · ${e.total.line()}", "${e.total.kcal.whole()} kcal") { editing = e }
            }
            item {
                TextButton({ addingDirect = true }, Modifier.padding(top = 8.dp)) { Text("Dodaj gotowy posiłek (kcal i makro)") }
            }
        }
    }

    model.questions.firstOrNull()?.let { q -> key(q.id) { QuestionSheet(model, q) } }
    if (addingDirect) DirectMealDialog(null, onSave = { name, m -> model.addDirect(name, m); addingDirect = false },
        onDelete = null, onDismiss = { addingDirect = false })
    editing?.let { e ->
        if (e.direct) DirectMealDialog(e, onSave = { name, m -> model.updateDirect(e, name, m); editing = null },
            onDelete = { model.delete(listOf(e.id)); editing = null }, onDismiss = { editing = null })
        else EditDialog(e, onSave = { model.setGrams(e, it); editing = null },
            onDelete = { model.delete(listOf(e.id)); editing = null }, onDismiss = { editing = null })
    }
    goalForDay?.let { forDay -> GoalDialog(model, forDay) { model.goalAsked(); goalForDay = null } }
    if (showProducts) ProductsDialog(model) { showProducts = false }
}

@Composable
private fun Summary(sum: Macros, goal: Goal?, onGoal: () -> Unit) {
    Surface(onGoal, color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(20.dp)) {
            Row {
                Text(sum.kcal.whole(), Modifier.alignByBaseline(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                Text(if (goal == null) " kcal" else " / ${goal.kcal.whole()} kcal", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(8.dp))
            if (goal == null) Text("Dotknij, aby ustawić cel kaloryczny", style = MaterialTheme.typography.bodyMedium)
            else {
                val left = goal.kcal.roundToLong() - sum.kcal.roundToLong()
                LinearProgressIndicator(
                    progress = { (sum.kcal / goal.kcal).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(10.dp),
                    color = if (left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surface,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (left < 0) "Ponad cel o ${-left} kcal" else "Zostało $left kcal", style = MaterialTheme.typography.bodyMedium)
                    Text((if (goal.ownDay) "cel tego dnia · " else "") + "${(sum.kcal / goal.kcal * 100).whole()}%", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
            val shares = sum.energyShares()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("Białko" to sum.protein, "Tłuszcz" to sum.fat, "Węglowodany" to sum.carbs).forEachIndexed { i, (name, v) ->
                    Column {
                        Text("${v.one()} g", style = MaterialTheme.typography.titleMedium)
                        Text(name, style = MaterialTheme.typography.bodySmall)
                        Text(shares?.let { "${it[i]}% kcal" } ?: "–", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Cel domyślny (od dziś) albo tylko dla oglądanego dnia. */
@Composable
private fun GoalDialog(model: DiaryViewModel, initialForDay: Boolean, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(model.goal?.kcal?.one().orEmpty()) }
    var forDay by rememberSaveable { mutableStateOf(initialForDay) }
    val kcal = text.number()?.takeIf { it in 1.0..20_000.0 }
    AlertDialog(
        onDismiss,
        title = { Text("Cel kaloryczny") },
        text = {
            Column {
                NumberField(text, { text = it }, "kcal na dzień", Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                for ((value, name) in listOf(false to "Domyślny, od dziś na każdy dzień", true to "Tylko ten dzień: ${label(model.date)}"))
                    Row(Modifier.fillMaxWidth().selectable(forDay == value, role = Role.RadioButton) { forDay = value }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(forDay == value, null)
                        Text(name, Modifier.padding(start = 12.dp))
                    }
                if (model.goal?.ownDay == true) TextButton({ model.clearDayGoal(); onDismiss() }) { Text("Przywróć domyślny dla tego dnia") }
            }
        },
        confirmButton = {
            TextButton({ kcal?.let { if (forDay) model.setDayGoal(it) else model.setDefaultGoal(it) }; onDismiss() }, enabled = kcal != null) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun FoodRow(name: String, detail: String, trailing: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Text(trailing, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun InputBar(onAdd: (String) -> Unit, onDictate: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun submit() { if (text.isNotBlank()) { onAdd(text); text = "" } }
    Surface(tonalElevation = 3.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                text, { text = it }, Modifier.weight(1f), placeholder = { Text("200 g ryżu, 2 jajka…") },
                shape = MaterialTheme.shapes.extraLarge, maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton({ if (text.isBlank()) onDictate() else submit() }, Modifier.size(56.dp)) {
                if (text.isBlank()) Icon(painterResource(R.drawable.ic_mic), "Dyktuj")
                else Icon(painterResource(R.drawable.ic_send), "Dodaj")
            }
        }
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) =
    OutlinedTextField(value, onChange, modifier, label = { Text(label, maxLines = 1) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

/** Dopytanie o produkt, którego aplikacja nie zna, albo o brakującą gramaturę. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionSheet(model: DiaryViewModel, q: Question) {
    var product by remember { mutableStateOf(q.product) }
    var grams by remember { mutableStateOf(q.grams?.one().orEmpty()) }
    var query by remember { mutableStateOf(q.spoken) }
    var remember by remember { mutableStateOf(true) }
    var manual by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf<List<Product>?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val g = grams.number()?.takeIf { it > 0 }

    ModalBottomSheet({ model.skip(q) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding()) {
            val chosen = product
            Text(
                when {
                    chosen != null -> chosen.name
                    q.spoken.isBlank() -> "Jaki to produkt?"
                    else -> "Nie znam: „${q.spoken}”"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(12.dp))
            NumberField(grams, { grams = it }, "Ile gramów?", Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))

            when {
                chosen != null -> {
                    Text("Na 100 g: ${chosen.per100.kcal.whole()} kcal · ${chosen.per100.line()}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (q.product == null && q.spoken.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(remember, { remember = it })
                        Text("Zapamiętaj dla „${q.spoken}”")
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton({ if (q.product == null) product = null else model.skip(q) }) { Text(if (q.product == null) "Zmień" else "Pomiń") }
                        Button({ g?.let { model.answer(q, chosen, it, remember) } }, enabled = g != null) { Text("Dodaj") }
                    }
                }
                manual -> ManualProduct(q.spoken, onCancel = { manual = false }) { product = it }
                else -> {
                    OutlinedTextField(query, { query = it; online = null; status = null }, Modifier.fillMaxWidth(),
                        label = { Text("Szukaj produktu") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({
                            status = "Szukam…"
                            scope.launch {
                                try {
                                    online = OpenFoodFacts.search(query)
                                    status = if (online!!.isEmpty()) "Nic nie znalazłem. Wpisz nazwę tak jak na opakowaniu, np. „skyr pitny”, a nie „skyru pitnego”." else null
                                } catch (_: IOException) {
                                    status = "Brak połączenia z Open Food Facts."
                                } catch (_: org.json.JSONException) {
                                    status = "Open Food Facts zwróciło nieczytelną odpowiedź."
                                }
                            }
                        }, enabled = query.isNotBlank() && status != "Szukam…") { Text("Szukaj w internecie") }
                        TextButton({ manual = true }) { Text("Wpisz z etykiety") }
                    }
                    status?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    val shown = online?.takeIf { it.isNotEmpty() } ?: remember(query) { model.suggestions(query) }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(shown) { p -> FoodRow(p.name, "Na 100 g: ${p.per100.line()}", "${p.per100.kcal.whole()} kcal") { product = p } }
                    }
                    TextButton({ model.skip(q) }, Modifier.align(Alignment.End)) { Text("Pomiń") }
                }
            }
        }
    }
}

@Composable
private fun ManualProduct(initialName: String, onCancel: () -> Unit, onDone: (Product) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    val v = remember { mutableStateListOf("", "", "", "") }
    Text("Wartości na 100 g", style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nazwa") }, singleLine = true)
    for (row in listOf(listOf(0 to "kcal", 1 to "Białko"), listOf(2 to "Tłuszcz", 3 to "Węglowodany")))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((i, l) in row) NumberField(v[i], { v[i] = it }, l, Modifier.weight(1f))
        }
    val n = v.map { it.number() }
    val valid = name.isNotBlank() && n[0]?.let { it in 0.0..900.0 } == true && n.drop(1).all { it != null && it in 0.0..100.0 }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextButton(onCancel) { Text("Wróć") }
        Button({ onDone(Product(name.trim(), emptyList(), Macros(n[0]!!, n[1]!!, n[2]!!, n[3]!!))) }, enabled = valid) { Text("Dalej") }
    }
}

@Composable
private fun EditDialog(entry: Entry, onSave: (Double) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var grams by remember { mutableStateOf(entry.grams.one()) }
    val g = grams.number()?.takeIf { it > 0 }
    AlertDialog(
        onDismiss,
        title = { Text(entry.name) },
        text = { NumberField(grams, { grams = it }, "Gramy") },
        confirmButton = { TextButton({ g?.let(onSave) }, enabled = g != null) { Text("Zapisz") } },
        dismissButton = { TextButton(onDelete) { Text("Usuń", color = MaterialTheme.colorScheme.error) } },
    )
}

/** Posiłek bez składników: wartości dotyczą całości, a nie 100 g. Puste makro = 0. */
@Composable
private fun DirectMealDialog(entry: Entry?, onSave: (String, Macros) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(entry?.name.orEmpty()) }
    val start = entry?.per100?.let { listOf(it.kcal, it.protein, it.fat, it.carbs) }
    var kcal by rememberSaveable { mutableStateOf(start?.get(0)?.one().orEmpty()) }
    var protein by rememberSaveable { mutableStateOf(start?.get(1)?.one().orEmpty()) }
    var fat by rememberSaveable { mutableStateOf(start?.get(2)?.one().orEmpty()) }
    var carbs by rememberSaveable { mutableStateOf(start?.get(3)?.one().orEmpty()) }
    fun macro(s: String) = if (s.isBlank()) 0.0 else s.number()?.takeIf { it >= 0 }
    val k = kcal.number()?.takeIf { it >= 0 }
    val (p, f, c) = listOf(macro(protein), macro(fat), macro(carbs))
    AlertDialog(
        onDismiss,
        title = { Text("Gotowy posiłek") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Podaj wartości całego posiłku.")
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nazwa") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(kcal, { kcal = it }, "kcal", Modifier.weight(1f))
                    NumberField(protein, { protein = it }, "Białko", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(fat, { fat = it }, "Tłuszcz", Modifier.weight(1f))
                    NumberField(carbs, { carbs = it }, "Węgle", Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(name.trim().ifEmpty { "Posiłek" }, Macros(k!!, p!!, f!!, c!!)) },
                enabled = k != null && p != null && f != null && c != null) { Text("Zapisz") }
        },
        dismissButton = {
            if (onDelete != null) TextButton(onDelete) { Text("Usuń", color = MaterialTheme.colorScheme.error) }
            else TextButton(onDismiss) { Text("Anuluj") }
        },
    )
}

@Composable
private fun ProductsDialog(model: DiaryViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismiss,
        title = { Text("Zapamiętane produkty") },
        text = {
            if (model.custom.isEmpty()) Text("Gdy wskażesz produkt, którego nie znam, zapamiętam go tutaj.")
            else LazyColumn {
                items(model.custom, key = { it.aliases.first() }) { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("„${p.aliases.first()}”")
                            Text("${p.name} · ${p.per100.kcal.whole()} kcal", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton({ model.forget(p) }) { Text("Zapomnij") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Zamknij") } },
    )
}
