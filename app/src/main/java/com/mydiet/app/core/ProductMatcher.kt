package com.mydiet.app.core

private val STOP_WORDS = setOf("z", "ze", "w", "we", "na", "do", "od", "surowy", "surowa", "surowe", "surowego",
    "surowej", "surowych", "świeży", "świeża", "świeże", "świeżego", "świeżej", "świeżych")

private val ENDINGS = setOf("", "a", "u", "y", "i", "e", "ę", "ą", "o", "ów", "ow", "em", "om", "ami", "ach", "ia", "iu",
    "ie", "ię", "ią", "ego", "ej", "ych", "ich", "ym", "im", "iego", "iej", "ych", "mi")
private val K_ENDINGS = setOf("ek", "ka", "ki", "ke", "kę", "ką", "ko", "ku", "ków", "kow", "kiem", "kami", "kach", "kom", "ce")

fun words(text: String): List<String> =
    Regex("[\\p{L}\\p{N}]+(?:[.,]\\d+)?%?").findAll(text.lowercase().replace(Regex("\\s+(%|procent\\w*)"), "%"))
        .map { it.value.replace('.', ',') }.toList()

fun stripDiacritics(s: String): String = buildString {
    for (c in s) {
        val i = "ąćęłńóśźż".indexOf(c)
        append(if (i >= 0) "acelnoszz"[i] else c)
    }
}

/**
 * Dopasowuje odmienioną nazwę ("ryżu", "piersi z kurczaka") do produktu.
 * Zwraca produkt tylko wtedy, gdy zgadzają się WSZYSTKIE słowa i wynik jest jednoznaczny:
 * lepiej dopytać, niż po cichu policzyć kalorie innego produktu.
 */
object ProductMatcher {

    /** Produkty z [custom] (dodane przez użytkownika) mają pierwszeństwo przy remisie. */
    fun find(query: String, custom: List<Product>, builtIn: List<Product>): Product? {
        val q = content(query)
        if (q.isEmpty()) return null
        fun best(products: List<Product>): Pair<Product, Int>? {
            val scored = products.mapNotNull { p ->
                p.aliases.plus(p.name).mapNotNull { cost(q, content(it)) }.minOrNull()?.let { p to it }
            }
            val min = scored.minOfOrNull { it.second } ?: return null
            return scored.filter { it.second == min }.distinctBy { it.first.name }.singleOrNull()
        }
        val c = best(custom)
        val b = best(builtIn)
        return when {
            c == null -> b?.first
            b == null || c.second <= b.second -> c.first
            else -> b.first
        }
    }

    /** Podpowiedzi do ręcznego wyboru, od najbardziej podobnych. */
    fun suggest(query: String, products: List<Product>, limit: Int = 8): List<Product> {
        val q = content(query)
        if (q.isEmpty()) return emptyList()
        return products.mapNotNull { p ->
            val score = p.aliases.plus(p.name).maxOf { a ->
                val t = content(a)
                val hits = q.count { x -> t.any { wordCost(x, it) != null || (x.length >= 3 && stripDiacritics(it).startsWith(stripDiacritics(x))) } }
                if (hits == 0) 0.0 else hits - 0.1 * (t.size - hits)
            }
            if (score > 0) p to score else null
        }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    private fun content(s: String) = words(s).filter { it !in STOP_WORDS }

    private fun cost(query: List<String>, alias: List<String>): Int? {
        if (query.size != alias.size) return null
        val left = alias.toMutableList()
        var sum = 0
        for (w in query) {
            val (match, c) = left.mapNotNull { a -> wordCost(w, a)?.let { a to it } }.minByOrNull { it.second } ?: return null
            left.remove(match)
            sum += c
        }
        return sum
    }

    /** 0 = identyczne, 1 = inna forma gramatyczna, 2 = zgodne dopiero bez polskich znaków, null = różne. */
    internal fun wordCost(a: String, b: String): Int? = when {
        a == b -> 0
        sameStem(a, b) -> 1
        stripDiacritics(a).let { x -> stripDiacritics(b).let { y -> x == y || sameStem(x, y) } } -> 2
        else -> null
    }

    private fun sameStem(a: String, b: String): Boolean {
        if (a.any { it.isDigit() } || b.any { it.isDigit() }) return false
        val common = a.commonPrefixWith(b).length
        // Wspólny rdzeń może kończyć się wcześniej niż wspólny prefiks (np. płatk-i / płatk-ów).
        for (n in common downTo maxOf(3, common - 2)) {
            if (n > common) continue
            val x = a.substring(n)
            val y = b.substring(n)
            if (x in ENDINGS && y in ENDINGS) return true
            if (x in K_ENDINGS && y in K_ENDINGS) return true
        }
        return false
    }
}
