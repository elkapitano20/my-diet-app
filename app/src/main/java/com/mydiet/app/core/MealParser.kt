package com.mydiet.app.core

/** Jedna pozycja z wypowiedzi. [amount] == null oznacza, że ilość nie padła. */
data class SpokenItem(val name: String, val amount: Double?, val unit: String)

data class SpokenMeal(val items: List<SpokenItem>, /** 0 = dziś, 1 = wczoraj...; null = nie podano */ val daysAgo: Int?)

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
