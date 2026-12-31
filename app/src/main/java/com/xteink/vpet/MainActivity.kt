package com.xteink.vpet

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

class MainActivity : Activity() {
    private data class Monster(
        val id: String,
        val name: String,
        val stage: String,
        val power: Int,
        val sleepTime: String,
        val art: List<String>,
        val evolvesTo: List<String>
    )

    private val fallbackMonsters = listOf(
        Monster(
            id = "botamon",
            name = "Botamon",
            stage = "Fresh",
            power = 5,
            sleepTime = "20:00",
            art = listOf(
                "........", "......##", "....####", "...#####",
                "..######", "..###.##", "..######", "...#####"
            ),
            evolvesTo = listOf("Koromon")
        ),
        Monster(
            id = "koromon",
            name = "Koromon",
            stage = "In-Training",
            power = 12,
            sleepTime = "20:00",
            art = listOf(
                "..####..", ".######.", "########", "##.##.##",
                "########", ".######.", "..#..#..", ".##..##."
            ),
            evolvesTo = listOf("Agumon", "Gabumon")
        )
    )

    private val handler = Handler(Looper.getMainLooper())
    private var wanderRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val petView = PetView(this)
        setContentView(petView)

        val monsters = loadMonsters()
        val prefs = getSharedPreferences("vpet_state", MODE_PRIVATE)

        var idx = prefs.getInt("monster_idx", 0).coerceIn(0, monsters.lastIndex)
        var evoBranchCursor = prefs.getInt("evo_branch", 0)
        var hunger = prefs.getInt("hunger", 40).coerceIn(0, 100)
        var exp = prefs.getInt("exp", 0)
        var sleeping = prefs.getBoolean("sleeping", false)
        var blink = false

        var posX = prefs.getFloat("pos_x", 48f)
        var posY = prefs.getFloat("pos_y", 110f)

        fun clampPos() {
            val viewW = petView.width.takeIf { it > 0 } ?: 600
            val viewH = petView.height.takeIf { it > 0 } ?: 400
            val (pw, ph) = petView.getPetBounds()
            val minX = 12f
            val maxX = (viewW - pw - 84f).coerceAtLeast(minX)
            val minY = 56f
            val maxY = (viewH - ph - 84f).coerceAtLeast(minY)
            posX = posX.coerceIn(minX, maxX)
            posY = posY.coerceIn(minY, maxY)
        }

        fun refresh() {
            clampPos()
            val m = monsters[idx]
            val rows = if (blink && m.art.size >= 4) {
                m.art.mapIndexed { r, line -> if (r == 3) line.replace('#', '.') else line }
            } else {
                m.art
            }
            val sleepTag = if (sleeping) "SLP" else m.sleepTime
            val status = "${m.name} | ${m.stage} | P${m.power} | E$exp | D$hunger | $sleepTag"
            petView.render(rows, sleeping, status, posX, posY)

            prefs.edit()
                .putInt("monster_idx", idx)
                .putInt("evo_branch", evoBranchCursor)
                .putInt("hunger", hunger)
                .putInt("exp", exp)
                .putBoolean("sleeping", sleeping)
                .putFloat("pos_x", posX)
                .putFloat("pos_y", posY)
                .apply()
        }

        petView.setOnActionListener { action ->
            when (action) {
                "feed" -> {
                    hunger = (hunger - 20).coerceAtLeast(0)
                    exp += 15
                    blink = false
                }
                "sleep" -> {
                    sleeping = !sleeping
                    if (sleeping) exp += 5
                }
                "evolve" -> {
                    val targets = monsters[idx].evolvesTo
                    if (targets.isNotEmpty()) {
                        val targetName = targets[evoBranchCursor % targets.size]
                        evoBranchCursor++
                        val nextIdx = monsters.indexOfFirst {
                            it.name.equals(targetName, ignoreCase = true) ||
                                it.id.equals(targetName, ignoreCase = true)
                        }
                        idx = if (nextIdx >= 0) nextIdx else (idx + 1) % monsters.size
                    } else {
                        idx = (idx + 1) % monsters.size
                    }
                    exp = 0
                }
                "tap" -> {
                    blink = !blink
                    val viewW = petView.width.takeIf { it > 0 } ?: 600
                    val viewH = petView.height.takeIf { it > 0 } ?: 400
                    val (pw, ph) = petView.getPetBounds()
                    posX = Random.nextFloat() * (viewW - pw - 96f).coerceAtLeast(12f) + 12f
                    posY = Random.nextFloat() * (viewH - ph - 140f).coerceAtLeast(56f) + 56f
                }
            }
            refresh()
        }

        // Di chuyển chậm mỗi 6 giây khi không ngủ (tiết kiệm pin E Ink)
        wanderRunnable = object : Runnable {
            override fun run() {
                if (!sleeping && petView.width > 0 && petView.height > 0) {
                    val stepX = Random.nextInt(-36, 37).toFloat()
                    val stepY = Random.nextInt(-28, 29).toFloat()
                    posX += stepX
                    posY += stepY
                    blink = Random.nextInt(0, 4) == 0
                    refresh()
                }
                handler.postDelayed(this, 6000L)
            }
        }

        petView.post { refresh() }
        handler.postDelayed(wanderRunnable!!, 6000L)
    }

    override fun onDestroy() {
        wanderRunnable?.let { handler.removeCallbacks(it) }
        super.onDestroy()
    }

    private fun loadMonsters(): List<Monster> {
        return try {
            val raw = assets.open("monsters.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            val list = mutableListOf<Monster>()
            for (i in 0 until arr.length()) {
                val obj: JSONObject = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "m_$i")
                val name = obj.optString("name", id)
                val stage = obj.optString("stage", "Rookie")
                val power = obj.optInt("power", 10)
                val sleepTime = obj.optString("sleepTime", "21:00")
                val artArr = obj.optJSONArray("art") ?: continue
                val art = (0 until artArr.length()).map { artArr.optString(it) }
                if (art.isEmpty()) continue
                val evoArr = obj.optJSONArray("evolve")
                val evo = if (evoArr != null) {
                    (0 until evoArr.length()).map { evoArr.optString(it) }
                } else {
                    emptyList()
                }
                list.add(Monster(id, name, stage, power, sleepTime, art, evo))
            }
            if (list.isNotEmpty()) list else fallbackMonsters
        } catch (_: Exception) {
            fallbackMonsters
        }
    }
}
