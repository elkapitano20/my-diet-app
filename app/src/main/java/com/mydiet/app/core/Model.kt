package com.mydiet.app.core

/** Wartości odżywcze; w [Product] zawsze na 100 g. */
data class Macros(val kcal: Double, val protein: Double, val fat: Double, val carbs: Double) {
    operator fun plus(o: Macros) = Macros(kcal + o.kcal, protein + o.protein, fat + o.fat, carbs + o.carbs)
    fun forGrams(grams: Double) = (grams / 100).let { Macros(kcal * it, protein * it, fat * it, carbs * it) }

    companion object { val ZERO = Macros(0.0, 0.0, 0.0, 0.0) }
}

data class Product(
    val name: String,
    val aliases: List<String>,
    val per100: Macros,
    /** Ile gramów waży dana miara, np. szt=55, łyżka=10. */
    val measures: Map<String, Double> = emptyMap(),
)

data class Entry(
    val id: Long, val date: String, val name: String, val grams: Double, val per100: Macros,
    /** Gotowy posiłek bez składników: [per100] to wartości całości, a gramatura jest nieznana. */
    val direct: Boolean = false,
) {
    val total get() = if (direct) per100 else per100.forGrams(grams)
}

object ProductCsv {
    fun parse(text: String): List<Product> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line ->
            val c = line.split(";")
            require(c.size == 8) { "Zły wiersz: $line" }
            Product(
                name = c[0],
                aliases = c[1].split("|"),
                per100 = Macros(c[2].toDouble(), c[3].toDouble(), c[4].toDouble(), c[5].toDouble()),
                measures = c[6].split("|").filter { it.isNotBlank() }
                    .associate { m -> m.substringBefore("=") to m.substringAfter("=").toDouble() },
            )
        }.toList()
}
