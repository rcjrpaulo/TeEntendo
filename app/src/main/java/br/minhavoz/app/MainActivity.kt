package br.minhavoz.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.ActivityManager
import android.app.NotificationManager
import android.provider.Settings
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {

    private lateinit var store: CardStore
    private lateinit var buttonCards: MutableList<Card>
    private lateinit var phraseCards: MutableList<Card>
    /** 0 = Botões, 1 = Frases */
    private var tab = 0
    private val cards: MutableList<Card> get() = if (tab == 0) buttonCards else phraseCards
    private val sentence = mutableListOf<Card>()
    private lateinit var tabButtons: List<TextView>
    private lateinit var sentenceRow: LinearLayout
    private lateinit var sentenceChips: LinearLayout
    private lateinit var sentenceScroll: HorizontalScrollView
    private lateinit var grid: GridView
    private lateinit var adapter: CardAdapter
    private lateinit var topBar: LinearLayout
    private lateinit var spokenView: TextView
    private lateinit var lockButton: TextView
    private lateinit var focusButton: TextView
    private lateinit var pinButton: TextView

    private val notificationManager by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val settings by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private var savedFilter: Int? = null
    private var savedPolicy: NotificationManager.Policy? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var player: MediaPlayer? = null

    private var editMode = false
    private var cardHeight = 0
    private var currentEditor: Editor? = null
    private val handler = Handler(Looper.getMainLooper())
    private val bitmapCache = HashMap<String, Bitmap>()

    private val bgColor = Color.parseColor("#FFF8E7")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        store = CardStore(this)
        buttonCards = store.load(CardStore.KEY_BUTTONS)
        phraseCards = store.load(CardStore.KEY_PHRASES)
        tab = settings.getInt("tab", 0)
        buildUi()
        initTts()
    }

    // ---------------------------------------------------------------- UI

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(6), dp(8), dp(6))
            background = rounded(Color.WHITE, dp(20).toFloat(), Color.parseColor("#E0D6C0"))
        }
        spokenView = TextView(this).apply {
            textSize = 40f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#3E2723"))
            maxLines = 1
            text = ""
        }
        topBar.addView(spokenView, LinearLayout.LayoutParams(0, dp(84), 1f).apply { gravity = Gravity.CENTER_VERTICAL })
        spokenView.gravity = Gravity.CENTER_VERTICAL

        lockButton = TextView(this).apply {
            textSize = 30f
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
        }
        focusButton = TextView(this).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            visibility = View.GONE
            setOnClickListener { toggleFocus() }
        }
        pinButton = TextView(this).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            visibility = View.GONE
            setOnClickListener { togglePin() }
        }
        topBar.addView(pinButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(76)).apply { marginEnd = dp(12) })
        topBar.addView(focusButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(76)).apply { marginEnd = dp(12) })
        topBar.addView(lockButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(76)))
        setupLockButton()

        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Abas
        val tabsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabButtons = listOf("💬  Botões", "🧩  Frases").mapIndexed { i, title ->
            TextView(this).apply {
                text = title
                textSize = 24f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { selectTab(i) }
            }.also {
                tabsRow.addView(it, LinearLayout.LayoutParams(0, dp(64), 1f).apply {
                    if (i == 0) marginEnd = dp(8) else marginStart = dp(8)
                })
            }
        }
        root.addView(tabsRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        // Faixa da frase (só na aba Frases)
        sentenceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(8), dp(8))
            background = rounded(Color.WHITE, dp(20).toFloat(), Color.parseColor("#9575CD"), dp(3))
        }
        sentenceChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        sentenceScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(sentenceChips)
            setOnClickListener { speakSentence() }
        }
        sentenceChips.setOnClickListener { speakSentence() }
        sentenceRow.addView(sentenceScroll, LinearLayout.LayoutParams(0, dp(96), 1f))
        sentenceRow.addView(actionButton("▶ Falar", "#2E7D32") { speakSentence() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(88)).apply { marginStart = dp(8) })
        sentenceRow.addView(actionButton("⌫", "#EF6C00") { removeLastWord() }, LinearLayout.LayoutParams(dp(96), dp(88)).apply { marginStart = dp(8) })
        sentenceRow.addView(actionButton("🗑", "#C62828") { clearSentence() }, LinearLayout.LayoutParams(dp(96), dp(88)).apply { marginStart = dp(8) })
        root.addView(sentenceRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        grid = GridView(this).apply {
            horizontalSpacing = dp(16)
            verticalSpacing = dp(16)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        adapter = CardAdapter()
        grid.adapter = adapter
        grid.setOnItemClickListener { _, view, position, _ -> onCardTap(view, position) }
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(16) })

        grid.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) grid.post { relayoutGrid() }
        }

        setContentView(root)
        refreshTopBar()
        refreshTabs()
        refreshSentence()
    }

    private fun selectTab(i: Int) {
        if (i == tab) return
        tab = i
        settings.edit().putInt("tab", i).apply()
        stopSound()
        refreshTabs()
        relayoutGrid()
        grid.setSelection(0)
    }

    private fun refreshTabs() {
        tabButtons.forEachIndexed { i, b ->
            val selected = i == tab
            b.setTextColor(if (selected) Color.WHITE else Color.parseColor("#5D4037"))
            b.background = rounded(
                if (selected) Color.parseColor(if (i == 0) "#FB8C00" else "#7E57C2") else Color.parseColor("#F3E9D2"),
                dp(18).toFloat(),
            )
        }
        sentenceRow.visibility = if (tab == 1) View.VISIBLE else View.GONE
        if (editMode) refreshTopBar()
    }

    private fun saveCards() = store.save(cards, if (tab == 0) CardStore.KEY_BUTTONS else CardStore.KEY_PHRASES)

    // ---------------------------------------------------------------- Frase

    private fun addWord(card: Card) {
        sentence.add(card)
        refreshSentence()
    }

    private fun removeLastWord() {
        if (sentence.isNotEmpty()) sentence.removeAt(sentence.size - 1)
        stopSound()
        refreshSentence()
    }

    private fun clearSentence() {
        sentence.clear()
        stopSound()
        refreshSentence()
    }

    private fun refreshSentence() {
        sentenceChips.removeAllViews()
        if (sentence.isEmpty()) {
            sentenceChips.addView(TextView(this).apply {
                text = "Toque nas palavras para montar a frase"
                textSize = 22f
                setTextColor(Color.parseColor("#9E9E9E"))
            })
            return
        }
        sentence.forEach { card ->
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(4), dp(14), dp(4))
                background = rounded(card.color, dp(16).toFloat(), darker(card.color), dp(2))
                setOnClickListener { speakSentence() }
            }
            chip.addView(visualFor(card.id, card.emoji, dp(110)), LinearLayout.LayoutParams(dp(56), dp(56)))
            chip.addView(TextView(this).apply {
                text = card.label
                textSize = 26f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#212121"))
                setPadding(dp(6), 0, 0, 0)
            })
            sentenceChips.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(80)).apply { marginEnd = dp(8) })
        }
        sentenceScroll.post { sentenceScroll.fullScroll(View.FOCUS_RIGHT) }
    }

    /** Speaks the whole sentence: one natural TTS utterance, or word by word when some word has a recorded voice. */
    private fun speakSentence() {
        if (sentence.isEmpty()) return
        val words = sentence.toList()
        spokenView.text = words.joinToString(" ") { it.spokenText }
        if (words.none { store.audioFile(it.id).exists() }) {
            speakText(words.joinToString(" ") { it.spokenText })
            return
        }
        stopSound()
        val token = seqToken
        fun step(i: Int) {
            if (token != seqToken || i >= words.size) return
            val c = words[i]
            val f = store.audioFile(c.id)
            if (f.exists()) playRaw(f) { step(i + 1) } else speakRaw(c.spokenText) { step(i + 1) }
        }
        step(0)
    }

    private fun actionButton(text: String, color: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 28f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setPadding(dp(20), 0, dp(20), 0)
        background = rounded(Color.parseColor(color), dp(18).toFloat())
        setOnClickListener { onClick() }
    }

    /** Fit two rows on screen in landscape (three in portrait); more cards scroll. */
    private fun relayoutGrid() {
        val w = grid.width
        val h = grid.height
        if (w == 0 || h == 0) return
        val landscape = w > h
        val count = adapter.count
        val rows: Int
        val cols: Int
        if (tab == 1) {
            cols = if (landscape) 6 else 4
            rows = if (landscape) 3 else 5
        } else {
            cols = if (landscape) min(4, max(2, count)) else 3
            val rowsNeeded = max(1, ceil(count / cols.toDouble()).toInt())
            rows = if (rowsNeeded <= 1) 2 else if (landscape) 2 else 3
        }
        grid.horizontalSpacing = dp(if (tab == 1) 12 else 16)
        grid.verticalSpacing = dp(if (tab == 1) 12 else 16)
        grid.numColumns = cols
        cardHeight = (h - grid.verticalSpacing * (rows - 1)) / rows
        adapter.notifyDataSetChanged()
    }

    private fun setupLockButton() {
        val enterEdit = Runnable {
            editMode = true
            refreshTopBar()
            relayoutGrid()
            Toast.makeText(this, "Modo edição: toque num botão para mudar, ou em ＋ para criar", Toast.LENGTH_LONG).show()
        }
        var wasEditing = false
        lockButton.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    wasEditing = editMode
                    if (!editMode) {
                        lockButton.text = "⏳"
                        handler.postDelayed(enterEdit, 2000)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(enterEdit)
                    if (wasEditing) {
                        exitEditMode()
                    } else {
                        refreshTopBar()
                    }
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(enterEdit)
                    refreshTopBar()
                    true
                }
                else -> true
            }
        }
    }

    private fun exitEditMode() {
        editMode = false
        refreshTopBar()
        relayoutGrid()
    }

    private fun refreshTopBar() {
        focusButton.visibility = if (editMode) View.VISIBLE else View.GONE
        pinButton.visibility = if (editMode) View.VISIBLE else View.GONE
        val pinned = isPinned()
        pinButton.text = if (pinned) "🔓 Destravar app" else "📌 Travar app"
        pinButton.setTextColor(if (pinned) Color.WHITE else Color.parseColor("#3E2723"))
        pinButton.background = rounded(if (pinned) Color.parseColor("#C62828") else Color.parseColor("#EEEEEE"), dp(16).toFloat())
        val on = focusEnabled() && hasDndAccess()
        focusButton.text = if (on) "🔕 Sem notificações: LIGADO" else "🔔 Sem notificações: DESLIGADO"
        focusButton.setTextColor(if (on) Color.WHITE else Color.parseColor("#3E2723"))
        focusButton.background = rounded(if (on) Color.parseColor("#5E35B1") else Color.parseColor("#EEEEEE"), dp(16).toFloat())
        if (editMode) {
            lockButton.text = "✔ Pronto"
            lockButton.textSize = 26f
            lockButton.setTextColor(Color.WHITE)
            lockButton.background = rounded(Color.parseColor("#2E7D32"), dp(16).toFloat())
            spokenView.text = if (tab == 1) "✏️ Editando palavras" else "✏️ Editando botões"
            spokenView.setTextColor(Color.parseColor("#E65100"))
        } else {
            lockButton.text = "🔒"
            lockButton.textSize = 30f
            lockButton.background = null
            spokenView.setTextColor(Color.parseColor("#3E2723"))
            if (spokenView.text.startsWith("✏️")) spokenView.text = ""
        }
    }

    private fun onCardTap(view: View, position: Int) {
        if (editMode) {
            if (position >= cards.size) openEditor(null) else openEditor(cards[position])
            return
        }
        val card = cards.getOrNull(position) ?: return
        view.animate().cancel()
        view.scaleX = 1f; view.scaleY = 1f
        view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }.start()
        if (tab == 1) addWord(card)
        spokenView.text = listOf(card.emoji.takeIf { !store.imageFile(card.id).exists() } ?: "", card.spokenText)
            .filter { it.isNotBlank() }.joinToString("  ")
        speak(card)
    }

    @Deprecated("Back is disabled outside edit mode so a child can't close the app by accident")
    override fun onBackPressed() {
        if (editMode) exitEditMode()
        // Fora do modo edição o "voltar" não faz nada: use o botão Início do tablet para sair.
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
    }

    // ---------------------------------------------------------------- Grid adapter

    private inner class CardAdapter : BaseAdapter() {
        override fun getCount() = cards.size + if (editMode) 1 else 0
        override fun getItem(position: Int): Any? = cards.getOrNull(position)
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val h = if (cardHeight > 0) cardHeight else dp(240)
            val card = cards.getOrNull(position)
            val frame = FrameLayout(this@MainActivity)
            frame.layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)

            if (card == null) {
                frame.background = rounded(Color.parseColor("#FFFDF7"), dp(28).toFloat(), Color.parseColor("#BCAAA4"), dp(3), dashed = true)
                frame.addView(TextView(this@MainActivity).apply {
                    text = if (tab == 1) "＋\nNova palavra" else "＋\nNovo botão"
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#6D4C41"))
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, h * 0.12f)
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                return frame
            }

            frame.background = rounded(card.color, dp(28).toFloat(), darker(card.color), dp(3))
            frame.elevation = dp(3).toFloat()

            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(10), dp(10), dp(8))
            }
            col.addView(visualFor(card.id, card.emoji, h), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            col.addView(TextView(this@MainActivity).apply {
                text = card.label
                gravity = Gravity.CENTER
                maxLines = 1
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#212121"))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, h * 0.14f)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            frame.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

            if (editMode) {
                frame.addView(TextView(this@MainActivity).apply {
                    text = "✏️"
                    textSize = 26f
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = rounded(Color.WHITE, dp(18).toFloat())
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
                    setMargins(dp(8), dp(8), dp(8), dp(8))
                })
            }
            return frame
        }
    }

    /** The picture of a card: the saved photo if there is one, otherwise the emoji. */
    private fun visualFor(id: String, emoji: String, h: Int, imageFile: File? = null): View {
        val file = imageFile ?: store.imageFile(id)
        val bmp = if (file.exists()) loadBitmap(file) else null
        return if (bmp != null) {
            ImageView(this).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
            }
        } else {
            TextView(this).apply {
                text = emoji.ifBlank { "💬" }
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_PX, h * 0.42f)
                includeFontPadding = false
            }
        }
    }

    // ---------------------------------------------------------------- Sound

    private fun initTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("pt", "BR"))
                tts?.setSpeechRate(0.85f)
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        val cb = utteranceId?.let { utteranceCallbacks.remove(it) } ?: return
                        runOnUiThread { cb() }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { onDone(utteranceId) }
                })
                ttsReady = true
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Toast.makeText(this, "Voz em português não instalada. Abra Configurações > Saída de texto para fala e instale Português (Brasil).", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(this, "Leitor de voz indisponível. Instale o app \"Speech Services by Google\" na Play Store.", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Bumped on every stop so a sentence being spoken word by word stops too. */
    private var seqToken = 0
    private val utteranceCallbacks = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

    private fun stopSound() {
        seqToken++
        utteranceCallbacks.clear()
        tts?.stop()
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }

    private fun speak(card: Card) {
        val audio = store.audioFile(card.id)
        if (audio.exists()) playFile(audio) else speakText(card.spokenText)
    }

    private fun speakText(text: String) {
        stopSound()
        if (!ttsReady) {
            Toast.makeText(this, "Carregando voz…", Toast.LENGTH_SHORT).show()
            return
        }
        speakRaw(text, null)
    }

    private fun speakRaw(text: String, onDone: (() -> Unit)?) {
        if (!ttsReady) return
        val id = UUID.randomUUID().toString()
        if (onDone != null) utteranceCallbacks[id] = onDone
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    private fun playFile(file: File) {
        stopSound()
        playRaw(file, null)
    }

    private fun playRaw(file: File, onDone: (() -> Unit)?) {
        try {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    it.release()
                    if (player === it) player = null
                    onDone?.invoke()
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Não consegui tocar a gravação", Toast.LENGTH_SHORT).show()
            onDone?.invoke()
        }
    }

    // ---------------------------------------------------------------- Sem notificações (Não perturbe)

    // ---------------------------------------------------------------- Travar app (fixar tela)

    private fun isPinned(): Boolean {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        return if (Build.VERSION.SDK_INT >= 23) am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        else @Suppress("DEPRECATION") am.isInLockTaskMode
    }

    /** Pins the app (Android screen pinning) so the child can't leave it; unpinning is only offered in edit mode. */
    private fun togglePin() {
        if (isPinned()) {
            runCatching { stopLockTask() }
            Toast.makeText(this, "App destravado", Toast.LENGTH_SHORT).show()
            handler.postDelayed({ refreshTopBar() }, 500)
            return
        }
        exitEditMode()
        try {
            startLockTask()
            Toast.makeText(this, "App travado. Para destravar: segure o 🔒 e toque em Destravar", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Ative \"Fixar apps\" nas configurações de segurança do tablet e tente de novo", Toast.LENGTH_LONG).show()
            runCatching { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
        }
        handler.postDelayed({ refreshTopBar() }, 1500)
    }

    private fun focusEnabled() = settings.getBoolean("focus", false)

    private fun hasDndAccess() = Build.VERSION.SDK_INT >= 23 && notificationManager.isNotificationPolicyAccessGranted

    private fun toggleFocus() {
        if (Build.VERSION.SDK_INT < 23) {
            Toast.makeText(this, "Este Android não permite esconder notificações", Toast.LENGTH_LONG).show()
            return
        }
        val turnOn = !(focusEnabled() && hasDndAccess())
        settings.edit().putBoolean("focus", turnOn).apply()
        if (turnOn && !hasDndAccess()) {
            Toast.makeText(this, "Encontre \"Minha Voz\" na lista e permita o acesso ao Não perturbe", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return
        }
        if (turnOn) applyFocus() else restoreFocus()
        refreshTopBar()
    }

    /** Turns on Do Not Disturb while the app is on screen, keeping media audible so the app can still speak. */
    private fun applyFocus() {
        if (!focusEnabled() || !hasDndAccess() || savedFilter != null) return
        try {
            savedFilter = notificationManager.currentInterruptionFilter
            savedPolicy = notificationManager.notificationPolicy
            val policy = if (Build.VERSION.SDK_INT >= 28) {
                NotificationManager.Policy(
                    NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA or NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS,
                    0, 0,
                    NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK or
                        NotificationManager.Policy.SUPPRESSED_EFFECT_STATUS_BAR or
                        NotificationManager.Policy.SUPPRESSED_EFFECT_BADGE or
                        NotificationManager.Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT or
                        NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS or
                        NotificationManager.Policy.SUPPRESSED_EFFECT_AMBIENT or
                        NotificationManager.Policy.SUPPRESSED_EFFECT_NOTIFICATION_LIST,
                )
            } else {
                @Suppress("DEPRECATION")
                NotificationManager.Policy(0, 0, 0,
                    NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_ON or NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_OFF)
            }
            notificationManager.notificationPolicy = policy
            notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        } catch (e: Exception) {
            restoreFocus()
        }
    }

    /** Puts Do Not Disturb back exactly as the parent had it. */
    private fun restoreFocus() {
        val filter = savedFilter ?: return
        try {
            savedPolicy?.let { notificationManager.notificationPolicy = it }
            notificationManager.setInterruptionFilter(filter)
        } catch (_: Exception) {
        }
        savedFilter = null
        savedPolicy = null
    }

    override fun onResume() {
        super.onResume()
        applyFocus()
        if (::focusButton.isInitialized) refreshTopBar()
    }

    override fun onPause() {
        restoreFocus()
        super.onPause()
    }

    override fun onDestroy() {
        stopSound()
        tts?.shutdown()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- Editor

    private fun openEditor(card: Card?) {
        Editor(card).show()
    }

    @Deprecated("Uses the platform Activity result API to avoid extra dependencies")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            currentEditor?.onImagePicked(uri)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            currentEditor?.startRecording()
        }
    }

    private enum class FileState { KEEP, NEW, REMOVED }

    private inner class Editor(private val original: Card?) {
        private val id = original?.id ?: UUID.randomUUID().toString()
        private var emoji = original?.emoji ?: ""
        private var color = original?.color ?: Palette.colors[cards.size % Palette.colors.size]
        private var imageState = FileState.KEEP
        private var audioState = FileState.KEEP
        private var recorder: MediaRecorder? = null

        private lateinit var dialog: AlertDialog
        private lateinit var labelInput: EditText
        private lateinit var phraseInput: EditText
        private lateinit var emojiInput: EditText
        private lateinit var preview: FrameLayout
        private lateinit var colorRow: LinearLayout
        private lateinit var recordButton: Button
        private lateinit var audioStatus: TextView
        private lateinit var removePhotoButton: Button

        private fun hasImage() = when (imageState) {
            FileState.NEW -> true
            FileState.REMOVED -> false
            FileState.KEEP -> store.imageFile(id).exists()
        }

        private fun currentImageFile() = if (imageState == FileState.NEW) store.tempImageFile(id) else store.imageFile(id)

        private fun hasAudio() = when (audioState) {
            FileState.NEW -> true
            FileState.REMOVED -> false
            FileState.KEEP -> store.audioFile(id).exists()
        }

        private fun currentAudioFile() = if (audioState == FileState.NEW) store.tempAudioFile(id) else store.audioFile(id)

        fun show() {
            currentEditor = this
            val content = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(24), dp(8), dp(24), dp(8))
            }

            // Pré-visualização + texto
            val head = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            preview = FrameLayout(this@MainActivity)
            head.addView(preview, LinearLayout.LayoutParams(dp(170), dp(170)))
            val texts = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), 0, 0, 0)
            }
            texts.addView(label("Texto do botão"))
            labelInput = EditText(this@MainActivity).apply {
                setText(original?.label ?: "")
                hint = "Ex.: Água"
                textSize = 22f
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            texts.addView(labelInput)
            texts.addView(label("O que vai falar (opcional)"))
            phraseInput = EditText(this@MainActivity).apply {
                setText(original?.phrase ?: "")
                hint = "Ex.: Quero água. Vazio = fala o texto do botão"
                textSize = 20f
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            texts.addView(phraseInput)
            head.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            content.addView(head)

            // Imagem
            content.addView(section("Imagem"))
            val imgRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            emojiInput = EditText(this@MainActivity).apply {
                setText(emoji)
                hint = "emoji"
                textSize = 28f
                gravity = Gravity.CENTER
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        emoji = s?.toString()?.trim() ?: ""
                        refreshPreview()
                    }
                })
            }
            imgRow.addView(emojiInput, LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT))
            imgRow.addView(button("🖼️ Foto da galeria") {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), REQ_IMAGE)
            })
            removePhotoButton = button("Remover foto") {
                store.tempImageFile(id).delete()
                imageState = FileState.REMOVED
                refreshPreview()
            }
            imgRow.addView(removePhotoButton)
            content.addView(imgRow)

            val emojiScroll = HorizontalScrollView(this@MainActivity)
            val emojiRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            EMOJIS.forEach { e ->
                emojiRow.addView(TextView(this@MainActivity).apply {
                    text = e
                    textSize = 34f
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener {
                        emojiInput.setText(e)
                        if (hasImage()) Toast.makeText(this@MainActivity, "Remova a foto para usar o emoji", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            emojiScroll.addView(emojiRow)
            content.addView(emojiScroll)

            // Cor
            content.addView(section("Cor"))
            colorRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            content.addView(HorizontalScrollView(this@MainActivity).apply { addView(colorRow) })
            refreshColors()

            // Som
            content.addView(section("Som"))
            audioStatus = TextView(this@MainActivity).apply { textSize = 16f; setTextColor(Color.DKGRAY) }
            content.addView(audioStatus)
            val audioRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            audioRow.addView(button("▶ Ouvir") { previewSound() })
            recordButton = button("🎤 Gravar minha voz") { toggleRecording() }
            audioRow.addView(recordButton)
            audioRow.addView(button("Apagar gravação") {
                stopRecording(keep = false)
                store.tempAudioFile(id).delete()
                audioState = FileState.REMOVED
                refreshAudio()
            })
            content.addView(audioRow)

            // Posição
            if (original != null) {
                content.addView(section("Posição"))
                val posRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                posRow.addView(button("◀ Mover para trás") { move(-1) })
                posRow.addView(button("Mover para frente ▶") { move(+1) })
                content.addView(posRow)
            }

            refreshPreview()
            refreshAudio()

            val builder = AlertDialog.Builder(this@MainActivity)
                .setTitle(if (original == null) "Novo botão" else "Editar botão")
                .setView(ScrollView(this@MainActivity).apply { addView(content) })
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null)
            if (original != null) builder.setNeutralButton("🗑 Excluir", null)
            dialog = builder.create()
            dialog.setOnDismissListener { cleanup() }
            dialog.setOnShowListener {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { save() }
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener { confirmDelete() }
            }
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            dialog.show()
            dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.8).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        private fun refreshPreview() {
            preview.removeAllViews()
            preview.background = rounded(color, dp(24).toFloat(), darker(color), dp(3))
            val file = if (hasImage()) currentImageFile() else File(store.imagesDir, "__none__")
            preview.addView(visualFor(id, emoji, dp(170), file).apply { setPadding(dp(8), dp(8), dp(8), dp(8)) },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            removePhotoButton.visibility = if (hasImage()) View.VISIBLE else View.GONE
        }

        private fun refreshColors() {
            colorRow.removeAllViews()
            Palette.colors.forEach { c ->
                colorRow.addView(View(this@MainActivity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(c)
                        val sel = c == this@Editor.color; setStroke(if (sel) dp(5) else dp(2), if (sel) Color.parseColor("#3E2723") else darker(c))
                    }
                    setOnClickListener { color = c; refreshColors(); refreshPreview() }
                }, LinearLayout.LayoutParams(dp(56), dp(56)).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
            }
        }

        private fun refreshAudio() {
            audioStatus.text = when {
                recorder != null -> "🔴 Gravando… fale agora e toque em Parar"
                hasAudio() -> "Toca a voz gravada"
                else -> "Usa a voz do tablet (leitor de texto)"
            }
            recordButton.text = if (recorder != null) "⏹ Parar" else "🎤 Gravar minha voz"
        }

        private fun previewSound() {
            if (recorder != null) return
            if (hasAudio()) playFile(currentAudioFile())
            else speakText(phraseInput.text.toString().ifBlank { labelInput.text.toString() }.ifBlank { "Sem texto" })
        }

        private fun toggleRecording() {
            if (recorder != null) stopRecording(keep = true) else startRecording()
        }

        fun startRecording() {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
                return
            }
            stopSound()
            val out = store.tempAudioFile(id)
            out.delete()
            try {
                @Suppress("DEPRECATION")
                val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this@MainActivity) else MediaRecorder()
                r.setAudioSource(MediaRecorder.AudioSource.MIC)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioSamplingRate(44100)
                r.setAudioEncodingBitRate(128000)
                r.setOutputFile(out.absolutePath)
                r.prepare()
                r.start()
                recorder = r
            } catch (e: Exception) {
                recorder = null
                Toast.makeText(this@MainActivity, "Não consegui usar o microfone", Toast.LENGTH_SHORT).show()
            }
            refreshAudio()
        }

        private fun stopRecording(keep: Boolean) {
            val r = recorder ?: return
            recorder = null
            val ok = runCatching { r.stop() }.isSuccess
            r.release()
            if (keep && ok) {
                audioState = FileState.NEW
            } else {
                store.tempAudioFile(id).delete()
                if (keep) Toast.makeText(this@MainActivity, "Gravação muito curta, tente de novo", Toast.LENGTH_SHORT).show()
            }
            refreshAudio()
        }

        fun onImagePicked(uri: Uri) {
            val dest = store.tempImageFile(id)
            Thread {
                val ok = copyScaledImage(uri, dest)
                runOnUiThread {
                    if (ok) {
                        imageState = FileState.NEW
                        refreshPreview()
                    } else {
                        Toast.makeText(this@MainActivity, "Não consegui abrir essa imagem", Toast.LENGTH_SHORT).show()
                    }
                }
            }.start()
        }

        private fun move(delta: Int) {
            val card = original ?: return
            val i = cards.indexOf(card)
            val j = i + delta
            if (i < 0 || j !in cards.indices) return
            cards.removeAt(i)
            cards.add(j, card)
            saveCards()
            adapter.notifyDataSetChanged()
            Toast.makeText(this@MainActivity, "Agora é o ${j + 1}º botão", Toast.LENGTH_SHORT).show()
        }

        private fun save() {
            val text = labelInput.text.toString().trim()
            if (text.isEmpty()) {
                labelInput.error = "Escreva o texto do botão"
                return
            }
            stopRecording(keep = true)

            when (imageState) {
                FileState.NEW -> { store.imageFile(id).delete(); store.tempImageFile(id).renameTo(store.imageFile(id)) }
                FileState.REMOVED -> store.imageFile(id).delete()
                FileState.KEEP -> {}
            }
            when (audioState) {
                FileState.NEW -> { store.audioFile(id).delete(); store.tempAudioFile(id).renameTo(store.audioFile(id)) }
                FileState.REMOVED -> store.audioFile(id).delete()
                FileState.KEEP -> {}
            }
            bitmapCache.remove(store.imageFile(id).absolutePath)

            val phrase = phraseInput.text.toString().trim()
            if (original != null) {
                original.label = text
                original.phrase = phrase
                original.emoji = emoji
                original.color = color
            } else {
                cards.add(Card(id = id, label = text, phrase = phrase, emoji = emoji, color = color))
            }
            saveCards()
            relayoutGrid()
            refreshSentence()
            dialog.dismiss()
        }

        private fun confirmDelete() {
            val card = original ?: return
            AlertDialog.Builder(this@MainActivity)
                .setMessage("Excluir o botão \"${card.label}\"?")
                .setPositiveButton("Excluir") { _, _ ->
                    stopRecording(keep = false)
                    cards.remove(card)
                    if (sentence.removeAll { it.id == card.id }) refreshSentence()
                    store.deleteFiles(card.id)
                    bitmapCache.remove(store.imageFile(card.id).absolutePath)
                    saveCards()
                    relayoutGrid()
                    dialog.dismiss()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        private fun cleanup() {
            stopRecording(keep = false)
            store.tempImageFile(id).delete()
            store.tempAudioFile(id).delete()
            bitmapCache.remove(store.tempImageFile(id).absolutePath)
            if (currentEditor === this) currentEditor = null
            hideSystemBars()
        }
    }

    // ---------------------------------------------------------------- Helpers

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.GRAY)
        setPadding(0, dp(8), 0, 0)
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.parseColor("#3E2723"))
        setPadding(0, dp(18), 0, dp(4))
    }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 16f
        setOnClickListener { onClick() }
    }

    private fun loadBitmap(file: File): Bitmap? {
        val key = file.absolutePath
        bitmapCache[key]?.let { return it }
        val bmp = BitmapFactory.decodeFile(key) ?: return null
        bitmapCache[key] = bmp
        return bmp
    }

    /** Copies a picked picture into app storage, at most 1024 px and rotated upright. */
    private fun copyScaledImage(uri: Uri, dest: File): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024) sample *= 2
        val decoded = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalStateException("decode")

        val rotation = contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        val longest = max(decoded.width, decoded.height)
        val scale = if (longest > 1024) 1024f / longest else 1f
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
        val out = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        dest.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmapCache.remove(dest.absolutePath)
        true
    } catch (e: Exception) {
        false
    }

    private fun rounded(fill: Int, radius: Float, stroke: Int? = null, strokeWidth: Int = dp(2), dashed: Boolean = false) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius
            if (stroke != null) {
                if (dashed) setStroke(strokeWidth, stroke, dp(14).toFloat(), dp(10).toFloat()) else setStroke(strokeWidth, stroke)
            }
        }

    private fun darker(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] *= 0.75f
        hsv[1] = min(1f, hsv[1] * 1.3f + 0.1f)
        return Color.HSVToColor(hsv)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_IMAGE = 10
        private const val REQ_MIC = 11
        private val EMOJIS = listOf(
            "👍", "✋", "🚽", "🤕", "😴", "🚪", "🏠", "💧", "🥛", "🍎", "🍌", "🍞", "🍪", "🍕", "🍽️",
            "😀", "😢", "😡", "😨", "🤗", "🥵", "🥶", "🤒", "🩹", "🛁", "🪥", "👕", "📺", "📱", "🎵",
            "🧸", "⚽", "🚗", "🌳", "🐶", "👩", "👨", "👵", "👴", "❤️", "🙏", "➕", "⏸️", "🔁",
        )
    }
}
