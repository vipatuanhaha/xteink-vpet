package com.xteink.vpet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class PetView(context: Context) : View(context) {
    private var rows: List<String> = emptyList()
    private var sleeping = false
    private val paint = Paint().apply {
        color = Color.BLACK
        isAntiAlias = false
    }

    fun show(rows: List<String>, sleeping: Boolean) {
        this.rows = rows
        this.sleeping = sleeping
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.WHITE)
        if (rows.isEmpty()) return
        val cols = rows.maxOf { it.length }.coerceAtLeast(1)
        val cell = minOf(width / cols.toFloat(), height / rows.size.toFloat())
        val offsetX = (width - cols * cell) / 2f
        val offsetY = (height - rows.size * cell) / 2f
        rows.forEachIndexed { r, line ->
            line.forEachIndexed { c, ch ->
                if (ch == '#') {
                    canvas.drawRect(
                        offsetX + c * cell,
                        offsetY + r * cell,
                        offsetX + (c + 1) * cell,
                        offsetY + (r + 1) * cell,
                        paint
                    )
                }
            }
        }
        if (sleeping) {
            paint.textSize = 48f
            canvas.drawText("Zzz", width - 120f, 90f, paint)
        }
    }
}
