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
    private var statusText = "Botamon | EXP 0"
    private var onAction: ((String) -> Unit)? = null

    private val bgPaint = Paint().apply { color = Color.WHITE }
    private val inkPaint = Paint().apply {
        color = Color.BLACK
        isAntiAlias = false
        strokeWidth = 4f
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val textPaint = Paint().apply {
        color = Color.BLACK
        textSize = 36f
        isAntiAlias = true
    }

    private val btnFeed = RectF()
    private val btnSleep = RectF()
    private val btnEvolve = RectF()

    fun setOnActionListener(listener: (String) -> Unit) {
        onAction = listener
    }

    fun render(rows: List<String>, sleeping: Boolean, status: String) {
        this.rows = rows
        this.sleeping = sleeping
        this.statusText = status
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val barH = 120f
        val pad = 16f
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

        // Dòng trạng thái trên cùng
        canvas.drawText(statusText, 24f, 64f, textPaint)

        // Vùng vẽ quái (chừa chỗ cho thanh nút ở đáy)
        val petAreaBottom = height - 160f
        val petAreaTop = 96f
        if (rows.isNotEmpty()) {
            val cols = rows.maxOf { it.length }.coerceAtLeast(1)
            val availH = (petAreaBottom - petAreaTop).coerceAtLeast(1f)
            val cell = minOf((width - 48f) / cols.toFloat(), availH / rows.size.toFloat())
            val offsetX = (width - cols * cell) / 2f
            val offsetY = petAreaTop + (availH - rows.size * cell) / 2f

            rows.forEachIndexed { r, line ->
                line.forEachIndexed { c, ch ->
                    if (ch == '#') {
                        canvas.drawRect(
                            offsetX + c * cell,
                            offsetY + r * cell,
                            offsetX + (c + 1) * cell,
                            offsetY + (r + 1) * cell,
                            inkPaint
                        )
                    }
                }
            }
        }

        if (sleeping) {
            textPaint.textSize = 54f
            canvas.drawText("Zzz", width - 140f, 150f, textPaint)
            textPaint.textSize = 36f
        }

        drawButton(canvas, btnFeed, "FEED")
        drawButton(canvas, btnSleep, if (sleeping) "WAKE" else "SLEEP")
        drawButton(canvas, btnEvolve, "EVOLVE")
    }

    private fun drawButton(canvas: Canvas, rect: RectF, label: String) {
        canvas.drawRect(rect, bgPaint)
        canvas.drawRect(rect, borderPaint)
        val textW = textPaint.measureText(label)
        val tx = rect.centerX() - textW / 2f
        val ty = rect.centerY() + 12f
        canvas.drawText(label, tx, ty, textPaint)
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
            return true
        }
        return true
    }
}
