package com.abezb.thirukuraldaily.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.abezb.thirukuraldaily.data.model.KuralModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The single source of truth for all Kural data.
 * Handles DB provisioning, querying, and daily-cycle logic.
 * All public functions are suspend functions — safe to call from any coroutine.
 */
class KuralRepository(private val context: Context) {

    private val dbName = "thirukural.db"
    private val dbAssetVersion = 4

    // ── Database helpers ──────────────────────────────────────────────────────

    private fun provisionDatabase(): SQLiteDatabase {
        val dbFile = context.getDatabasePath(dbName)
        val prefs = context.getSharedPreferences("kural_db_meta", Context.MODE_PRIVATE)
        val installedVersion = prefs.getInt("db_asset_version", 0)
        if (!dbFile.exists() || installedVersion < dbAssetVersion) {
            dbFile.parentFile?.mkdirs()
            context.assets.open(dbName).use { input ->
                FileOutputStream(dbFile).use { output ->
                    input.copyTo(output)
                }
            }
            prefs.edit().putInt("db_asset_version", dbAssetVersion).apply()
        }
        return SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /** Returns the Kural whose ID matches today in the rotation cycle. */
    suspend fun getTodayKural(): KuralModel? = withContext(Dispatchers.IO) {
        getKuralById(getTodayKuralId())
    }

    /** Returns a randomly selected Kural (ID 1–1330). */
    suspend fun getRandomKural(): KuralModel? = withContext(Dispatchers.IO) {
        getKuralById((1..1330).random())
    }

    /** Returns the Kural with the given ID, or null if not found. */
    suspend fun getKuralById(id: Int): KuralModel? = withContext(Dispatchers.IO) {
        fetchKuralByIdSync(id)
    }

    /** Returns all 1,330 Kurals ordered by ID (for the Browse All Kurals screen). */
    suspend fun getAllKurals(): List<KuralModel> = withContext(Dispatchers.IO) {
        val list = mutableListOf<KuralModel>()
        val db = provisionDatabase()
        db.rawQuery("SELECT * FROM kurals GROUP BY ID ORDER BY ID ASC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToKuralModel(cursor))
            }
        }
        db.close()
        list
    }

    /** Blocking variant — for use in widget update where a coroutine scope is provided. */
    fun getKuralByIdSync(id: Int): KuralModel? = fetchKuralByIdSync(id)

    // ── Private helpers ───────────────────────────────────────────────────────

    private fun cleanText(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace("\u200c", "")
            .replace("\u200b", "")
            .replace("\u200d", "")
            .replace("\u2018", "'")
            .replace("\u2019", "'")
            .trim()
    }

    private fun cursorToKuralModel(cursor: android.database.Cursor): KuralModel {
        val rawKural = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Kural")))
        val lines = rawKural.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        return KuralModel(
            id = cursor.getInt(cursor.getColumnIndexOrThrow("ID")),
            paal = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Paal"))),
            iyal = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Iyal"))),
            adhigaram = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Adhigaram"))),
            adhigaramId = cursor.getInt(cursor.getColumnIndexOrThrow("Adhigaram_ID")),
            kuralLine1 = if (lines.isNotEmpty()) lines[0] else "",
            kuralLine2 = if (lines.size > 1) lines[1] else "",
            transliteration = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Transliteration"))),
            vilakam = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Vilakam"))),
            couplet = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Couplet"))),
            chapter = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Chapter"))),
            section = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Section"))),
            athigaram = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Athigaram"))),
            kalaingarUrai = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Kalaingar_Urai"))),
            parimezhalagarUrai = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Parimezhalagar_Urai"))),
            mVaradharajanar = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("M_Varadharajanar"))),
            solomonPappaiya = cleanText(cursor.getString(cursor.getColumnIndexOrThrow("Solomon_Pappaiya")))
        )
    }

    private fun getTodayKuralId(): Int {
        val jsonStr = context.assets.open("kural_cycle.json").bufferedReader().use { it.readText() }
        val json = JSONObject(jsonStr)
        val epochDate = LocalDate.parse(json.getString("epoch_date"))
        val cycleLength = json.getInt("cycle_length")
        val orderArray = json.getJSONArray("order")
        val daysSinceEpoch = ChronoUnit.DAYS.between(epochDate, LocalDate.now()).toInt()
        val dayIndex = ((daysSinceEpoch % cycleLength) + cycleLength) % cycleLength
        return orderArray.getInt(dayIndex)
    }

    private fun fetchKuralByIdSync(id: Int): KuralModel? {
        var kuralModel: KuralModel? = null
        val db = provisionDatabase()
        db.rawQuery("SELECT * FROM kurals WHERE ID = ? LIMIT 1", arrayOf(id.toString())).use { cursor ->
            if (cursor.moveToFirst()) {
                kuralModel = cursorToKuralModel(cursor)
            }
        }
        db.close()
        return kuralModel
    }
}
