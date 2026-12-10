package app.projectinsomnia

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    // ---- colours ----
    private val bg = Color.parseColor("#0C0B1C")
    private val card = Color.parseColor("#17153A")
    private val cream = Color.parseColor("#F4ECD2")
    private val dim = Color.parseColor("#A9A3C9")
    private val accent = Color.parseColor("#8F86FF")
    private val green = Color.parseColor("#5BE39B")

    private lateinit var store: Store
    private lateinit var prep: AudioPrep

    private var activeCat = Vocab.categories.first()

    private lateinit var targetRow: LinearLayout
    private lateinit var nativeRow: LinearLayout
    private lateinit var tabsRow: LinearLayout
    private lateinit var wordList: LinearLayout
    private lateinit var selectedLabel: TextView
    private lateinit var statusText: TextView
    private lateinit var startBtn: Button
    private lateinit var stopBtn: Button
    private lateinit var morningCard: LinearLayout
    private lateinit var morningLabel: TextView
    private lateinit var statsBox: LinearLayout
    private lateinit var modeRow: LinearLayout
    private lateinit var manualBox: LinearLayout
    private lateinit var modeHint: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        prep = AudioPrep(this)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        setContentView(buildUi())
        refreshAll()
    }

    override fun onResume() {
        super.onResume()
        refreshSession()
        refreshMorning()
        refreshStats()
    }

    override fun onDestroy() {
        prep.shutdown()
        super.onDestroy()
    }

    // ================= UI =================

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun rounded(color: Int, radius: Int = 18, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun text(s: CharSequence, size: Float = 15f, color: Int = cream, bold: Boolean = false) =
        TextView(this).apply {
            this.text = s; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun button(label: String, primary: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 15f
        setTextColor(if (primary) bg else cream)
        background = rounded(if (primary) cream else Color.TRANSPARENT, 14, if (primary) null else dim)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        setOnClickListener { onClick() }
    }

    private fun chip(label: String, active: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 14f
        setTextColor(if (active) bg else cream)
        background = rounded(if (active) accent else Color.TRANSPARENT, 20, if (active) null else dim)
        setPadding(dp(14), dp(8), dp(14), dp(8))
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun cardBox(title: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(card, 20)
        setPadding(dp(18), dp(16), dp(18), dp(18))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(14) }
        addView(text(title, 17f, cream, true).apply { setPadding(0, 0, 0, dp(10)) })
    }

    private fun numberField(value: Int, onChange: (Int) -> Unit) = EditText(this).apply {
        setText(value.toString()); inputType = InputType.TYPE_CLASS_NUMBER
        setTextColor(cream); textSize = 16f; gravity = Gravity.CENTER
        background = rounded(bg, 12, dim)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        layoutParams = LinearLayout.LayoutParams(dp(90), WRAP_CONTENT)
        setOnFocusChangeListener { _, has -> if (!has) onChange(this.text.toString().toIntOrNull() ?: value) }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }

        // header
        root.addView(text("🌙 " + getString(R.string.app_name), 26f, cream, true))
        root.addView(text(getString(R.string.tagline), 14f, dim).apply { setPadding(0, dp(4), 0, dp(18)) })

        // languages
        val langCard = cardBox(getString(R.string.languages))
        langCard.addView(text(getString(R.string.learn), 14f, dim))
        targetRow = LinearLayout(this).apply { setPadding(0, dp(6), 0, dp(12)) }
        langCard.addView(targetRow)
        langCard.addView(text(getString(R.string.my_language), 14f, dim))
        nativeRow = LinearLayout(this).apply { setPadding(0, dp(6), 0, 0) }
        langCard.addView(nativeRow)
        root.addView(langCard)

        // words
        val wordsCard = cardBox(getString(R.string.words))
        tabsRow = LinearLayout(this)
        wordsCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabsRow)
        })
        selectedLabel = text("", 14f, green).apply { setPadding(0, dp(12), 0, dp(4)) }
        wordsCard.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(selectedLabel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(text(getString(R.string.clear), 14f, accent).apply {
                setPadding(dp(8), dp(12), 0, dp(4))
                setOnClickListener { store.selected = emptySet(); refreshWords() }
            })
        })
        wordList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wordsCard.addView(wordList)
        root.addView(wordsCard)

        // night settings
        val setCard = cardBox(getString(R.string.night_settings))
        val volLabel = text(getString(R.string.volume, store.volume), 14f, dim)
        setCard.addView(volLabel)
        setCard.addView(SeekBar(this).apply {
            max = 100; progress = store.volume
            setPadding(dp(4), dp(10), dp(4), dp(14))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    store.volume = p.coerceAtLeast(1); volLabel.text = getString(R.string.volume, store.volume)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        modeRow = LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(8)) }
        setCard.addView(modeRow)
        modeHint = text("", 13f, dim).apply { setPadding(0, 0, 0, dp(6)) }
        setCard.addView(modeHint)
        manualBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        manualBox.addView(settingRow(getString(R.string.delay), numberField(store.delayMin) { store.delayMin = it.coerceIn(0, 240) }))
        manualBox.addView(settingRow(getString(R.string.duration), numberField(store.durationMin) { store.durationMin = it.coerceIn(5, 600) }))
        setCard.addView(manualBox)
        setCard.addView(text(getString(R.string.settings_hint), 12f, dim).apply { setPadding(0, dp(8), 0, 0) })
        root.addView(setCard)

        // session
        val sessCard = cardBox(getString(R.string.session))
        statusText = text("", 14f, cream).apply { setPadding(0, 0, 0, dp(12)) }
        sessCard.addView(statusText)
        startBtn = button(getString(R.string.start), true) { onStartPressed() }
        stopBtn = button(getString(R.string.stop)) { SleepService.stop(this); statusText.postDelayed({ refreshSession() }, 400) }
        sessCard.addView(startBtn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        sessCard.addView(stopBtn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        root.addView(sessCard)

        // morning check
        morningCard = cardBox("☀️ " + getString(R.string.morning_title))
        morningLabel = text("", 14f, dim)
        morningCard.addView(morningLabel)
        val answer = numberField(0) {}
        morningCard.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
            addView(answer)
            addView(button(getString(R.string.save), true) {
                val total = store.pendingCheckWords
                val n = (answer.text.toString().toIntOrNull() ?: 0).coerceIn(0, total)
                store.addResult(n, total)
                Toast.makeText(this@MainActivity, getString(R.string.saved), Toast.LENGTH_SHORT).show()
                refreshMorning(); refreshStats()
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(12) })
        })
        root.addView(morningCard)

        // stats
        val statsCard = cardBox("📊 " + getString(R.string.stats))
        statsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        statsCard.addView(statsBox)
        root.addView(statsCard)

        // manifesto
        val manifesto = cardBox("🛡 " + getString(R.string.manifesto_title))
        manifesto.addView(text(getString(R.string.manifesto), 14f, dim))
        root.addView(manifesto)
        root.addView(text("🔒 " + getString(R.string.badge), 13f, accent).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0)
        })

        return ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            addView(root)
        }
    }

    private fun settingRow(label: String, field: View) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6), 0, dp(6))
        addView(text(label, 14f, cream), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(field)
    }

    // ================= refresh =================

    private fun refreshMode() {
        modeRow.removeAllViews()
        modeRow.addView(chip("🧠 " + getString(R.string.smart_mode), store.smart) { store.smart = true; refreshMode() })
        modeRow.addView(chip("⏱ " + getString(R.string.manual_mode), !store.smart) { store.smart = false; refreshMode() })
        modeHint.text = getString(if (store.smart) R.string.smart_hint else R.string.manual_hint)
        manualBox.visibility = if (store.smart) View.GONE else View.VISIBLE
    }

    private fun refreshAll() {
        refreshMode(); refreshLangs(); refreshTabs(); refreshWords(); refreshSession(); refreshMorning(); refreshStats()
    }

    private fun langLabel(l: Lang) = l.flag + " " + getString(
        when (l) { Lang.EL -> R.string.lang_el; Lang.DE -> R.string.lang_de; Lang.EN -> R.string.lang_en }
    )

    private fun refreshLangs() {
        targetRow.removeAllViews(); nativeRow.removeAllViews()
        Lang.entries.forEach { l ->
            targetRow.addView(chip(langLabel(l), l == store.targetLang) {
                store.targetLang = l
                if (store.nativeLang == l) store.nativeLang = Lang.entries.first { it != l }
                refreshLangs(); refreshTabs(); refreshWords()
            })
            nativeRow.addView(chip(langLabel(l), l == store.nativeLang) {
                if (l != store.targetLang) { store.nativeLang = l; refreshLangs(); refreshTabs(); refreshWords() }
            })
        }
    }

    private fun refreshTabs() {
        tabsRow.removeAllViews()
        Vocab.categories.forEach { c ->
            val name = c.names[store.nativeLang] ?: c.id
            val count = if (c.locked) "🔒" else c.words.size.toString()
            tabsRow.addView(chip("${c.icon} $name ($count)", c == activeCat) {
                activeCat = c; refreshTabs(); refreshWords()
            })
        }
    }

    private fun refreshWords() {
        wordList.removeAllViews()
        val sel = store.selected
        selectedLabel.text = getString(R.string.selected_count, sel.size)
        if (activeCat.locked) {
            wordList.addView(text(getString(R.string.locked), 14f, dim).apply {
                gravity = Gravity.CENTER; setPadding(dp(8), dp(24), dp(8), dp(24))
            })
            return
        }
        val target = store.targetLang
        activeCat.words.forEachIndexed { i, w ->
            val key = Vocab.key(activeCat, i)
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(w.inLang(target), 17f, cream, true))
                addView(text(w.inLang(store.nativeLang), 13f, dim))
            }
            row.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            row.addView(text("▶", 18f, accent).apply {
                setPadding(dp(14), dp(6), dp(14), dp(6))
                setOnClickListener { prep.preview(target, w.inLang(target)) }
            })
            row.addView(CheckBox(this).apply {
                isChecked = key in sel
                buttonTintList = android.content.res.ColorStateList.valueOf(green)
                setOnCheckedChangeListener { _, checked ->
                    store.selected = if (checked) store.selected + key else store.selected - key
                    selectedLabel.text = getString(R.string.selected_count, store.selected.size)
                }
            })
            wordList.addView(row)
        }
    }

    private fun refreshSession(check: Boolean = true) {
        // if the phone closed the service (or the app was restarted), don't stay stuck on "running"
        if (check && store.running && !SleepService.isRunning) store.running = false
        val running = store.running
        startBtn.isEnabled = !running
        startBtn.alpha = if (running) 0.5f else 1f
        stopBtn.visibility = if (running) View.VISIBLE else View.GONE
        statusText.text = getString(if (running) R.string.status_running else R.string.status_ready)
    }

    private fun refreshMorning() {
        val n = store.pendingCheckWords
        morningCard.visibility = if (n > 0 && !store.running) View.VISIBLE else View.GONE
        morningLabel.text = getString(R.string.morning_question, n)
    }

    private fun refreshStats() {
        statsBox.removeAllViews()
        val h = store.history.takeLast(10).reversed()
        if (h.isEmpty()) {
            statsBox.addView(text(getString(R.string.no_stats), 14f, dim)); return
        }
        h.forEach { line ->
            val p = line.split("|")
            if (p.size == 3) {
                val pct = if ((p[2].toIntOrNull() ?: 0) > 0) (100 * (p[1].toInt()) / p[2].toInt()) else 0
                statsBox.addView(text("${p[0]}   ${p[1]}/${p[2]}   ($pct%)", 14f, cream).apply { setPadding(0, dp(3), 0, dp(3)) })
            }
        }
    }

    // ================= start =================

    private fun onStartPressed() {
        currentFocus?.clearFocus()
        val keys = store.selected.toList().filter { Vocab.word(it) != null }
        if (keys.isEmpty()) {
            Toast.makeText(this, getString(R.string.pick_words), Toast.LENGTH_LONG).show(); return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val lang = store.targetLang
        startBtn.isEnabled = false
        statusText.text = getString(R.string.checking_voice)
        prep.checkVoice(lang) { state ->
            when (state) {
                AudioPrep.VoiceState.READY -> prepareAndStart(lang, keys)
                AudioPrep.VoiceState.MISSING_DATA -> askInstallVoice()
                else -> {
                    refreshSession()
                    AlertDialog.Builder(this).setMessage(getString(R.string.voice_unsupported)).setPositiveButton("OK", null).show()
                }
            }
        }
    }

    private fun askInstallVoice() {
        refreshSession()
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.voice_missing))
            .setPositiveButton(getString(R.string.open_settings)) { _, _ ->
                runCatching { startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private fun prepareAndStart(lang: Lang, keys: List<String>) {
        prep.prepare(lang, keys,
            progress = { done, total -> statusText.text = getString(R.string.preparing, done, total) },
            finished = { failed ->
                val files = prep.files(lang, keys).map { it.absolutePath }
                if (files.isEmpty()) {
                    refreshSession()
                    Toast.makeText(this, getString(R.string.prep_failed), Toast.LENGTH_LONG).show()
                    return@prepare
                }
                if (failed > 0) Toast.makeText(this, getString(R.string.prep_partial, failed), Toast.LENGTH_LONG).show()
                SleepService.start(this, files, store.delayMin, store.durationMin, store.volume, files.size, store.smart)
                store.running = true
                refreshSession(check = false)
                refreshMorning()
            })
    }
}
