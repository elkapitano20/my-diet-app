package com.mydiet.app.core

/** Jedna pozycja z wypowiedzi. [amount] == null oznacza, że ilość nie padła. */
data class SpokenItem(val name: String, val amount: Double?, val unit: String)

data class SpokenMeal(val items: List<SpokenItem>, /** 0 = dziś, 1 = wczoraj...; null = nie podano */ val daysAgo: Int?)

/** Posiłek podany od razu z wartościami; null = makroskładnik nie padł. */
data class DirectMeal(val name: String, val kcal: Double, val protein: Double?, val fat: Double?, val carbs: Double?, val daysAgo: Int?)

/** Zamienia tekst typu "dodaj 200 g ryżu i 150 gramów piersi z kurczaka" na listę pozycji. */
object MealParser {
    const val GRAM = "g"
    const val PIECE = "szt"

    private val UNITS: Map<String, Pair<String, Double>> = buildMap {
        fun unit(unit: String, factor: Double, vararg forms: String) = forms.forEach { put(it, unit to factor) }
        unit(GRAM, 1.0, "g", "gr", "gram", "gramy", "gramów", "gramow", "grama", "ml", "mililitr", "mililitry", "mililitrów", "mililitrow")
        unit(GRAM, 10.0, "dag", "deka", "dkg", "dekagram", "dekagramy", "dekagramów")
        unit(GRAM, 1000.0, "kg", "kilo", "kilogram", "kilograma", "kilogramy", "kilogramów", "l", "litr", "litra", "litry", "litrów")
        unit(PIECE, 1.0, "szt", "sztuka", "sztuki", "sztuk", "sztukę")
        unit("łyżka", 1.0, "łyżka", "łyżki", "łyżek", "łyżkę", "lyzka", "lyzki", "lyzek")
        unit("łyżeczka", 1.0, "łyżeczka", "łyżeczki", "łyżeczek", "łyżeczkę", "lyzeczka", "lyzeczki", "lyzeczek")
        unit("szklanka", 1.0, "szklanka", "szklanki", "szklanek", "szklankę")
        unit("kromka", 1.0, "kromka", "kromki", "kromek", "kromkę")
        unit("plaster", 1.0, "plaster", "plastry", "plastrów", "plastra", "plasterek", "plasterki", "plasterków")
        unit("garść", 1.0, "garść", "garści", "garsc", "garsci")
        unit("puszka", 1.0, "puszka", "puszki", "puszek", "puszkę")
        unit("butelka", 1.0, "butelka", "butelki", "butelek", "butelkę")
        unit("torebka", 1.0, "torebka", "torebki", "torebek", "torebkę")
        unit("opakowanie", 1.0, "opakowanie", "opakowania", "opakowań")
        unit("kostka", 1.0, "kostka", "kostki", "kostek", "kostkę")
        unit("tabliczka", 1.0, "tabliczka", "tabliczki", "tabliczek", "tabliczkę")
        unit("kulka", 1.0, "kulka", "kulki", "kulek", "kulkę")
        unit("gałka", 1.0, "gałka", "gałki", "gałek", "gałkę")
        unit("ząbek", 1.0, "ząbek", "ząbki", "ząbków")
        unit("liść", 1.0, "liść", "liście", "liści")
        unit("kawałek", 1.0, "kawałek", "kawałki", "kawałków")
        unit("miarka", 1.0, "miarka", "miarki", "miarek", "miarkę")
        unit("porcja", 1.0, "porcja", "porcje", "porcji", "porcję")
        unit("kieliszek", 1.0, "kieliszek", "kieliszki", "kieliszków")
        unit("filiżanka", 1.0, "filiżanka", "filiżanki", "filiżanek", "filiżankę")
    }

    private val NUMBERS: Map<String, Double> = buildMap {
        fun n(v: Number, vararg w: String) = w.forEach { put(it, v.toDouble()) }
        n(0.5, "pół"); n(1.5, "półtora", "półtorej"); n(0.25, "ćwierć")
        n(1, "jeden", "jedna", "jedno", "jedną"); n(2, "dwa", "dwie"); n(3, "trzy"); n(4, "cztery"); n(5, "pięć")
        n(6, "sześć"); n(7, "siedem"); n(8, "osiem"); n(9, "dziewięć"); n(10, "dziesięć"); n(11, "jedenaście")
        n(12, "dwanaście"); n(13, "trzynaście"); n(14, "czternaście"); n(15, "piętnaście"); n(16, "szesnaście")
        n(17, "siedemnaście"); n(18, "osiemnaście"); n(19, "dziewiętnaście"); n(20, "dwadzieścia")
        n(30, "trzydzieści"); n(40, "czterdzieści"); n(50, "pięćdziesiąt"); n(60, "sześćdziesiąt")
        n(70, "siedemdziesiąt"); n(80, "osiemdziesiąt"); n(90, "dziewięćdziesiąt"); n(100, "sto")
        n(200, "dwieście"); n(300, "trzysta"); n(400, "czterysta"); n(500, "pięćset"); n(600, "sześćset")
        n(700, "siedemset"); n(800, "osiemset"); n(900, "dziewięćset"); n(1000, "tysiąc")
    }

    private val DAYS = mapOf("dziś" to 0, "dzisiaj" to 0, "wczoraj" to 1, "przedwczoraj" to 2)
    private val FILLERS = setOf("dodaj", "dopisz", "zapisz", "zjadłem", "zjadłam", "jadłem", "jadłam", "wypiłem", "wypiłam",
        "posiłek", "proszę", "śniadanie", "śniadania", "obiad", "obiadu", "kolację", "kolacja", "kolacji", "lunch")
    private val EDGE_WORDS = setOf("z", "ze", "i", "oraz", "na", "do", "w", "a", "po", "około", "jakieś")

    private data class Quantity(val amount: Double, val unit: String)

    fun parse(text: String): SpokenMeal {
        val clean = text.lowercase()
            .replace(Regex("(aplikacji|apce|apki)?\\s*\\bmy diet\\b"), " ")
            .replace(Regex("\\s+(%|procent\\w*)"), "%")
            .replace(Regex("(\\d)(?=\\p{L})"), "$1 ") // "200g" -> "200 g"
        var daysAgo: Int? = null
        val items = clean.split(Regex("(?<!\\d),|,(?!\\d)|;|\\n|\\s(?:i|oraz|plus|a także)\\s")).flatMap { chunk ->
            val tokens = words(chunk).filter { w ->
                DAYS[w]?.let { daysAgo = it }
                w !in DAYS && w !in FILLERS
            }
            parseChunk(tokens)
        }
        return SpokenMeal(items, daysAgo)
    }

    private val KCAL = Regex("kcal|kalori\\p{L}*|kilokalori\\p{L}*")
    private val MACROS = listOf(Regex("bialk(o|a|iem)"), Regex("tluszcz\\p{L}*"), Regex("weglowodan\\p{L}*|wegl(e|i|ami)")) // bez polskich znaków
    private val ACTIONS = setOf("dodaj", "dopisz", "zapisz", "zjadłem", "zjadłam", "jadłem", "jadłam", "wypiłem", "wypiłam", "proszę", "na")

    fun mentionsKcal(text: String) = words(text.lowercase().replace(Regex("(\\d)(?=\\p{L})"), "$1 ")).any(KCAL::matches)

    /**
     * "obiad 650 kcal 40 g białka 20 g tłuszczu 60 g węglowodanów", także w szyku "białko 40, tłuszcz 20".
     * Zwraca null, gdy kcal nie padły dokładnie raz albo w tekście są też składniki z gramaturą.
     */
    fun parseDirect(text: String): DirectMeal? {
        var daysAgo: Int? = null
        val tokens = words(
            text.lowercase().replace(Regex("(w\\s+)?(aplikacji|apce|apki)?\\s*\\bmy diet\\b"), " ")
                .replace(Regex("(\\d)(?=\\p{L})"), "$1 "),
        ).filter { w -> DAYS[w]?.let { daysAgo = it }; w !in DAYS && w !in ACTIONS }

        // Elementy: liczba (z opcjonalnymi gramami) albo słowo.
        val parts = mutableListOf<Any>()
        var i = 0
        while (i < tokens.size) {
            val isNumber = tokens[i][0].isDigit() || tokens[i] in NUMBERS
            val (q, next) = if (isNumber) quantityAt(tokens, i) else null to i
            if (q != null) { parts += q; i = next } else { parts += tokens[i]; i++ }
        }
        val at = parts.indices.filter { (parts[it] as? String)?.let(KCAL::matches) == true }.singleOrNull() ?: return null
        val kcal = (parts.getOrNull(at - 1) as? Quantity)?.amount ?: return null
        parts.subList(at - 1, at + 1).clear()

        fun macroAt(i: Int) = (parts[i] as? String)?.let { w -> MACROS.indexOfFirst { it.matches(stripDiacritics(w)) } } ?: -1
        val first = parts.indices.firstOrNull { macroAt(it) >= 0 }
        val step = if (first != null && parts.getOrNull(first - 1) is Quantity) -1 else 1
        val values = arrayOfNulls<Double>(3)
        val used = mutableSetOf<Int>()
        for (p in parts.indices) {
            val m = macroAt(p)
            val q = if (m >= 0) parts.getOrNull(p + step) as? Quantity else null
            if (q != null && values[m] == null) { values[m] = q.amount; used += p; used += p + step }
        }
        val rest = parts.filterIndexed { n, _ -> n !in used }
        if (rest.any { it is Quantity && (it.unit == GRAM || it.unit != PIECE) }) return null
        val name = rest.map { if (it is Quantity) it.amount.toString().removeSuffix(".0") else it.toString() }
            .dropWhile { it in EDGE_WORDS }.dropLastWhile { it in EDGE_WORDS }.joinToString(" ")
        return DirectMeal(name.ifEmpty { "posiłek" }.replaceFirstChar { it.uppercase() }, kcal, values[0], values[1], values[2], daysAgo)
    }

    private fun parseChunk(all: List<String>): List<SpokenItem> {
        val tokens = all.dropWhile { it in EDGE_WORDS }
        val parts = mutableListOf<Any>() // na przemian: Quantity albo nazwa (String)
        val name = mutableListOf<String>()
        fun flush() {
            val n = name.dropWhile { it in EDGE_WORDS }.dropLastWhile { it in EDGE_WORDS }.joinToString(" ")
            if (n.isNotEmpty()) parts += n
            name.clear()
        }
        var i = 0
        while (i < tokens.size) {
            val (quantity, next) = quantityAt(tokens, i)
            if (quantity != null) { flush(); parts += quantity; i = next } else { name += tokens[i]; i++ }
        }
        flush()

        val out = mutableListOf<SpokenItem>()
        val quantityFirst = parts.firstOrNull() is Quantity
        var pendingName: String? = null
        var pendingQuantity: Quantity? = null
        for (p in parts) when (p) {
            is Quantity -> when {
                quantityFirst -> {
                    pendingQuantity?.let { out += SpokenItem("", it.amount, it.unit) }
                    pendingQuantity = p
                }
                else -> { out += SpokenItem(pendingName.orEmpty(), p.amount, p.unit); pendingName = null }
            }
            is String -> when {
                quantityFirst -> { out += SpokenItem(p, pendingQuantity?.amount, pendingQuantity?.unit ?: PIECE); pendingQuantity = null }
                else -> pendingName = p
            }
        }
        pendingName?.let { out += SpokenItem(it, null, PIECE) }
        pendingQuantity?.let { out += SpokenItem("", it.amount, it.unit) }
        return out
    }

    private fun quantityAt(t: List<String>, start: Int): Pair<Quantity?, Int> {
        var i = start
        var amount: Double? = t[i].takeIf { it[0].isDigit() }?.replace(',', '.')?.toDoubleOrNull()
        if (amount != null) i++ else {
            var last = Double.MAX_VALUE
            while (i < t.size) {
                val v = NUMBERS[t[i]] ?: break
                if (v >= last) break // "dwa trzy" to nie jest jedna liczba
                amount = (amount ?: 0.0) + v
                last = v
                i++
            }
        }
        val unit = t.getOrNull(i)?.let { UNITS[it] }
        if (amount == null) {
            // "łyżka oliwy", "kilo ziemniaków" = jedna; samo "g" to nie ilość
            if (unit == null || unit == GRAM to 1.0) return null to start
            return Quantity(unit.second, unit.first) to i + 1
        }
        if (unit != null) return Quantity(amount * unit.second, unit.first) to i + 1
        // "200 ryżu" = gramy, "2 jajka" = sztuki
        return Quantity(amount, if (amount >= 20) GRAM else PIECE) to i
    }
}

/** Wynik dopasowania pozycji: albo gotowa do zapisu, albo wymaga dopytania. */
sealed interface Resolved {
    data class Ready(val product: Product, val grams: Double) : Resolved
    /** [product] == null: nieznany produkt; [grams] == null: nie wiadomo, ile. */
    data class NeedsInput(val spoken: String, val product: Product?, val grams: Double?) : Resolved
}

fun resolve(item: SpokenItem, custom: List<Product>, builtIn: List<Product>): Resolved {
    val product = ProductMatcher.find(item.name, custom, builtIn)
    val grams = when (item.unit) {
        MealParser.GRAM -> item.amount
        else -> product?.measures?.get(item.unit)?.times(item.amount ?: 1.0)
    }
    return if (product != null && grams != null && grams > 0) Resolved.Ready(product, grams)
    else Resolved.NeedsInput(item.name, product, grams)
}
