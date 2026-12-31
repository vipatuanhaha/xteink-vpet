package com.xteink.vpet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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

    var battleBannerText: String? = null
    var battleHitFlash: Boolean = false
    var battleFlashSlot: Char? = null

    var actionFxType: String? = null
    var actionFxSlot: Char? = null
    private var actionFxUntilMs: Long = 0L

    private var animTick = 0
    private val animHandler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val hasActiveFx = actionFxType != null && now < actionFxUntilMs
            if (!hasActiveFx && actionFxType != null) {
                actionFxType = null
                actionFxSlot = null
                battleBannerText = null
                battleHitFlash = false
                battleFlashSlot = null
            }
            animTick = (animTick + 1) and 1
            if (!infoDrawerOpen && !state.pets.values.all { it.manualSleep }) {
                invalidate()
            }
            animHandler.postDelayed(this, if (hasActiveFx) 200L else 850L)
        }
    }

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L

    private val dockActions = listOf(
        "FEED", "CLEAN", "MED", "TRAIN",
        "BATTLE", "SLEEP", "EVO", "REFRESH"
    )
    private val dockShortLabels = listOf(
        "EAT", "CLN", "MED", "TRN",
        "VS", "ZZZ", "EVO", "CLR"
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

    private val spriteCache = mutableMapOf<String, Bitmap?>()
    private val flippedCache = mutableMapOf<String, Bitmap?>()

    private val bgPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val fgPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
        isAntiAlias = false
    }
    private val strokePaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = false
    }
    private val boldStrokePaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = false
    }
    private val bitmapPaint = Paint().apply {
        isFilterBitmap = false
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

    fun triggerActionFx(type: String, slot: Char, durationMs: Long = 700L) {
        actionFxType = type
        actionFxSlot = slot
        actionFxUntilMs = SystemClock.uptimeMillis() + durationMs
        if (type == "VS") {
            battleBannerText = "BATTLE!"
            battleHitFlash = true
            battleFlashSlot = slot
        }
        animHandler.removeCallbacks(animRunnable)
        animHandler.post(animRunnable)
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animHandler.removeCallbacks(animRunnable)
        animHandler.postDelayed(animRunnable, 850L)
    }

    override fun onDetachedFromWindow() {
        animHandler.removeCallbacks(animRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val topH = 44f
        val dockH = 68f
        val hasCamp = state.towerActive && state.towerCampOpen
        val extraBottom = if (hasCamp) 106f else 58f
        val laneTop = topH + 18f
        val laneBottom = (h - dockH - extraBottom).coerceAtLeast(laneTop + 110f)
        val laneY = (laneTop + laneBottom) * 0.5f

        drawTopBar(canvas, w, topH)
        drawLane(canvas, w, laneY, state.pets['A'], state.pets['B'])

        battleBannerText?.let { banner ->
            if (banner.isNotBlank()) drawBattleBanner(canvas, w, laneTop + 8f, banner)
        }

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
        val groundY = laneY + 46f
        canvas.drawLine(12f, groundY, w - 12f, groundY, boldStrokePaint)
        var gx = 20f
        while (gx < w - 16f) {
            canvas.drawRect(gx, groundY + 4f, gx + 6f, groundY + 7f, fgPaint)
            gx += 28f
        }

        listOfNotNull(b, a).forEach { pet ->
            drawPetEntity(canvas, w, groundY, pet)
        }

        if (battleHitFlash && a != null && b != null) {
            val midX = ((a.xNorm + b.xNorm) * 0.5f * w).coerceIn(48f, w - 48f)
            drawHitSpark(canvas, midX, groundY - 46f)
        }
    }

    private fun drawPetEntity(canvas: Canvas, w: Float, groundY: Float, pet: PetSlot) {
        val isActive = pet.slot == state.activeSlot
        val spriteSize = if (isActive) 108f else 96f
        val idleBob = if (!pet.manualSleep && animTick == 1) 4f else 0f
        val fxShift = when {
            actionFxSlot != pet.slot -> 0f
            actionFxType == "TRN" -> if (animTick == 0) 18f * pet.dir else -10f * pet.dir
            actionFxType == "VS" -> (0.5f - pet.xNorm) * w * 0.25f
            else -> 0f
        }
        val cx = (pet.xNorm * w + fxShift).coerceIn(spriteSize * 0.5f + 16f, w - spriteSize * 0.5f - 16f)
        val effGround = groundY - idleBob
        val dst = RectF(
            cx - spriteSize * 0.5f,
            effGround - spriteSize,
            cx + spriteSize * 0.5f,
            effGround
        )

        if (isActive) {
            canvas.drawRect(dst.left - 4f, dst.top - 18f, dst.right + 4f, dst.bottom + 2f, strokePaint)
        }

        val dirArrow = if (pet.dir >= 0) "▶" else "◀"
        canvas.drawText("${pet.slot} $dirArrow", dst.left + 2f, dst.top - 4f, smallPaint)

        val faceRight = pet.dir >= 0
        val bmp = getSpriteBitmap(pet.speciesId, faceRight)
        val flashThis = battleHitFlash && battleFlashSlot == pet.slot

        if (bmp != null) {
            if (flashThis) {
                canvas.drawRect(dst, fgPaint)
            } else {
                canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), dst, bitmapPaint)
            }
        } else {
            drawBlockFallback(canvas, dst, pet, faceRight, flashThis)
        }

        if (actionFxSlot == pet.slot && actionFxType != null) {
            val tag = when (actionFxType) {
                "EAT" -> "NOM!"
                "TRN" -> "POW!"
                "CLN" -> "CLR!"
                "MED" -> "HEAL"
                "EVO" -> "EVO!"
                "VS" -> "HIT!"
                else -> actionFxType
            }
            canvas.drawText(tag ?: "", dst.left, dst.top - 24f, smallPaint)
        }

        val statusTag = when {
            pet.injured -> "INJ"
            pet.sick -> "SCK"
            pet.manualSleep -> "ZZZ"
            else -> null
        }
        if (statusTag != null) {
            val tw = smallPaint.measureText(statusTag)
            val badge = RectF(dst.right - tw - 10f, dst.top - 22f, dst.right, dst.top - 2f)
            canvas.drawRect(badge, fgPaint)
            val p = Paint(smallPaint).apply { color = Color.WHITE }
            canvas.drawText(statusTag, badge.left + 5f, badge.bottom - 5f, p)
        }

        repeat(pet.poopCount.coerceAtMost(4)) { idx ->
            val px = (dst.right + 10f + idx * 18f).coerceAtMost(w - 22f)
            val py = groundY - 14f
            canvas.drawRect(px, py, px + 12f, groundY, fgPaint)
            canvas.drawRect(px + 3f, py - 5f, px + 9f, py, fgPaint)
        }
    }

    private fun drawBlockFallback(
        canvas: Canvas,
        dst: RectF,
        pet: PetSlot,
        faceRight: Boolean,
        invert: Boolean
    ) {
        val isDm = pet.speciesId.startsWith("dm_")
        val radius = if (isDm) 0f else 12f
        val outline = Paint().apply {
            color = if (invert) Color.WHITE else Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 4f
            isAntiAlias = false
        }
        val fill = Paint().apply {
            color = if (invert) Color.WHITE else Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        if (invert) canvas.drawRect(dst, fgPaint)
        canvas.drawRoundRect(dst, radius, radius, outline)
        val eyeX = if (faceRight) dst.right - 22f else dst.left + 10f
        canvas.drawRect(eyeX, dst.top + 22f, eyeX + 12f, dst.top + 34f, fill)
    }

    private fun drawHitSpark(canvas: Canvas, cx: Float, cy: Float) {
        canvas.drawLine(cx - 18f, cy - 18f, cx + 18f, cy + 18f, boldStrokePaint)
        canvas.drawLine(cx - 18f, cy + 18f, cx + 18f, cy - 18f, boldStrokePaint)
        canvas.drawRect(cx - 6f, cy - 6f, cx + 6f, cy + 6f, fgPaint)
    }

    private fun drawBattleBanner(canvas: Canvas, w: Float, y: Float, text: String) {
        val box = RectF(w * 0.22f, y, w * 0.78f, y + 38f)
        canvas.drawRect(box, fgPaint)
        val p = Paint(textPaint).apply { color = Color.WHITE }
        val tw = p.measureText(text)
        canvas.drawText(text, box.centerX() - tw * 0.5f, box.centerY() + 7f, p)
    }

    private fun getSpriteBitmap(speciesId: String, faceRight: Boolean): Bitmap? {
        val base = loadBaseSprite(speciesId) ?: return null
        if (faceRight) return base
        if (flippedCache.containsKey(speciesId)) return flippedCache[speciesId]
        val m = Matrix().apply { preScale(-1f, 1f) }
        val flipped = Bitmap.createBitmap(base, 0, 0, base.width, base.height, m, false)
        flippedCache[speciesId] = flipped
        return flipped
    }

    private fun loadBaseSprite(speciesId: String): Bitmap? {
        if (spriteCache.containsKey(speciesId)) return spriteCache[speciesId]
        val subPath = when {
            speciesId.startsWith("pk_") -> "sprites/pk/$speciesId.png"
            speciesId.startsWith("dm_") -> "sprites/dm/$speciesId.png"
            else -> "sprites/$speciesId.png"
        }
        val raw = runCatching {
            context.assets.open(subPath).use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: runCatching {
            context.assets.open("sprites/$speciesId.png").use { BitmapFactory.decodeStream(it) }
        }.getOrNull()

        val result = raw?.let { quantize4Shades(it) }
        raw?.recycle()
        spriteCache[speciesId] = result
        return result
    }

    private fun quantize4Shades(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(src.width * src.height)
        src.getPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a < 48) {
                pixels[i] = Color.TRANSPARENT
            } else {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val lum = (r * 299 + g * 587 + b * 114) / 1000
                val shade = when {
                    lum < 68 -> 0
                    lum < 140 -> 115
                    lum < 205 -> 195
                    else -> 255
                }
                pixels[i] = Color.argb(255, shade, shade, shade)
            }
        }
        out.setPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        return out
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
        canvas.drawLine(0f, top, w, top, boldStrokePaint)
        val bw = w / 8f
        dockShortLabels.forEachIndexed { i, label ->
            val r = dockRects[i]
            r.set(i * bw, top, (i + 1) * bw, h)
            canvas.drawRect(r, strokePaint)
            drawDockIcon(canvas, i, r)
            val tw = smallPaint.measureText(label)
            canvas.drawText(label, r.centerX() - tw * 0.5f, r.bottom - 6f, smallPaint)
        }
    }

    private fun drawDockIcon(canvas: Canvas, index: Int, r: RectF) {
        val cx = r.centerX()
        val cy = r.top + 22f
        when (index) {
            0 -> {
                canvas.drawRect(cx - 12f, cy - 2f, cx + 12f, cy + 8f, fgPaint)
                canvas.drawLine(cx - 8f, cy - 8f, cx - 8f, cy - 4f, strokePaint)
                canvas.drawLine(cx + 8f, cy - 8f, cx + 8f, cy - 4f, strokePaint)
            }
            1 -> {
                canvas.drawLine(cx - 10f, cy - 9f, cx + 10f, cy + 2f, boldStrokePaint)
                canvas.drawRect(cx - 12f, cy + 1f, cx + 2f, cy + 10f, fgPaint)
            }
            2 -> {
                canvas.drawRect(cx - 3f, cy - 10f, cx + 3f, cy + 10f, fgPaint)
                canvas.drawRect(cx - 10f, cy - 3f, cx + 10f, cy + 3f, fgPaint)
            }
            3 -> {
                canvas.drawRect(cx - 12f, cy - 7f, cx - 7f, cy + 7f, fgPaint)
                canvas.drawRect(cx + 7f, cy - 7f, cx + 12f, cy + 7f, fgPaint)
                canvas.drawRect(cx - 7f, cy - 2f, cx + 7f, cy + 2f, fgPaint)
            }
            4 -> {
                canvas.drawLine(cx - 10f, cy - 9f, cx + 10f, cy + 9f, boldStrokePaint)
                canvas.drawLine(cx + 10f, cy - 9f, cx - 10f, cy + 9f, boldStrokePaint)
            }
            5 -> {
                canvas.drawLine(cx - 9f, cy - 7f, cx + 8f, cy - 7f, strokePaint)
                canvas.drawLine(cx + 8f, cy - 7f, cx - 9f, cy + 7f, strokePaint)
                canvas.drawLine(cx - 9f, cy + 7f, cx + 9f, cy + 7f, strokePaint)
            }
            6 -> {
                val p = Path().apply {
                    moveTo(cx, cy - 11f)
                    lineTo(cx + 11f, cy + 2f)
                    lineTo(cx + 4f, cy + 2f)
                    lineTo(cx + 4f, cy + 10f)
                    lineTo(cx - 4f, cy + 10f)
                    lineTo(cx - 4f, cy + 2f)
                    lineTo(cx - 11f, cy + 2f)
                    close()
                }
                canvas.drawPath(p, fgPaint)
            }
            else -> {
                canvas.drawArc(RectF(cx - 10f, cy - 10f, cx + 10f, cy + 10f), 30f, 290f, false, boldStrokePaint)
            }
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
                            onAction(dockActions[idx])
                            return true
                        }
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }
}
