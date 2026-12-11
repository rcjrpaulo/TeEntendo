package br.teentendo.app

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
import android.text.method.LinkMovementMethod
import android.text.util.Linkify
import android.window.OnBackInvokedDispatcher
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
    private lateinit var buttonCards: MutableList<Card?>
    private lateinit var phraseCards: MutableList<Card?>
    /** 0 = Botões, 1 = Frases */
    private var tab = 0
    /** Folders opened in the current tab (at most one level today). */
    private val folderPath = mutableListOf<Card>()
    private val rootSlots: MutableList<Card?> get() = if (tab == 0) buttonCards else phraseCards
    /** Slots of the level on screen; a null slot is an empty place, so buttons never shift. */
    private val cards: MutableList<Card?> get() = folderPath.lastOrNull()?.children ?: rootSlots
    /** Inside a folder, grid position 0 is always the "Voltar" button. */
    private val offset: Int get() = if (folderPath.isEmpty()) 0 else 1
    /** Celular (largura menor que 600dp): tela em pé e grade reorganizada com as mesmas casas. */
    private var compact = false
    private fun gridCols() = if (compact) (if (tab == 1) 3 else 2) else (if (tab == 1) 7 else 4)
    private fun gridRows() = if (compact) (if (tab == 1) 7 else 4) else (if (tab == 1) 3 else 2)
    /** dp que muda entre tablet e celular. */
    private fun dpc(tablet: Int, phone: Int) = dp(if (compact) phone else tablet)
    private fun spc(tablet: Float, phone: Float) = if (compact) phone else tablet
    private lateinit var editBar: LinearLayout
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
    private lateinit var aboutButton: TextView
    private lateinit var tabsRow: LinearLayout
    private lateinit var screen: FrameLayout
    private var tutorial: TutorialOverlay? = null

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
        compact = resources.configuration.smallestScreenWidthDp < 600
        requestedOrientation = if (compact) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        store = CardStore(this)
        buttonCards = store.load(CardStore.KEY_BUTTONS)
        phraseCards = store.load(CardStore.KEY_PHRASES)
        tab = settings.getInt("tab", 0)
        buildUi()
        registerBackHandler()
        initTts()
        if (shouldAutoShowTutorial()) screen.post { startTutorial() }
    }

    // ---------------------------------------------------------------- UI

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            if (compact) setPadding(dp(8), dp(8), dp(8), dp(8)) else setPadding(dp(16), dp(12), dp(16), dp(16))
        }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpc(20, 12), dp(6), dpc(8, 4), dp(6))
            background = rounded(Color.WHITE, dp(20).toFloat(), Color.parseColor("#E0D6C0"))
        }
        spokenView = TextView(this).apply {
            textSize = spc(40f, 26f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#3E2723"))
            maxLines = 1
            text = ""
        }
        topBar.addView(spokenView, LinearLayout.LayoutParams(0, dpc(84, 56), 1f).apply { gravity = Gravity.CENTER_VERTICAL })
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
        aboutButton = TextView(this).apply {
            text = "ℹ️"
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
            background = rounded(Color.parseColor("#EEEEEE"), dp(16).toFloat())
            visibility = View.GONE
            contentDescription = "Sobre o app"
            setOnClickListener { showAbout() }
        }
        editBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE }
        if (compact) {
            // No celular não cabe tudo numa linha: os botões do modo edição vão para uma faixa embaixo.
            listOf(focusButton, pinButton, aboutButton).forEach { it.textSize = 16f; it.setPadding(dp(8), 0, dp(8), 0) }
            editBar.addView(pinButton, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(8) })
            editBar.addView(focusButton, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(8) })
            editBar.addView(aboutButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(52)))
            lockButton.setPadding(dp(10), 0, dp(10), 0)
            topBar.addView(lockButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(52)))
        } else {
            topBar.addView(aboutButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(76)).apply { marginEnd = dp(12) })
            topBar.addView(pinButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(76)).apply { marginEnd = dp(12) })
            topBar.addView(focusButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(76)).apply { marginEnd = dp(12) })
            topBar.addView(lockButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(76)))
        }
        setupLockButton()

        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(editBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        // Abas
        tabsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabButtons = listOf("💬  Botões", "🧩  Frases").mapIndexed { i, title ->
            TextView(this).apply {
                text = title
                textSize = spc(24f, 18f)
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { selectTab(i) }
            }.also {
                tabsRow.addView(it, LinearLayout.LayoutParams(0, dpc(64, 48), 1f).apply {
                    if (i == 0) marginEnd = dp(8) else marginStart = dp(8)
                })
            }
        }
        root.addView(tabsRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dpc(12, 8) })

        // Faixa da frase (só na aba Frases)
        sentenceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (compact) setPadding(dp(8), dp(4), dp(4), dp(4)) else setPadding(dp(12), dp(8), dp(8), dp(8))
            background = rounded(Color.WHITE, dp(20).toFloat(), Color.parseColor("#9575CD"), dp(3))
        }
        sentenceChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        sentenceScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(sentenceChips)
            setOnClickListener { speakSentence() }
        }
        sentenceChips.setOnClickListener { speakSentence() }
        val btnH = dpc(88, 56)
        val gap = dpc(8, 6)
        sentenceRow.addView(sentenceScroll, LinearLayout.LayoutParams(0, dpc(96, 64), 1f))
        sentenceRow.addView(actionButton(if (compact) "▶" else "▶ Falar", "#2E7D32") { speakSentence() }, LinearLayout.LayoutParams(if (compact) dp(64) else ViewGroup.LayoutParams.WRAP_CONTENT, btnH).apply { marginStart = gap })
        sentenceRow.addView(actionButton("⌫", "#EF6C00") { removeLastWord() }, LinearLayout.LayoutParams(dpc(96, 52), btnH).apply { marginStart = gap })
        sentenceRow.addView(actionButton("🗑", "#C62828") { clearSentence() }, LinearLayout.LayoutParams(dpc(96, 52), btnH).apply { marginStart = gap })
        root.addView(sentenceRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dpc(12, 8) })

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
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dpc(16, 8) })

        grid.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) grid.post { relayoutGrid() }
        }

        // A tela fica dentro de um FrameLayout para o tutorial poder ser desenhado por cima.
        screen = FrameLayout(this).apply { addView(root) }
        setContentView(screen)
        refreshTopBar()
        refreshTabs()
        refreshSentence()
    }

    private fun selectTab(i: Int) {
        if (i == tab) {
            if (folderPath.isNotEmpty()) goHome()
            return
        }
        folderPath.clear()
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

    private fun saveCards() = store.save(rootSlots, if (tab == 0) CardStore.KEY_BUTTONS else CardStore.KEY_PHRASES)

    private fun openFolder(folder: Card) {
        folderPath.add(folder)
        relayoutGrid()
        grid.setSelection(0)
        if (editMode) refreshTopBar()
    }

    private fun goBack() {
        if (folderPath.isNotEmpty()) folderPath.removeAt(folderPath.size - 1)
        relayoutGrid()
        grid.setSelection(0)
        if (editMode) refreshTopBar()
    }

    private fun goHome() {
        folderPath.clear()
        relayoutGrid()
        grid.setSelection(0)
        if (editMode) refreshTopBar()
    }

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
                text = if (compact) "Toque nas palavras" else "Toque nas palavras para montar a frase"
                textSize = spc(22f, 16f)
                setTextColor(Color.parseColor("#9E9E9E"))
            })
            return
        }
        sentence.forEach { card ->
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpc(10, 6), dp(4), dpc(14, 10), dp(4))
                background = rounded(card.color, dp(16).toFloat(), darker(card.color), dp(2))
                setOnClickListener { speakSentence() }
            }
            chip.addView(visualFor(card.id, card.emoji, dp(110)), LinearLayout.LayoutParams(dpc(56, 36), dpc(56, 36)))
            chip.addView(TextView(this).apply {
                text = card.label
                textSize = spc(26f, 18f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#212121"))
                setPadding(dp(6), 0, 0, 0)
            })
            sentenceChips.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpc(80, 54)).apply { marginEnd = dpc(8, 6) })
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
        textSize = spc(28f, 22f)
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setPadding(dpc(20, 4), 0, dpc(20, 4), 0)
        background = rounded(Color.parseColor(color), dp(18).toFloat())
        setOnClickListener { onClick() }
    }

    /** Fixed grid per tab (tablet 4x2 Botões, 7x3 Frases; celular 2x4 e 3x7); extra rows scroll. */
    private fun relayoutGrid() {
        val w = grid.width
        val h = grid.height
        if (w == 0 || h == 0) return
        val cols = gridCols()
        val rows = gridRows()
        val spacing = if (compact) 8 else if (tab == 1) 12 else 16
        grid.horizontalSpacing = dp(spacing)
        grid.verticalSpacing = dp(spacing)
        grid.numColumns = cols
        cardHeight = (h - grid.verticalSpacing * (rows - 1)) / rows
        adapter.notifyDataSetChanged()
    }

    private fun setupLockButton() {
        val enterEdit = Runnable {
            editMode = true
            refreshTopBar()
            relayoutGrid()
            Toast.makeText(this, "Modo edição: toque num botão para mudar, ou numa casa ＋ vazia para criar", Toast.LENGTH_LONG).show()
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
        aboutButton.visibility = if (editMode) View.VISIBLE else View.GONE
        editBar.visibility = if (editMode && compact) View.VISIBLE else View.GONE
        val pinned = isPinned()
        pinButton.text = if (pinned) "🔓 Destravar app" else "📌 Travar app"
        pinButton.setTextColor(if (pinned) Color.WHITE else Color.parseColor("#3E2723"))
        pinButton.background = rounded(if (pinned) Color.parseColor("#C62828") else Color.parseColor("#EEEEEE"), dp(16).toFloat())
        val on = focusEnabled() && hasDndAccess()
        focusButton.text = if (compact) (if (on) "🔕 Silêncio: SIM" else "🔔 Silêncio: NÃO")
            else if (on) "🔕 Sem notificações: LIGADO" else "🔔 Sem notificações: DESLIGADO"
        focusButton.setTextColor(if (on) Color.WHITE else Color.parseColor("#3E2723"))
        focusButton.background = rounded(if (on) Color.parseColor("#5E35B1") else Color.parseColor("#EEEEEE"), dp(16).toFloat())
        if (editMode) {
            lockButton.text = "✔ Pronto"
            lockButton.textSize = spc(26f, 18f)
            lockButton.setTextColor(Color.WHITE)
            lockButton.background = rounded(Color.parseColor("#2E7D32"), dp(16).toFloat())
            spokenView.text = folderPath.lastOrNull()?.let { "✏️ Pasta: ${it.label}" }
                ?: if (tab == 1) "✏️ Editando palavras" else "✏️ Editando botões"
            spokenView.setTextColor(Color.parseColor("#E65100"))
        } else {
            lockButton.text = "🔒"
            lockButton.textSize = spc(30f, 24f)
            lockButton.background = null
            spokenView.setTextColor(Color.parseColor("#3E2723"))
            if (spokenView.text.startsWith("✏️")) spokenView.text = ""
        }
    }

    private fun onCardTap(view: View, position: Int) {
        if (offset == 1 && position == 0) {
            goBack()
            return
        }
        val slot = position - offset
        val card = cards.getOrNull(slot)
        if (editMode) {
            Editor(card, slot).show()
            return
        }
        if (card == null) return
        view.animate().cancel()
        view.scaleX = 1f; view.scaleY = 1f
        view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }.start()
        if (card.isFolder) {
            spokenView.text = "📁 ${card.label}"
            speak(card)
            openFolder(card)
            return
        }
        if (tab == 1) addWord(card)
        spokenView.text = listOf(card.emoji.takeIf { !store.imageFile(card.id).exists() } ?: "", card.spokenText)
            .filter { it.isNotBlank() }.joinToString("  ")
        speak(card)
        // Depois de escolher uma palavra dentro de uma pasta, volta para o início da aba Frases.
        if (tab == 1 && folderPath.isNotEmpty()) {
            val opened = folderPath.last()
            handler.postDelayed({ if (!editMode && folderPath.lastOrNull() === opened) goHome() }, 450)
        }
    }

    // Fora do modo edição o "voltar" não faz nada (a criança não fecha o app sem querer).
    // Android 13+ usa OnBackInvokedCallback (obrigatório com targetSdk 36); versões antigas, onBackPressed.
    private fun registerBackHandler() {
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                if (tutorial != null) tutorial?.previous() else if (editMode) exitEditMode()
            }
        }
    }

    @Deprecated("Back is disabled outside edit mode so a child can't close the app by accident")
    override fun onBackPressed() {
        if (tutorial != null) tutorial?.previous() else if (editMode) exitEditMode()
    }

    private fun appVersion(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    }.getOrDefault("")

    /** Tela "Sobre": versão, privacidade, créditos e licenças (exigido pela licença ARASAAC e pela Play Store). */
    private fun showAbout() {
        val text = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.parseColor("#3E2723"))
            setPadding(dp(24), dp(8), dp(24), dp(8))
            setLineSpacing(0f, 1.15f)
            text = buildString {
                append("${getString(R.string.app_name)} — versão ${appVersion()}\n\n")
                append("App gratuito de comunicação alternativa (CAA). Sem anúncios, sem compras e sem cadastro.\n\n")
                append("PRIVACIDADE\n")
                append("Botões, fotos e gravações ficam só neste aparelho. O app não coleta nem envia dados pessoais. ")
                append("A busca de símbolos envia apenas a palavra buscada ao ARASAAC para trazer as imagens.\n")
                append("Política de privacidade: $PRIVACY_URL\n\n")
                append("CRÉDITOS\n")
                append("Símbolos pictográficos: Sergio Palao. Origem: ARASAAC (https://arasaac.org). ")
                append("Licença: CC BY-NC-SA 4.0 (https://creativecommons.org/licenses/by-nc-sa/4.0/deed.pt_BR). ")
                append("Propriedade: Governo de Aragão (Espanha).\n\n")
                append("SUGESTÕES E PROBLEMAS\n")
                append("Tem uma ideia para melhorar o app ou encontrou um problema? Escreva para $CONTACT_EMAIL ")
                append("ou toque em ✉️ Sugestões, aqui embaixo. Toda opinião ajuda!\n\n")
                append("Código-fonte: $SOURCE_URL")
            }
            Linkify.addLinks(this, Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES)
            movementMethod = LinkMovementMethod.getInstance()
        }
        AlertDialog.Builder(this)
            .setTitle("ℹ️ Sobre")
            .setView(ScrollView(this).apply { addView(text) })
            .setPositiveButton("Fechar", null)
            .setNeutralButton("❓ Ver tutorial") { _, _ -> startTutorial() }
            .setNegativeButton("✉️ Sugestões") { _, _ -> sendFeedback() }
            .show()
    }

    /** Abre o app de e-mail com o endereço de contato e a versão do app e do Android já preenchidos (ajuda a entender bugs). */
    private fun sendFeedback() {
        val body = buildString {
            append("Escreva aqui a sua sugestão ou o problema que aconteceu:\n\n\n\n")
            append("---\nEstas informações ajudam a entender problemas:\n")
            append("${getString(R.string.app_name)} ${appVersion()} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n")
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(CONTACT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, "${getString(R.string.app_name)} ${appVersion()}: sugestão ou problema")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try {
            startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(this, "Nenhum app de e-mail encontrado. Escreva para $CONTACT_EMAIL", Toast.LENGTH_LONG).show()
        }
    }

    // ---------------------------------------------------------------- Tutorial de primeiro uso

    /** Abre sozinho só numa instalação nova; quem atualizou de uma versão antiga vê pelo ℹ️ Sobre. */
    private fun shouldAutoShowTutorial(): Boolean {
        if (settings.getBoolean("tutorialDone", false)) return false
        return runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)
    }

    private fun gridCell(position: Int): View? = grid.getChildAt(position - grid.firstVisiblePosition)

    /** Deixa a tela no estado que o passo do tutorial explica (funciona indo para frente ou para trás). */
    private fun tutorialScreen(t: Int, edit: Boolean, spoken: String = "", demoSentence: Boolean = false) {
        stopSound()
        folderPath.clear()
        tab = t
        editMode = edit
        sentence.clear()
        if (demoSentence) {
            val words = phraseCards.filterNotNull().filter { !it.isFolder }
            val demo = listOf("Eu", "Quero").mapNotNull { l -> words.firstOrNull { it.label == l } }
            (if (demo.size == 2) demo else words.take(2)).forEach { sentence.add(it) }
            phraseCards.firstOrNull { it?.isFolder == true }?.children?.firstOrNull { it != null }?.let { sentence.add(it) }
        }
        refreshTabs()
        refreshSentence()
        refreshTopBar()
        if (!edit) spokenView.text = spoken
        relayoutGrid()
        grid.setSelection(0)
    }

    private fun startTutorial() {
        if (tutorial != null) return
        val startTab = tab
        val example = buttonCards.firstOrNull { it != null && it.phrase.isNotBlank() } ?: buttonCards.firstOrNull { it != null }
        val exampleText = example?.let { "${it.label}, o app fala \"${it.spokenText}\"" } ?: "o app fala a mensagem dele"
        val steps = listOf(
            TutorialOverlay.Step(
                "Bem-vindo ao Te Entendo! 👋",
                "Este passo a passo é para o adulto que vai preparar o app. Você vai ver como a criança usa cada parte " +
                    "e como deixar tudo do jeito dela.\n\nDá para rever o tutorial quando quiser, no botão ℹ️ Sobre.",
                setup = { tutorialScreen(0, false) },
            ),
            TutorialOverlay.Step(
                "Botões que falam 💬",
                "Na aba Botões ficam as mensagens prontas. Quando a criança toca num botão, o app fala a mensagem em voz alta. " +
                    "Por exemplo: ao tocar em $exampleText.",
                target = { gridCell(0) },
                setup = { tutorialScreen(0, false) },
            ),
            TutorialOverlay.Step(
                "O que foi falado aparece aqui",
                "Depois de cada toque, o texto falado fica escrito no alto da tela. Assim quem está perto também consegue ler.",
                target = { topBar },
                setup = { tutorialScreen(0, false, spoken = example?.let { "${it.emoji}  ${it.spokenText}" } ?: "") },
            ),
            TutorialOverlay.Step(
                "Duas abas",
                "💬 Botões: mensagens prontas, uma por toque.\n🧩 Frases: palavras para montar frases.\n\n" +
                    "Toque na aba para trocar. O app lembra a última aba usada.",
                target = { tabsRow },
                setup = { tutorialScreen(0, false) },
            ),
            TutorialOverlay.Step(
                "Montar frases 🧩",
                "Na aba Frases, cada palavra tocada entra na frase e é falada. As palavras principais ficam sempre no mesmo lugar, " +
                    "para a criança aprender onde cada uma está.",
                target = { gridCell(0) },
                setup = { tutorialScreen(1, false) },
            ),
            TutorialOverlay.Step(
                "Pastas 📁",
                "Botões com 📁 são pastas: Comidas, Sentimentos, Lugares, Pessoas e Brinquedos. Ao tocar, a pasta abre mais palavras. " +
                    "Depois de escolher uma palavra, o app volta sozinho para o início. O botão ⬅ Voltar também volta.",
                target = { phraseCards.indexOfFirst { it?.isFolder == true }.takeIf { it >= 0 }?.let { gridCell(it) } ?: grid },
                setup = { tutorialScreen(1, false) },
            ),
            TutorialOverlay.Step(
                "A frase montada",
                "As palavras escolhidas aparecem nesta faixa.\n${if (compact) "▶" else "▶ Falar"}: fala a frase inteira (tocar na faixa também fala).\n" +
                    "⌫ apaga a última palavra.\n🗑 apaga a frase toda.",
                target = { sentenceRow },
                setup = { tutorialScreen(1, false, demoSentence = true) },
            ),
            TutorialOverlay.Step(
                "Modo edição: segure o 🔒",
                "Para mudar os botões, segure o cadeado 🔒 por 2 segundos. Um toque rápido não faz nada, então a criança não muda " +
                    "nada sem querer. Fora do modo edição, o botão Voltar do aparelho também não fecha o app.",
                target = { lockButton },
                setup = { tutorialScreen(0, false) },
            ),
            TutorialOverlay.Step(
                "Editar um botão ✏️",
                "No modo edição, toque num botão para abrir o editor. Lá você muda o texto do botão e o que ele vai falar " +
                    "(ex.: o botão \"Água\" pode falar \"Quero água\").",
                target = { gridCell(0) },
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "Criar um botão ＋",
                "As casas com ＋ estão vazias. Toque numa delas para criar um botão novo. Na aba Frases, o botão novo também pode " +
                    "virar uma pasta 📁.",
                target = { (buttonCards.indexOfFirst { it == null }.takeIf { it >= 0 } ?: buttonCards.size).let { gridCell(it) } },
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "Imagem, cor e voz 🎨",
                "No editor de cada botão:\n" +
                    "• Imagem: escolha um emoji, busque um símbolo 🔎 ARASAAC (precisa de internet) ou use uma 🖼️ foto da galeria. " +
                    "Fotos de coisas e pessoas da casa ajudam muito.\n" +
                    "• Cor: toque numa bolinha.\n" +
                    "• Som: 🎤 Gravar minha voz troca a voz do aparelho pela sua. ▶ Ouvir testa como vai ficar.",
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "Mudar de lugar ou excluir",
                "Também no editor: ◀ ▶ ▲ ▼ trocam o botão de lugar com o vizinho, e 🗑 Excluir apaga o botão. " +
                    "Excluir deixa a casa vazia: os outros botões continuam onde estavam.\n\nToque em Salvar para guardar as mudanças.",
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "📌 Travar app",
                "Fixa a tela: a criança não consegue sair do app nem abrir outros. Para destravar, segure o 🔒 e toque em " +
                    "🔓 Destravar app. Na primeira vez, o Android pode pedir para ativar \"Fixar apps\" nas configurações.",
                target = { pinButton },
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                if (compact) "🔕 Silêncio (sem notificações)" else "🔕 Sem notificações",
                "Liga o Não perturbe só enquanto o app está aberto, para nenhuma notificação atrapalhar. A voz do app continua " +
                    "funcionando. Na primeira vez, o Android pede uma permissão.",
                target = { focusButton },
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "ℹ️ Sobre",
                "Mostra a versão, a privacidade e os créditos. Também tem o botão para ver este tutorial de novo.",
                target = { aboutButton },
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "💌 Sugestões e problemas",
                "Sua opinião ajuda a melhorar o app! Para mandar uma sugestão ou contar um problema (bug), abra o ℹ️ Sobre " +
                    "e toque em ✉️ Sugestões, ou escreva direto para:\n$CONTACT_EMAIL",
                target = { aboutButton },
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "✔ Pronto",
                "Quando terminar de editar, toque em ✔ Pronto. O app volta para o modo da criança.",
                target = { lockButton },
                setup = { tutorialScreen(0, true) },
            ),
            TutorialOverlay.Step(
                "Tudo pronto! 🎉",
                "Dica: comece com poucos botões, os mais usados no dia a dia, e acrescente outros aos poucos. " +
                    "Tudo o que você criar fica salvo só neste aparelho.",
                setup = { tutorialScreen(0, false) },
            ),
        )
        val overlay = TutorialOverlay(this, steps, compact) { _ ->
            settings.edit().putBoolean("tutorialDone", true).apply()
            tutorial?.let { screen.removeView(it) }
            tutorial = null
            tutorialScreen(startTab, false)
        }
        tutorial = overlay
        screen.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlay.start()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            // A grade muda de tamanho quando as barras do sistema somem: recalcula a altura dos botões.
            if (::grid.isInitialized) grid.postDelayed({ relayoutGrid() }, 300)
        }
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
        override fun getCount(): Int {
            val cols = gridCols()
            val base = cols * gridRows()
            val used = offset + cards.indexOfLast { it != null } + 1 + if (editMode) 1 else 0
            val rounded = ((used + cols - 1) / cols) * cols
            return max(base, rounded)
        }
        override fun getItem(position: Int): Any? = cards.getOrNull(position - offset)
        override fun getItemId(position: Int) = position.toLong()
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) =
            editMode || (offset == 1 && position == 0) || cards.getOrNull(position - offset) != null

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val h = if (cardHeight > 0) cardHeight else dp(240)
            val frame = FrameLayout(this@MainActivity)
            frame.layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)
            val corner = dp(if (tab == 1) 22 else 28).toFloat()

            if (offset == 1 && position == 0) {
                frame.background = rounded(Color.parseColor("#CFD8DC"), corner, Color.parseColor("#78909C"), dp(3))
                frame.addView(TextView(this@MainActivity).apply {
                    text = android.text.SpannableString("⬅\nVoltar").apply {
                        setSpan(android.text.style.RelativeSizeSpan(2.2f), 0, 1, 0)
                    }
                    gravity = Gravity.CENTER
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#263238"))
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, h * 0.16f)
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                return frame
            }

            val card = cards.getOrNull(position - offset)
            if (card == null) {
                if (!editMode) return frame // casa vazia: guarda o lugar sem mostrar nada
                frame.background = rounded(Color.parseColor("#FFFDF7"), corner, Color.parseColor("#BCAAA4"), dp(3), dashed = true)
                frame.addView(TextView(this@MainActivity).apply {
                    text = "＋"
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#A1887F"))
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, h * 0.3f)
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                return frame
            }

            frame.background = rounded(card.color, corner, darker(card.color), dp(if (card.isFolder) 5 else 3))
            frame.elevation = dp(3).toFloat()

            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                if (compact) setPadding(dp(4), dp(4), dp(4), dp(4)) else setPadding(dp(10), dp(10), dp(10), dp(8))
            }
            col.addView(visualFor(card.id, card.emoji, h), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            col.addView(TextView(this@MainActivity).apply {
                text = card.label
                gravity = Gravity.CENTER
                maxLines = 1
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#212121"))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, h * (if (compact && tab == 1) 0.17f else 0.14f))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            frame.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

            if (card.isFolder) {
                frame.addView(TextView(this@MainActivity).apply {
                    text = "📁"
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, h * 0.15f)
                    setPadding(dp(6), dp(2), dp(6), dp(2))
                    background = rounded(Color.WHITE, dp(12).toFloat(), Color.parseColor("#9575CD"), dp(2))
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                    setMargins(dp(8), dp(8), 0, 0)
                })
            }

            if (editMode) {
                frame.addView(TextView(this@MainActivity).apply {
                    text = "✏️"
                    textSize = spc(26f, 14f)
                    if (compact) setPadding(dp(4), dp(2), dp(4), dp(2)) else setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = rounded(Color.WHITE, dp(18).toFloat())
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
                    setMargins(dpc(8, 4), dpc(8, 4), dpc(8, 4), dpc(8, 4))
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
            Toast.makeText(this, "Ative \"Fixar apps\" nas configurações de segurança do aparelho e tente de novo", Toast.LENGTH_LONG).show()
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
            Toast.makeText(this, "Encontre \"Te Entendo\" na lista e permita o acesso ao Não perturbe", Toast.LENGTH_LONG).show()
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

    private inner class Editor(private val original: Card?, private var slot: Int) {
        private val id = original?.id ?: UUID.randomUUID().toString()
        private var emoji = original?.emoji ?: ""
        private var color = original?.color ?: Palette.colors[slot % Palette.colors.size]
        private var makeFolder = false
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
                setPadding(dpc(24, 12), dp(8), dpc(24, 12), dp(8))
            }

            // Pré-visualização + texto
            val head = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            preview = FrameLayout(this@MainActivity)
            head.addView(preview, LinearLayout.LayoutParams(dpc(170, 96), dpc(170, 96)))
            val texts = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpc(20, 12), 0, 0, 0)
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
            removePhotoButton = button("Remover foto") {
                store.tempImageFile(id).delete()
                imageState = FileState.REMOVED
                refreshPreview()
            }
            val imgButtons = listOf(
                button("🔎 Símbolos ARASAAC") { openSymbolSearch() },
                button("🖼️ Foto da galeria") {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), REQ_IMAGE)
                },
                removePhotoButton,
            )
            if (compact) {
                content.addView(imgRow)
                content.addView(buttonRows(imgButtons))
            } else {
                imgButtons.forEach { imgRow.addView(it) }
                content.addView(imgRow)
            }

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
            content.addView(TextView(this@MainActivity).apply {
                text = ARASAAC_CREDIT
                textSize = 12f
                setTextColor(Color.GRAY)
            })

            // Cor
            content.addView(section("Cor"))
            colorRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            content.addView(HorizontalScrollView(this@MainActivity).apply { addView(colorRow) })
            refreshColors()

            // Som
            content.addView(section("Som"))
            audioStatus = TextView(this@MainActivity).apply { textSize = 16f; setTextColor(Color.DKGRAY) }
            content.addView(audioStatus)
            recordButton = button("🎤 Gravar minha voz") { toggleRecording() }
            content.addView(buttonRows(listOf(
                button("▶ Ouvir") { previewSound() },
                recordButton,
                button("Apagar gravação") {
                    stopRecording(keep = false)
                    store.tempAudioFile(id).delete()
                    audioState = FileState.REMOVED
                    refreshAudio()
                },
            )))

            // Pasta (só na aba Frases, no primeiro nível)
            if (original == null && tab == 1 && folderPath.isEmpty()) {
                content.addView(section("Pasta"))
                content.addView(android.widget.CheckBox(this@MainActivity).apply {
                    text = "📁 Isto é uma pasta (ex.: Comidas) — ao tocar, abre outras palavras"
                    textSize = 17f
                    setOnCheckedChangeListener { _, checked -> makeFolder = checked }
                })
            }
            if (original?.isFolder == true) {
                content.addView(section("Pasta"))
                content.addView(button("📂 Abrir pasta para editar as palavras dela") {
                    dialog.dismiss()
                    openFolder(original)
                })
            }

            // Posição: cada botão tem sua casa; mover troca de lugar com a casa vizinha
            if (original != null) {
                content.addView(section("Posição (troca de lugar com o vizinho)"))
                content.addView(buttonRows(listOf(
                    button("◀ Esquerda") { move(-1) },
                    button("Direita ▶") { move(+1) },
                    button("▲ Cima") { move(-gridCols()) },
                    button("Baixo ▼") { move(+gridCols()) },
                )))
            }

            refreshPreview()
            refreshAudio()

            val builder = AlertDialog.Builder(this@MainActivity)
                .setTitle(when {
                    original == null -> "Novo botão"
                    original.isFolder -> "Editar pasta"
                    else -> "Editar botão"
                })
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
            dialog.window?.setLayout((resources.displayMetrics.widthPixels * (if (compact) 0.95 else 0.8)).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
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
                else -> "Usa a voz do aparelho (leitor de texto)"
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
            val list = cards
            val from = list.indexOfFirst { it === card }
            val to = from + delta
            // Dentro de uma pasta a primeira casa é o "Voltar".
            if (from < 0 || to < 0 || (delta == -1 && (to + offset) % gridCols() == gridCols() - 1) ||
                (delta == 1 && (to + offset) % gridCols() == 0)) return
            while (list.size <= to) list.add(null)
            list[from] = list[to]
            list[to] = card
            slot = to
            saveCards()
            relayoutGrid()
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
                val list = cards
                while (list.size <= slot) list.add(null)
                list[slot] = Card(
                    id = id, label = text, phrase = phrase, emoji = emoji,
                    color = if (makeFolder && original == null && color == Palette.colors[slot % Palette.colors.size]) Palette.PASTA else color,
                    children = if (makeFolder) mutableListOf() else null,
                )
            }
            saveCards()
            relayoutGrid()
            refreshSentence()
            dialog.dismiss()
        }

        private fun confirmDelete() {
            val card = original ?: return
            AlertDialog.Builder(this@MainActivity)
                .setMessage(if (card.isFolder) "Excluir a pasta \"${card.label}\" e todas as palavras dentro dela?" else "Excluir o botão \"${card.label}\"?")
                .setPositiveButton("Excluir") { _, _ ->
                    stopRecording(keep = false)
                    val list = cards
                    val i = list.indexOfFirst { it === card }
                    if (i >= 0) list[i] = null // a casa fica vazia; os outros botões não mudam de lugar
                    val gone = mutableSetOf<String>()
                    fun collect(c: Card) { gone.add(c.id); c.children?.filterNotNull()?.forEach { collect(it) } }
                    collect(card)
                    if (sentence.removeAll { it.id in gone }) refreshSentence()
                    store.deleteFiles(card)
                    bitmapCache.clear()
                    saveCards()
                    relayoutGrid()
                    dialog.dismiss()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        /** Searches ARASAAC (needs internet) and uses the chosen pictogram as this button's picture. */
        private fun openSymbolSearch() {
            val box = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpc(20, 12), dp(8), dpc(20, 12), dp(8))
            }
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val query = EditText(this@MainActivity).apply {
                setText(labelInput.text.toString().trim())
                hint = "Palavra (ex.: água)"
                textSize = 20f
                inputType = InputType.TYPE_CLASS_TEXT
            }
            row.addView(query, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val status = TextView(this@MainActivity).apply { textSize = 15f; setTextColor(Color.DKGRAY) }
            val ids = mutableListOf<Int>()
            val thumbs = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()
            val results = GridView(this@MainActivity).apply {
                numColumns = if (compact) 3 else 5
                horizontalSpacing = dp(8)
                verticalSpacing = dp(8)
                stretchMode = GridView.STRETCH_COLUMN_WIDTH
            }
            val gridAdapter = object : BaseAdapter() {
                override fun getCount() = ids.size
                override fun getItem(p: Int) = ids[p]
                override fun getItemId(p: Int) = ids[p].toLong()
                override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View {
                    val iv = (convertView as? ImageView) ?: ImageView(this@MainActivity).apply {
                        layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpc(130, 96))
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setPadding(dp(6), dp(6), dp(6), dp(6))
                        background = rounded(Color.WHITE, dp(12).toFloat(), Color.parseColor("#E0E0E0"))
                    }
                    iv.setImageBitmap(thumbs[ids[p]])
                    return iv
                }
            }
            results.adapter = gridAdapter
            val pool = java.util.concurrent.Executors.newFixedThreadPool(3)
            var searchId = 0

            fun search() {
                val q = query.text.toString().trim()
                if (q.isEmpty()) return
                val mine = ++searchId
                status.text = "Buscando…"
                ids.clear(); gridAdapter.notifyDataSetChanged()
                pool.execute {
                    val found = runCatching {
                        val enc = java.net.URLEncoder.encode(q.lowercase(), "UTF-8").replace("+", "%20")
                        val json = httpGet("https://api.arasaac.org/v1/pictograms/br/search/$enc")?.toString(Charsets.UTF_8) ?: "[]"
                        val arr = org.json.JSONArray(json)
                        List(min(arr.length(), 30)) { arr.getJSONObject(it).getInt("_id") }
                    }.getOrNull()
                    runOnUiThread {
                        if (mine != searchId) return@runOnUiThread
                        when {
                            found == null -> status.text = "Sem internet ou o ARASAAC não respondeu. Tente de novo."
                            found.isEmpty() -> status.text = "Nada encontrado para \"$q\". Tente outra palavra."
                            else -> {
                                status.text = "Toque no símbolo para usar"
                                ids.addAll(found); gridAdapter.notifyDataSetChanged()
                                found.forEach { pid ->
                                    pool.execute {
                                        val bytes = httpGet("https://static.arasaac.org/pictograms/$pid/${pid}_300.png")
                                        val bmp = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                                        if (bmp != null) {
                                            thumbs[pid] = bmp
                                            runOnUiThread { if (mine == searchId) gridAdapter.notifyDataSetChanged() }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            row.addView(button("Buscar") { search() })
            box.addView(row)
            box.addView(status)
            box.addView(results, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420)))
            box.addView(TextView(this@MainActivity).apply { text = ARASAAC_CREDIT; textSize = 12f; setTextColor(Color.GRAY) })

            val searchDialog = AlertDialog.Builder(this@MainActivity)
                .setTitle("Símbolos ARASAAC")
                .setView(box)
                .setNegativeButton("Fechar", null)
                .create()
            results.setOnItemClickListener { _, _, p, _ ->
                val pid = ids[p]
                status.text = "Baixando…"
                pool.execute {
                    val bytes = httpGet("https://static.arasaac.org/pictograms/$pid/${pid}_500.png")
                    val ok = bytes != null && BitmapFactory.decodeByteArray(bytes, 0, bytes.size) != null &&
                        runCatching { store.tempImageFile(id).writeBytes(bytes) }.isSuccess
                    runOnUiThread {
                        if (ok) {
                            bitmapCache.remove(store.tempImageFile(id).absolutePath)
                            imageState = FileState.NEW
                            refreshPreview()
                            searchDialog.dismiss()
                        } else {
                            status.text = "Não consegui baixar esse símbolo. Tente de novo."
                        }
                    }
                }
            }
            searchDialog.setOnDismissListener { pool.shutdown(); hideSystemBars() }
            searchDialog.show()
            searchDialog.window?.setLayout((resources.displayMetrics.widthPixels * (if (compact) 0.95 else 0.75)).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            search()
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

    /** Botões lado a lado no tablet; no celular, de dois em dois para caber na largura. */
    private fun buttonRows(buttons: List<View>): View {
        if (!compact) return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            buttons.forEach { addView(it) }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            buttons.chunked(2).forEach { pair ->
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    pair.forEach { addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
                })
            }
        }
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

    private fun httpGet(url: String): ByteArray? = try {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        try {
            if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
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
        // PNG keeps transparency (symbols, drawings); photos stay JPEG.
        dest.outputStream().use { out.compress(if (out.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it) }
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
        private const val ARASAAC_CREDIT = "Símbolos: Sergio Palao. Origem: ARASAAC (arasaac.org). Licença: CC BY-NC-SA. Propriedade: Governo de Aragão (Espanha)."
        const val PRIVACY_URL = "https://github.com/rcjrpaulo/TeEntendo/blob/main/PRIVACIDADE.md"
        const val SOURCE_URL = "https://github.com/rcjrpaulo/TeEntendo"
        const val CONTACT_EMAIL = "paulocardosodeveloper@gmail.com"
        private const val REQ_IMAGE = 10
        private const val REQ_MIC = 11
        private val EMOJIS = listOf(
            "👍", "✋", "🚽", "🤕", "😴", "🚪", "🏠", "💧", "🥛", "🍎", "🍌", "🍞", "🍪", "🍕", "🍽️",
            "😀", "😢", "😡", "😨", "🤗", "🥵", "🥶", "🤒", "🩹", "🛁", "🪥", "👕", "📺", "📱", "🎵",
            "🧸", "⚽", "🚗", "🌳", "🐶", "👩", "👨", "👵", "👴", "❤️", "🙏", "➕", "⏸️", "🔁",
        )
    }
}
