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
    private var statusText = "Botamon | Fresh | PWR 5"
    private var offsetX = 24f
    private var offsetY = 96f
    private var cellSize = 10f
    private var onAction: ((String) -> Unit)? = null

    private val bgPaint = Paint().apply { color = Color.WHITE }
    private val inkPaint = Paint().apply {
        color = Color.BLACK
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    private val textPaint = Paint().apply {
        color = Color.BLACK
        textSize = 26f
        isAntiAlias = true
    }
    private val btnPaint = Paint().apply {
        color = Color.BLACK
        textSize = 24f
        isFakeBoldText = true
        isAntiAlias = true
    }

    private val btnFeed = RectF()
    private val btnSleep = RectF()
    private val btnEvolve = RectF()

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
        status: String,
        posX: Float,
        posY: Float
    ) {
        this.rows = rows
        this.sleeping = sleeping
        this.statusText = status
        this.offsetX = posX
        this.offsetY = posY
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Thu nhỏ pet để có khoảng trống di chuyển trên E Ink
        cellSize = (minOf(w, h) / 34f).coerceIn(7f, 18f)

        // Thanh nút gọn sát đáy, không viền
        val barH = 56f
        val pad = 8f
        val top = h - barH - pad
        val bottom = h - pad
        val btnW = (w - pad * 4) / 3f

        btnFeed.set(pad, top, pad + btnW, bottom)
        btnSleep.set(pad * 2 + btnW, top, pad * 2 + btnW * 2, bottom)
        btnEvolve.set(pad * 3 + btnW * 2, top, w - pad, bottom)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 1 dòng trạng thái gọn ở trên, không viền
        canvas.drawText(statusText, 12f, 36f, textPaint)

        // Vẽ pet tại vị trí hiện tại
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

        if (sleeping) {
            val zPaint = Paint(btnPaint).apply { textSize = 32f }
            val (pw, _) = getPetBounds()
            canvas.drawText("Zzz", (offsetX + pw + 8f).coerceAtMost(width - 68f), offsetY + 28f, zPaint)
        }

        // Nút chữ đậm, không viền, tiết kiệm diện tích
        drawLabel(canvas, btnFeed, "FEED")
        drawLabel(canvas, btnSleep, if (sleeping) "WAKE" else "SLEEP")
        drawLabel(canvas, btnEvolve, "EVOLVE")
    }

    private fun drawLabel(canvas: Canvas, rect: RectF, label: String) {
        val tw = btnPaint.measureText(label)
        val tx = rect.centerX() - tw / 2f
        val ty = rect.centerY() + 9f
        canvas.drawText(label, tx, ty, btnPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            when {
                btnFeed.contains(x, y) -> onAction?.invoke("feed")
                btnSleep.contains(x, y) -> onAction?.invoke("sleep")
                btnEvolve.contains(x, y) -> onAction?.invoke("evolve")
                else -> onAction?.invoke("tap")
            }
        }
        return true
    }
}
