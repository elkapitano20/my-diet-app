package com.mydiet.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.mydiet.app.core.Entry
import com.mydiet.app.core.Macros
import com.mydiet.app.core.Product
import com.mydiet.app.core.ProductCsv

/** Cały stan aplikacji, lokalnie w SQLite. Wpis trzyma kopię wartości, więc zmiana produktu nie zmienia historii. */
class Store private constructor(private val context: Context) : SQLiteOpenHelper(context, "mydiet.db", null, 4) {

    val builtIn: List<Product> by lazy {
        ProductCsv.parse(context.assets.open("products.csv").bufferedReader().use { it.readText() })
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entry(id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, name TEXT NOT NULL, " +
            "grams REAL NOT NULL, kcal REAL NOT NULL, protein REAL NOT NULL, fat REAL NOT NULL, carbs REAL NOT NULL, direct INTEGER NOT NULL DEFAULT 0, " +
            "at INTEGER)")
        db.execSQL("CREATE INDEX entry_date ON entry(date)")
        db.execSQL("CREATE TABLE product(alias TEXT PRIMARY KEY, name TEXT NOT NULL, kcal REAL NOT NULL, " +
            "protein REAL NOT NULL, fat REAL NOT NULL, carbs REAL NOT NULL, measures TEXT NOT NULL)")
        createGoals(db)
        createHealthQueue(db)
    }

    /** Wpisy do wysłania do Health Connect: dodane, zmienione albo usunięte od ostatniej wysyłki. */
    private fun createHealthQueue(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE health_pending(id INTEGER PRIMARY KEY, stamp INTEGER NOT NULL)")
    }

    private fun createGoals(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE goal_default(since TEXT PRIMARY KEY, kcal REAL NOT NULL)")
        db.execSQL("CREATE TABLE goal_day(date TEXT PRIMARY KEY, kcal REAL NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE entry ADD COLUMN direct INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 3) createGoals(db)
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE entry ADD COLUMN at INTEGER")
            createHealthQueue(db)
        }
    }

    fun entries(date: String): List<Entry> =
        readableDatabase.rawQuery("SELECT * FROM entry WHERE date = ? ORDER BY id", arrayOf(date)).map {
            entry()
        }

    fun entry(id: Long): Entry? =
        readableDatabase.rawQuery("SELECT * FROM entry WHERE id = ?", arrayOf("$id")).map { entry() }.firstOrNull()

    fun add(date: String, product: Product, grams: Double): Long =
        writableDatabase.insertOrThrow("entry", null, values(product.per100).apply {
            put("date", date); put("name", product.name); put("grams", grams); put("at", System.currentTimeMillis())
        }).also { queue(listOf(it)) }

    /** Gotowy posiłek: [total] to wartości całości. */
    fun addDirect(date: String, name: String, total: Macros): Long =
        writableDatabase.insertOrThrow("entry", null, values(total).apply {
            put("date", date); put("name", name); put("grams", 0.0); put("direct", 1); put("at", System.currentTimeMillis())
        }).also { queue(listOf(it)) }

    fun updateDirect(id: Long, name: String, total: Macros) {
        writableDatabase.update("entry", values(total).apply { put("name", name) }, "id = ?", arrayOf("$id"))
        queue(listOf(id))
    }

    fun setGrams(id: Long, grams: Double) {
        writableDatabase.update("entry", ContentValues().apply { put("grams", grams) }, "id = ?", arrayOf("$id"))
        queue(listOf(id))
    }

    fun delete(ids: List<Long>) {
        ids.forEach { writableDatabase.delete("entry", "id = ?", arrayOf("$it")) }
        queue(ids)
    }

    private val prefs = context.getSharedPreferences("health", Context.MODE_PRIVATE)

    /** Wysyłanie do Health Connect. Włączenie kolejkuje cały dziennik, wyłączenie czyści kolejkę. */
    var healthSync: Boolean
        get() = prefs.getBoolean("sync", false)
        set(on) {
            prefs.edit().putBoolean("sync", on).apply()
            if (on) writableDatabase.execSQL("INSERT OR REPLACE INTO health_pending(id, stamp) SELECT id, ? FROM entry",
                arrayOf(System.nanoTime()))
            else writableDatabase.delete("health_pending", null, null)
        }

    /** Zakolejkowane wpisy: id → znacznik zmiany. */
    fun healthPending(): Map<Long, Long> =
        readableDatabase.rawQuery("SELECT id, stamp FROM health_pending", null).map { long("id") to long("stamp") }.toMap()

    /** Zdejmuje z kolejki tylko wpisy, które od [sent] się nie zmieniły. */
    fun healthSent(sent: Map<Long, Long>) = sent.forEach { (id, stamp) ->
        writableDatabase.delete("health_pending", "id = ? AND stamp = ?", arrayOf("$id", "$stamp"))
    }

    private fun queue(ids: List<Long>) {
        if (!healthSync) return
        val stamp = System.nanoTime()
        ids.forEach {
            writableDatabase.insertWithOnConflict("health_pending", null,
                ContentValues().apply { put("id", it); put("stamp", stamp) }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun dayGoal(date: String): Double? = goal("SELECT kcal FROM goal_day WHERE date = ?", date)

    /** Cel domyślny obowiązujący danego dnia; dni sprzed ustawienia pierwszego celu dostają ten pierwszy. */
    fun defaultGoal(date: String): Double? =
        goal("SELECT kcal FROM goal_default WHERE since <= ? ORDER BY since DESC LIMIT 1", date)
            ?: goal("SELECT kcal FROM goal_default ORDER BY since LIMIT 1")

    fun setDefaultGoal(since: String, kcal: Double) = putGoal("goal_default", "since", since, kcal)
    fun setDayGoal(date: String, kcal: Double) = putGoal("goal_day", "date", date, kcal)
    fun clearDayGoal(date: String) { writableDatabase.delete("goal_day", "date = ?", arrayOf(date)) }

    private fun goal(sql: String, vararg args: String) = readableDatabase.rawQuery(sql, args).map { num("kcal") }.firstOrNull()
    private fun putGoal(table: String, key: String, date: String, kcal: Double) {
        writableDatabase.insertWithOnConflict(table, null, ContentValues().apply { put(key, date); put("kcal", kcal) },
            SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Produkty nauczone: alias to słowa, które padły przy dyktowaniu. */
    fun customProducts(): List<Product> =
        readableDatabase.rawQuery("SELECT * FROM product ORDER BY alias", null).map {
            Product(str("name"), listOf(str("alias")), macros(), str("measures").split("|").filter { it.isNotBlank() }
                .associate { it.substringBefore("=") to it.substringAfter("=").toDouble() })
        }

    fun remember(alias: String, product: Product) {
        writableDatabase.insertWithOnConflict("product", null, values(product.per100).apply {
            put("alias", alias.lowercase().trim()); put("name", product.name)
            put("measures", product.measures.entries.joinToString("|") { "${it.key}=${it.value}" })
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun forget(alias: String) { writableDatabase.delete("product", "alias = ?", arrayOf(alias)) }

    private fun values(m: Macros) = ContentValues().apply {
        put("kcal", m.kcal); put("protein", m.protein); put("fat", m.fat); put("carbs", m.carbs)
    }

    private fun Cursor.str(c: String) = getString(getColumnIndexOrThrow(c))
    private fun Cursor.num(c: String) = getDouble(getColumnIndexOrThrow(c))
    private fun Cursor.long(c: String) = getLong(getColumnIndexOrThrow(c))
    private fun Cursor.entry() = Entry(long("id"), str("date"), str("name"), num("grams"), macros(), long("direct") == 1L,
        getColumnIndexOrThrow("at").let { if (isNull(it)) null else getLong(it) })
    private fun Cursor.macros() = Macros(num("kcal"), num("protein"), num("fat"), num("carbs"))
    private fun <T> Cursor.map(f: Cursor.() -> T): List<T> = use { buildList { while (moveToNext()) add(f()) } }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }
}
