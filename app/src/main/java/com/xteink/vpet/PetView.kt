package com.xteink.vpet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

class PetView(context: Context) : View(context) {
    private var rows: List<String> = emptyList()
    private var sleeping = false
    private var sick = false
    private var waste = 0
    private var statusText = "Botamon | BABY | D40"
    private var noteText = ""
    private var offsetX = 24f
    private var offsetY = 84f
    private var cellSize = 10f
    private var onAction: ((String) -> Unit)? = null

    private val bgPaint = Paint().apply { color = Color.WHITE }
    private val inkPaint = Paint().apply {
        color = Color.BLACK
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    private val statusPaint = Paint().apply {
        color = Color.BLACK
        textSize = 24f
        isAntiAlias = true
    }
    private val btnPaint = Paint().apply {
        color = Color.BLACK
        textSize = 22f
        isFakeBoldText = true
        isAntiAlias = true
    }
    private val badgePaint = Paint().apply {
        color = Color.BLACK
        textSize = 26f
        isFakeBoldText = true
        isAntiAlias = true
    }

    private val btnFeed = RectF()
    private val btnClean = RectF()
    private val btnSleep = RectF()
    private val btnEvolve = RectF()
    private val btnClear = RectF()

    fun setOnActionListener(listener: (String) -> Unit) {
        onAction = listener
    }

    fun getPetBounds(): Pair<Float, Float> {
        val cols = rows.maxOfOrNull { it.length } ?: 8
        val rCount = rows.size.coerceAtLeast(8)
        return Pair(cols * cellSize, rCount * cellSize)
    }

    fun render(
        rows: List<String>,
        sleeping: Boolean,
        sick: Boolean,
        waste: Int,
        status: String,
        note: String,
        posX: Float,
        posY: Float
    ) {
        this.rows = rows
        this.sleeping = sleeping
        this.sick = sick
        this.waste = waste
        this.statusText = status
        this.noteText = note
        this.offsetX = posX
        this.offsetY = posY
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cellSize = (minOf(w, h) / 34f).coerceIn(7f, 18f)

        val barH = 52f
        val pad = 6f
        val top = h - barH - pad
        val bottom = h - pad
        val count = 5
        val btnW = (w - pad * (count + 1)) / count.toFloat()

        fun rectAt(i: Int): RectF {
            val left = pad + i * (btnW + pad)
            return RectF(left, top, left + btnW, bottom)
        }

        btnFeed.set(rectAt(0))
        btnClean.set(rectAt(1))
        btnSleep.set(rectAt(2))
        btnEvolve.set(rectAt(3))
        btnClear.set(rectAt(4))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Dòng trạng thái gọn ở trên, không viền
        canvas.drawText(statusText, 10f, 32f, statusPaint)
        if (noteText.isNotEmpty()) {
            canvas.drawText(noteText, 10f, 60f, statusPaint)
        }

        // Vẽ quái
        if (rows.isNotEmpty()) {
            rows.forEachIndexed { r, line ->
                line.forEachIndexed { c, ch ->
                    if (ch == '#') {
                        canvas.drawRect(
                            offsetX + c * cellSize,
                            offsetY + r * cellSize,
                            offsetX + (c + 1) * cellSize,
                            offsetY + (r + 1) * cellSize,
                            inkPaint
                        )
                    }
                }
            }
        }

        val (pw, _) = getPetBounds()
        val tagX = (offsetX + pw + 8f).coerceAtMost(width - 96f)
        if (sleeping) {
            canvas.drawText("Zzz", tagX, offsetY + 26f, badgePaint)
        }
        if (sick) {
            canvas.drawText("SICK", tagX, offsetY + 56f, badgePaint)
        }
        if (waste > 0) {
            canvas.drawText("W:$waste", 12f, height - 74f, badgePaint)
        }

        // 5 nút chữ đậm sát đáy, không viền
        drawLabel(canvas, btnFeed, "FEED")
        drawLabel(canvas, btnClean, "CLEAN")
        drawLabel(canvas, btnSleep, if (sleeping) "WAKE" else "SLP")
        drawLabel(canvas, btnEvolve, "EVO")
        drawLabel(canvas, btnClear, "CLR")
    }

    private fun drawLabel(canvas: Canvas, rect: RectF, label: String) {
        val tw = btnPaint.measureText(label)
        val tx = rect.centerX() - tw / 2f
        val ty = rect.centerY() + 8f
        canvas.drawText(label, tx, ty, btnPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            when {
                btnFeed.contains(x, y) -> onAction?.invoke("feed")
                btnClean.contains(x, y) -> onAction?.invoke("clean")
                btnSleep.contains(x, y) -> onAction?.invoke("sleep")
                btnEvolve.contains(x, y) -> onAction?.invoke("evolve")
                btnClear.contains(x, y) -> onAction?.invoke("clear")
                else -> onAction?.invoke("tap")
            }
        }
        return true
    }
}
