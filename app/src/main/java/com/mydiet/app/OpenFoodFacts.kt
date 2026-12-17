package com.mydiet.app

import com.mydiet.app.core.Macros
import com.mydiet.app.core.Product
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Wyszukiwanie produktów markowych. Wysyłana jest wyłącznie wpisana nazwa produktu. */
object OpenFoodFacts {
    suspend fun search(query: String): List<Product> = withContext(Dispatchers.IO) {
        val url = "https://search.openfoodfacts.org/search?q=" + URLEncoder.encode(query, "UTF-8") +
            "&langs=pl,en&page_size=30&fields=product_name,product_name_pl,brands,nutriments"
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "MyDiet-Android/1.0")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            parse(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    private fun parse(json: String): List<Product> {
        val hits = JSONObject(json).optJSONArray("hits") ?: return emptyList()
        return (0 until hits.length()).mapNotNull { i ->
            val h = hits.getJSONObject(i)
            val n = h.optJSONObject("nutriments") ?: return@mapNotNull null
            fun num(key: String) = n.optDouble("${key}_100g").takeIf { it.isFinite() && it in 0.0..900.0 }
            val name = text(h, "product_name_pl") ?: text(h, "product_name") ?: return@mapNotNull null
            val brand = (h.optJSONArray("brands")?.optString(0) ?: text(h, "brands"))
                ?.substringAfter(":")?.takeIf { it.isNotBlank() && !name.contains(it, ignoreCase = true) }
            // Bez kompletu wartości produkt jest bezużyteczny, więc go pomijamy.
            Product(
                name = listOfNotNull(name, brand).joinToString(", "),
                aliases = emptyList(),
                per100 = Macros(
                    num("energy-kcal") ?: return@mapNotNull null,
                    num("proteins") ?: return@mapNotNull null,
                    num("fat") ?: return@mapNotNull null,
                    num("carbohydrates") ?: return@mapNotNull null,
                ),
            )
        }.distinct().take(15)
    }

    private fun text(o: JSONObject, key: String) =
        if (o.isNull(key)) null else o.optString(key).trim().takeIf { it.isNotEmpty() }
}
