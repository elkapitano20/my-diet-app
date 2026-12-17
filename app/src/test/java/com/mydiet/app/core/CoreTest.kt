package com.mydiet.app.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CoreTest {
    private val products = ProductCsv.parse(File("src/main/assets/products.csv").readText())

    /** "Nazwa:gramy" dla rozpoznanych, "?tekst:gramy" dla wymagających dopytania. */
    private fun run(text: String, custom: List<Product> = emptyList()) = MealParser.parse(text).items.map {
        when (val r = resolve(it, custom, products)) {
            is Resolved.Ready -> "${r.product.name}:${r.grams.toInt()}"
            is Resolved.NeedsInput -> "?${r.spoken}:${r.grams?.toInt()}"
        }
    }

    private val rice = "Ryż biały (suchy)"
    private val chicken = "Pierś z kurczaka (surowa)"

    @Test fun typicalDictation() {
        val expected = listOf("$rice:200", "$chicken:150")
        for (t in listOf(
            "200 g ryżu 150 g kurczaka",
            "dodaj 200 gramów ryżu i 150 gramów piersi z kurczaka",
            "Dodaj w aplikacji My Diet 200g ryżu, 150g piersi z kurczaka",
            "ryż 200 g kurczak 150 g",
            "dwieście gramów ryżu sto pięćdziesiąt gramów kurczaka",
            "na obiad 200 g ryżu z 150 g surowego kurczaka",
            "200 g ryzu i 150 g piersi z kurczaka",
        )) assertEquals(t, expected, run(t))
    }

    @Test fun measuresAndPieces() {
        assertEquals(listOf("Jajko:110", "Oliwa z oliwek:10"), run("2 jajka i łyżka oliwy"))
        assertEquals(listOf("Jajko:165"), run("trzy jajka"))
        assertEquals(listOf("Banan:120", "Skyr naturalny:150"), run("banan i 150 g skyru"))
        assertEquals(listOf("Chleb pszenny:70", "Masło:5"), run("dwie kromki chleba i łyżeczka masła"))
        assertEquals(listOf("Ziemniaki (surowe):500"), run("pół kilo ziemniaków"))
        assertEquals(listOf("Banan:60"), run("pół banana"))
        assertEquals(listOf("Mleko 3,2%:250"), run("szklanka mleka 3,2 %"))
        assertEquals(listOf("Mleko 2%:200"), run("200 ml mleka 2%"))
        assertEquals(listOf("Serek wiejski:200"), run("opakowanie serka wiejskiego"))
    }

    @Test fun inflections() {
        val cases = mapOf(
            "płatków owsianych" to "Płatki owsiane", "kaszy gryczanej" to "Kasza gryczana (sucha)",
            "masła orzechowego" to "Masło orzechowe", "jogurtu naturalnego" to "Jogurt naturalny",
            "twarogu" to "Twaróg półtłusty", "łososia" to "Łosoś (surowy)", "mąki" to "Mąka pszenna",
            "sera żółtego" to "Ser żółty gouda", "orzechów włoskich" to "Orzechy włoskie", "marchewki" to "Marchew",
            "ogórka" to "Ogórek", "pomidorów" to "Pomidor", "borówek" to "Borówki", "truskawek" to "Truskawki",
            "makaronu" to "Makaron (suchy)", "mięsa mielonego" to "Mięso mielone wieprzowe (surowe)",
            "miodu" to "Miód", "cukru" to "Cukier", "szynki" to "Szynka (wędlina)", "maślanki" to "Maślanka",
            "gotowanego ryżu" to "Ryż biały (gotowany)", "oliwy z oliwek" to "Oliwa z oliwek",
            "pieczarek" to "Pieczarki", "jabłka" to "Jabłko", "wołowiny" to "Wołowina chuda (surowa)",
            "soczewicy" to "Soczewica czerwona (sucha)", "papryki" to "Papryka czerwona", "brokułów" to "Brokuł",
            "fety" to "Feta", "mozzarelli" to "Mozzarella", "dorsza" to "Dorsz (surowy)", "indyka" to "Pierś z indyka (surowa)",
            "migdałów" to "Migdały", "tuńczyka" to "Tuńczyk w sosie własnym (odsączony)", "cebuli" to "Cebula",
            "kaszy jaglanej" to "Kasza jaglana (sucha)", "bułki" to "Bułka kajzerka", "awokado" to "Awokado",
            "śmietany" to "Śmietana 18%", "cukinii" to "Cukinia", "sałaty" to "Sałata", "schabu" to "Schab (surowy)",
        )
        val wrong = cases.filter { (q, name) -> run("100 g $q") != listOf("$name:100") }.map { (q, _) -> q to run("100 g $q") }
        assertEquals(emptyList<Any>(), wrong)
    }

    @Test fun neverGuessesUnknownProducts() {
        assertEquals(listOf("?sernika:100"), run("100 g sernika"))
        assertEquals(listOf("?sera koziego:50"), run("50 g sera koziego"))
        assertEquals(listOf("?ryż:null"), run("ryż"))
        assertEquals(listOf("$rice:100", "?pierogów z mięsem:200"), run("100 g ryżu i 200 g pierogów z mięsem"))
    }

    @Test fun customProductWins() {
        val mine = Product("Skyr Piątnica", listOf("skyr"), Macros(66.0, 12.0, 0.0, 4.5))
        assertEquals(listOf("Skyr Piątnica:100"), run("100 g skyru", listOf(mine)))
    }

    @Test fun days() {
        assertEquals(1, MealParser.parse("wczoraj 100 g ryżu").daysAgo)
        assertNull(MealParser.parse("100 g ryżu").daysAgo)
        assertTrue(MealParser.parse("").items.isEmpty())
    }

    @Test fun directMeals() {
        val full = DirectMeal("Obiad", 650.0, 40.0, 20.0, 60.0, null)
        for (t in listOf(
            "obiad 650 kcal 40 g białka 20 g tłuszczu 60 g węglowodanów",
            "dodaj obiad 650 kcal, 40g białka, 20 tłuszczu i 60 węglowodanów",
            "obiad 650 kcal 40 bialka 20 tluszczu 60 weglowodanow",
            "Obiad 650 kcal białko 40 tłuszcz 20 węglowodany 60",
            "obiad białko 40 g, tłuszcz 20 g, węglowodany 60 g, 650 kalorii",
            "obiad sześćset pięćdziesiąt kalorii czterdzieści białka dwadzieścia tłuszczu sześćdziesiąt węgli",
        )) assertEquals(t, full, MealParser.parseDirect(t))
        assertEquals(DirectMeal("Kebab z frytkami", 900.0, null, null, null, 1), MealParser.parseDirect("wczoraj kebab z frytkami 900 kcal"))
        assertEquals("2 kanapki", MealParser.parseDirect("2 kanapki 500 kcal")?.name)
        assertEquals("Posiłek", MealParser.parseDirect("posiłek 500 kcal")?.name)
        // Składników z gramaturą nie wolno po cichu zgubić w nazwie.
        assertNull(MealParser.parseDirect("200 g ryżu i batonik 200 kcal"))
        assertFalse(MealParser.mentionsKcal("200 g ryżu i białko 2 sztuki"))
        val e = Entry(1, "", "Obiad", 0.0, Macros(650.0, 40.0, 20.0, 60.0), direct = true)
        assertEquals(650.0, e.total.kcal, 1e-9)
    }

    @Test fun energyShares() {
        assertEquals(listOf(25, 28, 47), Macros(0.0, 40.0, 20.0, 75.0).energyShares()) // 160 + 180 + 300
        assertEquals(listOf(100, 0, 0), Macros(0.0, 10.0, 0.0, 0.0).energyShares())
        assertEquals(100, Macros(0.0, 9.0, 4.0, 9.0).energyShares()!!.sum()) // trzy równe części
        assertNull(Macros.ZERO.energyShares())
    }

    @Test fun macrosScale() {
        val m = Macros(350.0, 7.0, 0.7, 78.0).forGrams(200.0) + Macros.ZERO
        assertEquals(700.0, m.kcal, 1e-9)
        assertEquals(156.0, m.carbs, 1e-9)
    }

    @Test fun databaseIsConsistent() {
        assertEquals(products.size, products.map { it.name }.toSet().size)
        val aliases = products.flatMap { p -> p.aliases.map { it to p.name } }
        assertEquals(emptyMap<String, Any>(), aliases.groupBy { it.first }.filter { it.value.size > 1 })
        // Każdy alias musi prowadzić do swojego produktu.
        assertEquals(emptyList<Any>(), aliases.filter { (a, n) -> ProductMatcher.find(a, emptyList(), products)?.name != n })
        // Błonnik ma kalorie, a nie jest w węglowodanach, więc kcal może być wyższe niż z B/T/W, ale nie dużo niższe.
        val off = products.filter { p -> listOf("Piwo", "Wino", "Kakao").none { p.name.startsWith(it) } }.filter { p ->
            val diff = p.per100.kcal - with(p.per100) { 4 * protein + 9 * fat + 4 * carbs }
            diff < -maxOf(15.0, p.per100.kcal * 0.12) || diff > maxOf(25.0, p.per100.kcal * 0.25)
        }
        assertEquals(emptyList<Any>(), off.map { it.name to it.per100 })
    }
}
