package app.projectinsomnia

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything the app remembers. Stored only on this phone. */
class Store(context: Context) {
    private val p: SharedPreferences =
        context.getSharedPreferences("insomnia", Context.MODE_PRIVATE)

    var targetLang: Lang
        get() = Lang.of(p.getString("target", Lang.DE.code))
        set(v) = p.edit().putString("target", v.code).apply()

    var nativeLang: Lang
        get() = Lang.of(p.getString("native", Lang.EL.code))
        set(v) = p.edit().putString("native", v.code).apply()

    var selected: Set<String>
        get() = p.getStringSet("selected", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("selected", v.toSet()).apply()

    var volume: Int
        get() = p.getInt("volume", 30)
        set(v) = p.edit().putInt("volume", v).apply()

    /** Smart mode: deep-sleep windows + stillness detection. */
    var smart: Boolean
        get() = p.getBoolean("smart", true)
        set(v) = p.edit().putBoolean("smart", v).apply()

    var delayMin: Int
        get() = p.getInt("delay", 30)
        set(v) = p.edit().putInt("delay", v).apply()

    var durationMin: Int
        get() = p.getInt("duration", 180)
        set(v) = p.edit().putInt("duration", v).apply()

    /** Number of words used in the last finished session, waiting for the morning check. */
    var pendingCheckWords: Int
        get() = p.getInt("pending", 0)
        set(v) = p.edit().putInt("pending", v).apply()

    var running: Boolean
        get() = p.getBoolean("running", false)
        set(v) = p.edit().putBoolean("running", v).apply()

    /** History lines: "2026-12-10|7|10" = date | remembered | total. */
    val history: List<String>
        get() = p.getString("history", "")!!.split(";").filter { it.isNotBlank() }

    fun addResult(remembered: Int, total: Int) {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        val list = (history + "$date|$remembered|$total").takeLast(60)
        p.edit().putString("history", list.joinToString(";")).putInt("pending", 0).apply()
    }
}
