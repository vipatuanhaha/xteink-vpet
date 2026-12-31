package com.xteink.vpet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

class PetView(
    context: Context,
    private val onAction: (String) -> Unit
) : View(context) {

    var state: CareState = CareState()
    var showModeBar: Boolean = false
    var infoDrawerOpen: Boolean = false
    var infoTabSlot: Char = 'A'
    var selectedCampVit: VitType = VitType.PWR
    var evoHintText: String = "EVO: --"

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L

    private val dockLabels = listOf(
        "FEED", "CLEAN", "MED", "TRAIN",
        "BATTLE", "SLEEP", "EVO", "REFRESH"
    )
    private val dockRects = List(8) { RectF() }
    private val modeRects = List(3) { RectF() }
    private val campRects = List(3) { RectF() }
    private val vitCycleRect = RectF()
    private val campVitUseRect = RectF()
    private val campExitRect = RectF()
    private val campAbandonRect = RectF()
    private val tabRects = Pair(RectF(), RectF())
    private val closeInfoRect = RectF()

    private val bgPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val fgPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = false
    }
    private val textPaint = Paint().apply {
        color = Color.BLACK
        textSize = 22f
        isAntiAlias = false
    }
    private val smallPaint = Paint().apply {
        color = Color.BLACK
        textSize = 18f
        isAntiAlias = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val topH = 44f
        val dockH = 64f
        val hasCamp = state.towerActive && state.towerCampOpen
        val extraBottom = if (hasCamp) 106f else 58f
        val laneTop = topH + 16f
        val laneBottom = (h - dockH - extraBottom).coerceAtLeast(laneTop + 70f)
        val laneY = (laneTop + laneBottom) * 0.5f

        drawTopBar(canvas, w, topH)
        drawLane(canvas, w, laneY, state.pets['A'], state.pets['B'])
        drawNoteLine(canvas, laneBottom + 6f)

        if (hasCamp) {
            drawCampBar(canvas, w, laneBottom + 28f)
            drawCampVitAndExitBar(canvas, w, laneBottom + 68f)
        } else if (showModeBar) {
            drawModeBar(canvas, w, laneBottom + 28f)
        }

        drawDock(canvas, w, h, dockH)

        if (infoDrawerOpen) {
            drawInfoDrawer(canvas, w, h)
        }
    }

    private fun drawTopBar(canvas: Canvas, w: Float, topH: Float) {
        val active = state.pets[state.activeSlot]
        val lv = active?.lv ?: 1
        val vitSum = state.vitStock.values.sum().coerceAtMost(999)
        val left = "[${state.activeSlot}] LV:$lv RK:${state.rankTier()}(${state.rankPoints})"
        val right = "FL:${state.towerFloor}/${state.towerBestFloor} V:$vitSum"
        canvas.drawLine(0f, topH, w, topH, strokePaint)
        canvas.drawText(left, 12f, 30f, textPaint)
        val rw = smallPaint.measureText(right)
        canvas.drawText(right, w - rw - 12f, 29f, smallPaint)
    }

    private fun drawLane(canvas: Canvas, w: Float, laneY: Float, a: PetSlot?, b: PetSlot?) {
        canvas.drawLine(12f, laneY + 34f, w - 12f, laneY + 34f, strokePaint)
        listOfNotNull(a, b).forEach { pet ->
            val cx = (pet.xNorm * w).coerceIn(48f, w - 48f)
            val box = RectF(cx - 32f, laneY - 28f, cx + 32f, laneY + 32f)
            canvas.drawRect(box, strokePaint)

            val tag = if (pet.slot == state.activeSlot) "*${pet.slot}" else "${pet.slot}"
            val dirMark = if (pet.dir > 0) ">" else "<"
            canvas.drawText(tag, box.left + 6f, box.top + 22f, smallPaint)
            canvas.drawText(dirMark, box.right - 20f, box.top + 22f, smallPaint)

            val flag = when {
                pet.injured -> "INJ"
                pet.sick -> "SCK"
                pet.manualSleep -> "ZZZ"
                else -> pet.speciesId.take(4).uppercase()
            }
            canvas.drawText(flag, box.left + 6f, box.bottom - 8f, smallPaint)

            repeat(pet.poopCount.coerceAtMost(4)) { idx ->
                val px = (box.right + 12f + idx * 16f).coerceAtMost(w - 20f)
                canvas.drawRect(px, laneY + 18f, px + 10f, laneY + 32f, fgPaint)
            }
        }
    }

    private fun drawNoteLine(canvas: Canvas, y: Float) {
        canvas.drawText(state.lastNote.take(54), 12f, y + 18f, smallPaint)
    }

    private fun drawModeBar(canvas: Canvas, w: Float, y: Float) {
        val labels = listOf("VS TEAM", "VS WILD", "TOWER")
        val gap = 8f
        val bw = (w - gap * 4) / 3f
        labels.forEachIndexed { i, label ->
            val r = modeRects[i]
            val l = gap + i * (bw + gap)
            r.set(l, y, l + bw, y + 36f)
            canvas.drawRect(r, strokePaint)
            val tw = smallPaint.measureText(label)
            canvas.drawText(label, r.centerX() - tw * 0.5f, r.centerY() + 6f, smallPaint)
        }
    }

    private fun drawCampBar(canvas: Canvas, w: Float, y: Float) {
        val used = state.towerCampUsed
        val labels = listOf(
            "F ${used.feed}/3",
            "M ${used.med}/3",
            "NEXT FL${state.towerFloor}"
        )
        val gap = 8f
        val bw = (w - gap * 4) / 3f
        labels.forEachIndexed { i, label ->
            val r = campRects[i]
            val l = gap + i * (bw + gap)
            r.set(l, y, l + bw, y + 36f)
            canvas.drawRect(r, strokePaint)
            val tw = smallPaint.measureText(label)
            canvas.drawText(label, r.centerX() - tw * 0.5f, r.centerY() + 6f, smallPaint)
        }
    }

    private fun drawCampVitAndExitBar(canvas: Canvas, w: Float, y: Float) {
        val stock = state.vitStock[selectedCampVit] ?: 0
        val used = state.towerCampUsed.vit[selectedCampVit] ?: 0
        val gap = 6f
        val bw = (w - gap * 5) / 4f

        vitCycleRect.set(gap, y, gap + bw, y + 32f)
        campVitUseRect.set(gap * 2 + bw, y, gap * 2 + bw * 2, y + 32f)
        campExitRect.set(gap * 3 + bw * 2, y, gap * 3 + bw * 3, y + 32f)
        campAbandonRect.set(gap * 4 + bw * 3, y, gap * 4 + bw * 4, y + 32f)

        fun box(r: RectF, txt: String) {
            canvas.drawRect(r, strokePaint)
            val tw = smallPaint.measureText(txt)
            canvas.drawText(txt, r.centerX() - tw * 0.5f, r.centerY() + 6f, smallPaint)
        }

        box(vitCycleRect, "V-${selectedCampVit.name.first()}:$stock")
        box(campVitUseRect, "USE $used/3")
        box(campExitRect, "SAVE")
        box(campAbandonRect, "RESET")
    }

    private fun drawDock(canvas: Canvas, w: Float, h: Float, dockH: Float) {
        val top = h - dockH
        canvas.drawLine(0f, top, w, top, strokePaint)
        val bw = w / 8f
        dockLabels.forEachIndexed { i, label ->
            val r = dockRects[i]
            r.set(i * bw, top, (i + 1) * bw, h)
            canvas.drawRect(r, strokePaint)
            val shortLbl = label.take(4)
            val tw = smallPaint.measureText(shortLbl)
            canvas.drawText(shortLbl, r.centerX() - tw * 0.5f, r.centerY() + 6f, smallPaint)
        }
    }

    private fun drawInfoDrawer(canvas: Canvas, w: Float, h: Float) {
        val drawerW = (w * 0.78f).coerceAtLeast(320f)
        canvas.drawRect(0f, 0f, drawerW, h, bgPaint)
        canvas.drawRect(0f, 0f, drawerW, h, strokePaint)

        tabRects.first.set(16f, 14f, 86f, 52f)
        tabRects.second.set(96f, 14f, 166f, 52f)
        closeInfoRect.set(drawerW - 96f, 14f, drawerW - 16f, 52f)

        drawTab(canvas, tabRects.first, "[A]", infoTabSlot == 'A')
        drawTab(canvas, tabRects.second, "[B]", infoTabSlot == 'B')
        canvas.drawRect(closeInfoRect, strokePaint)
        canvas.drawText("CLOSE", closeInfoRect.left + 12f, 39f, smallPaint)

        val pet = state.pets[infoTabSlot] ?: return
        var y = 84f
        fun say(s: String) {
            canvas.drawText(s, 18f, y, smallPaint)
            y += 28f
        }
        say("SPECIES: ${pet.speciesId.uppercase()}  LV:${pet.lv}  EXP:${pet.exp}/${pet.needExp()}")
        say("AGE:${pet.ageSec / 60}m  WINS:${pet.wins}  TRN:${pet.trainCount}  HGR:${pet.hunger}%")
        say("PWR:${pet.pwr} SPD:${pet.spd} DEF:${pet.def} HP:${pet.hp} LUC:${pet.luc} CAL:${pet.cal}")

        val v = state.vitStock
        say("VIT(99): P:${v[VitType.PWR]} S:${v[VitType.SPD]} D:${v[VitType.DEF]} H:${v[VitType.HP]} L:${v[VitType.LUC]} C:${v[VitType.CAL]}")
        say("TOWER WK:${state.towerWeekKey}  CLAIMED:${state.towerClaimedFloors.size}")
        say(evoHintText)
    }

    private fun drawTab(canvas: Canvas, r: RectF, label: String, selected: Boolean) {
        if (selected) canvas.drawRect(r, fgPaint) else canvas.drawRect(r, strokePaint)
        val p = Paint(smallPaint).apply { color = if (selected) Color.WHITE else Color.BLACK }
        canvas.drawText(label, r.left + 18f, r.centerY() + 6f, p)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downTime = event.eventTime
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                val dt = event.eventTime - downTime

                if (!infoDrawerOpen && downX < 48f && dx > 70f && abs(dy) < 60f) {
                    infoDrawerOpen = true
                    invalidate()
                    return true
                }

                if (infoDrawerOpen) {
                    when {
                        tabRects.first.contains(event.x, event.y) -> {
                            infoTabSlot = 'A'
                            state.activeSlot = 'A'
                            invalidate()
                        }
                        tabRects.second.contains(event.x, event.y) -> {
                            infoTabSlot = 'B'
                            state.activeSlot = 'B'
                            invalidate()
                        }
                        closeInfoRect.contains(event.x, event.y) || dx < -70f -> {
                            infoDrawerOpen = false
                            invalidate()
                        }
                    }
                    return true
                }

                if (dt < 500L && abs(dx) < 28f && abs(dy) < 28f) {
                    if (state.towerActive && state.towerCampOpen) {
                        when {
                            campRects[0].contains(event.x, event.y) -> {
                                onAction("CAMP_FEED")
                                return true
                            }
                            campRects[1].contains(event.x, event.y) -> {
                                onAction("CAMP_MED")
                                return true
                            }
                            campRects[2].contains(event.x, event.y) -> {
                                onAction("CAMP_NEXT")
                                return true
                            }
                            vitCycleRect.contains(event.x, event.y) -> {
                                onAction("CAMP_VIT_NEXT")
                                return true
                            }
                            campVitUseRect.contains(event.x, event.y) -> {
                                onAction("CAMP_VIT_USE")
                                return true
                            }
                            campExitRect.contains(event.x, event.y) -> {
                                onAction("CAMP_SAVE")
                                return true
                            }
                            campAbandonRect.contains(event.x, event.y) -> {
                                onAction("CAMP_ABANDON")
                                return true
                            }
                        }
                    } else if (showModeBar) {
                        when {
                            modeRects[0].contains(event.x, event.y) -> {
                                onAction("MODE_TEAM")
                                return true
                            }
                            modeRects[1].contains(event.x, event.y) -> {
                                onAction("MODE_WILD")
                                return true
                            }
                            modeRects[2].contains(event.x, event.y) -> {
                                onAction("MODE_TOWER")
                                return true
                            }
                        }
                    }

                    dockRects.forEachIndexed { idx, r ->
                        if (r.contains(event.x, event.y)) {
                            onAction(dockLabels[idx])
                            return true
                        }
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }
}
