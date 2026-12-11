package br.teentendo.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/**
 * Tutorial de primeiro uso: escurece a tela, deixa "aceso" só o pedaço que está sendo explicado
 * e mostra um balão com o texto do passo e os botões Voltar / Próximo / Pular.
 * Cada passo pode preparar a tela antes (trocar de aba, entrar no modo edição...), assim o adulto
 * vê o app de verdade enquanto lê. Os toques ficam bloqueados: nada muda sem querer durante o tutorial.
 */
class TutorialOverlay(
    context: Context,
    private val steps: List<Step>,
    private val compact: Boolean,
    private val onFinish: (completed: Boolean) -> Unit,
) : FrameLayout(context) {

    class Step(
        val title: String,
        val text: String,
        /** O que fica aceso; null = só o balão no meio da tela. */
        val target: () -> View? = { null },
        /** Prepara a tela para este passo (precisa funcionar também ao voltar um passo). */
        val setup: () -> Unit = {},
    )

    private var index = 0
    private val hole = RectF()
    private var hasHole = false
    private val path = Path()
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(205, 20, 12, 8) }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#FFCA28")
        strokeWidth = dp(5).toFloat()
    }
    private val pulse = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 900
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener { invalidate() }
    }

    private val bubble = LinearLayout(context)
    private val counter = TextView(context)
    private val title = TextView(context)
    private val body = TextView(context)
    private val backButton: TextView
    private val nextButton: TextView
    private val skipButton: TextView
    private val placeRunnable = Runnable { place() }

    init {
        setWillNotDraw(false)
        isClickable = true
        isFocusable = true
        contentDescription = "Tutorial"

        bubble.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpc(28, 18), dpc(22, 14), dpc(28, 18), dpc(18, 12))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(24).toFloat()
                setStroke(dp(3), Color.parseColor("#FFCA28"))
            }
            elevation = dp(12).toFloat()
            visibility = View.INVISIBLE
        }
        counter.apply {
            textSize = if (compact) 13f else 16f
            setTextColor(Color.parseColor("#8D6E63"))
            setTypeface(typeface, Typeface.BOLD)
        }
        title.apply {
            textSize = if (compact) 21f else 28f
            setTextColor(Color.parseColor("#3E2723"))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(6))
        }
        body.apply {
            textSize = if (compact) 16f else 21f
            setTextColor(Color.parseColor("#4E342E"))
            setLineSpacing(0f, 1.15f)
        }
        bubble.addView(counter)
        bubble.addView(title)
        bubble.addView(body)

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpc(18, 12), 0, 0)
        }
        skipButton = pill("Pular", null, "#8D6E63") { finish(false) }
        backButton = pill("◀ Voltar", "#EEEEEE", "#3E2723") { if (index > 0) show(index - 1) }
        nextButton = pill("Próximo ▶", "#2E7D32", "#FFFFFF") { next() }
        buttons.addView(skipButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpc(64, 48)))
        buttons.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        buttons.addView(backButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpc(64, 48)).apply { marginEnd = dp(10) })
        buttons.addView(nextButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpc(64, 48)))
        bubble.addView(buttons)

        addView(bubble, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))
        addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) schedulePlace(0)
        }
    }

    fun start() {
        pulse.start()
        show(0)
    }

    /** Volta um passo (usado pelo botão "voltar" do Android). */
    fun previous() {
        if (index > 0) show(index - 1)
    }

    private fun next() {
        if (index < steps.size - 1) show(index + 1) else finish(true)
    }

    private fun finish(completed: Boolean) {
        removeCallbacks(placeRunnable)
        pulse.cancel()
        onFinish(completed)
    }

    private fun show(i: Int) {
        index = i
        val step = steps[i]
        step.setup()
        counter.text = "PASSO ${i + 1} DE ${steps.size}"
        title.text = step.title
        body.text = step.text
        backButton.visibility = if (i == 0) View.GONE else View.VISIBLE
        val last = i == steps.size - 1
        nextButton.text = if (last) "Começar ✔" else "Próximo ▶"
        skipButton.visibility = if (last) View.INVISIBLE else View.VISIBLE
        bubble.contentDescription = "${step.title}. ${step.text}"
        // A tela pode mudar no setup (aba, modo edição): espera ela se acomodar antes de acender o alvo.
        schedulePlace(350)
    }

    private fun schedulePlace(delay: Long) {
        removeCallbacks(placeRunnable)
        postDelayed(placeRunnable, delay)
    }

    private fun place() {
        if (width == 0 || height == 0) return
        val target = steps[index].target()
        hasHole = false
        if (target != null && target.isShown && target.width > 0 && target.height > 0) {
            val me = IntArray(2).also { getLocationInWindow(it) }
            val loc = IntArray(2).also { target.getLocationInWindow(it) }
            val pad = dp(8).toFloat()
            hole.set(
                loc[0] - me[0] - pad, loc[1] - me[1] - pad,
                loc[0] - me[0] + target.width + pad, loc[1] - me[1] + target.height + pad,
            )
            hasHole = true
        }

        val margin = dpc(24, 12)
        val gap = dp(18)
        val bw = min(width - 2 * margin, dp(if (compact) 520 else 640))
        bubble.measure(
            MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height - 2 * margin, MeasureSpec.AT_MOST),
        )
        val bh = bubble.measuredHeight
        val x: Int
        val y: Int
        if (hasHole) {
            x = (hole.centerX() - bw / 2f).toInt().coerceIn(margin, max(margin, width - margin - bw))
            y = when {
                hole.bottom + gap + bh <= height - margin -> (hole.bottom + gap).toInt()
                hole.top - gap - bh >= margin -> (hole.top - gap - bh).toInt()
                else -> height - margin - bh // alvo grande: o balão fica por cima, no rodapé
            }
        } else {
            x = (width - bw) / 2
            y = (height - bh) / 2
        }
        (bubble.layoutParams as LayoutParams).apply {
            width = bw
            leftMargin = x
            topMargin = max(margin, y)
        }
        bubble.requestLayout()
        bubble.visibility = View.VISIBLE
        bubble.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        val r = dp(24).toFloat()
        if (hasHole) path.addRoundRect(hole, r, r, Path.Direction.CW)
        canvas.drawPath(path, scrimPaint)
        if (hasHole) {
            val p = pulse.animatedValue as? Float ?: 0f
            ringPaint.alpha = (140 + 115 * p).toInt()
            val grow = dp(3) * p
            canvas.drawRoundRect(hole.left - grow, hole.top - grow, hole.right + grow, hole.bottom + grow, r + grow, r + grow, ringPaint)
        }
    }

    /** Bloqueia toques fora do balão: durante o tutorial nada no app muda sem querer. */
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    override fun onDetachedFromWindow() {
        pulse.cancel()
        removeCallbacks(placeRunnable)
        super.onDetachedFromWindow()
    }

    private fun pill(text: String, fill: String?, textColor: String, onClick: () -> Unit) = TextView(context).apply {
        this.text = text
        textSize = if (compact) 16f else 20f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.parseColor(textColor))
        setPadding(dpc(26, 16), 0, dpc(26, 16), 0)
        if (fill != null) background = GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            cornerRadius = dp(18).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpc(tablet: Int, phone: Int) = dp(if (compact) phone else tablet)
}
