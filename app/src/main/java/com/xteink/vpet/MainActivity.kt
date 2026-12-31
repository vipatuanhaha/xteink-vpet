package com.xteink.vpet

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

class MainActivity : Activity() {
    private data class EvoRule(
        val to: String,
        val minAgeMin: Int,
        val maxCareMistakes: Int,
        val minWins: Int
    )

    private data class Monster(
        val id: String,
        val name: String,
        val stage: String,
        val power: Int,
        val sleepTime: String,
        val art: List<String>,
        val evolvesTo: List<String>,
        val evoRules: List<EvoRule>
    )

    private val fallbackMonsters = listOf(
        Monster(
            id = "botamon",
            name = "Botamon",
            stage = "BABY",
            power = 5,
            sleepTime = "20:00",
            art = listOf(
                "........", "......##", "....####", "...#####",
                "..######", "..###.##", "..######", "...#####"
            ),
            evolvesTo = listOf("Koromon"),
            evoRules = listOf(EvoRule("Koromon", 0, 99, 0))
        ),
        Monster(
            id = "koromon",
            name = "Koromon",
            stage = "CHILD",
            power = 12,
            sleepTime = "20:00",
            art = listOf(
                "..####..", ".######.", "########", "##.##.##",
                "########", ".######.", "..#..#..", ".##..##."
            ),
            evolvesTo = listOf("Agumon", "Gabumon"),
            evoRules = emptyList()
        )
    )

    private val handler = Handler(Looper.getMainLooper())
    private var wanderRunnable: Runnable? = null

    private lateinit var petView: PetView
    private lateinit var monsters: List<Monster>
    private lateinit var state: CareState
    private var blink = false
    private var noteText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        petView = PetView(this)
        setContentView(petView)

        monsters = loadMonsters()
        state = CareState.load(this).let { loaded ->
            val validId = if (monsters.any { it.id.equals(loaded.monsterId, ignoreCase = true) }) {
                loaded.monsterId
            } else {
                monsters.first().id
            }
            loaded.copy(monsterId = validId)
        }

        petView.setOnActionListener { action -> handleAction(action) }

        wanderRunnable = object : Runnable {
            override fun run() {
                if (!state.sleeping && !state.dead && petView.width > 0 && petView.height > 0) {
                    val stepX = Random.nextInt(-32, 33).toFloat()
                    val stepY = Random.nextInt(-24, 25).toFloat()
                    state = state.copy(
                        posX = state.posX + stepX,
                        posY = state.posY + stepY,
                        lastUpdateMs = System.currentTimeMillis()
                    )
                    blink = Random.nextInt(0, 4) == 0
                    clampAndRender()
                    CareState.save(this@MainActivity, state)
                }
                handler.postDelayed(this, 6000L)
            }
        }

        petView.post { clampAndRender() }
    }

    override fun onResume() {
        super.onResume()
        state = TimeEngine.applyElapsed(state)
        noteText = ""
        clampAndRender()
        CareState.save(this, state)
        wanderRunnable?.let {
            handler.removeCallbacks(it)
            handler.postDelayed(it, 6000L)
        }
    }

    override fun onPause() {
        wanderRunnable?.let { handler.removeCallbacks(it) }
        state = state.copy(lastUpdateMs = System.currentTimeMillis())
        CareState.save(this, state)
        super.onPause()
    }

    private fun handleAction(action: String) {
        state = TimeEngine.applyElapsed(state)
        noteText = ""

        when (action) {
            "feed" -> {
                val overfed = state.hunger <= 5
                state = state.copy(
                    hunger = (state.hunger - 20).coerceAtLeast(0),
                    strength = state.strength + if (overfed) 0 else 1,
                    overfeedCount = state.overfeedCount + if (overfed) 1 else 0
                )
                blink = false
                noteText = if (overfed) "No qua muc" else "Da an"
            }

            "clean" -> {
                state = state.copy(
                    waste = 0,
                    sick = false
                )
                noteText = "Da ve sinh"
            }

            "sleep" -> {
                val nextSleep = !state.sleeping
                state = state.copy(sleeping = nextSleep)
                noteText = if (nextSleep) "Dang ngu" else "Da thuc"
            }

            "evolve" -> {
                if (state.sick) {
                    noteText = "Can CLEAN truoc khi tien hoa"
                } else {
                    val current = currentMonster()
                    val matchedRule = current.evoRules.firstOrNull { rule ->
                        state.ageMinutes >= rule.minAgeMin &&
                            state.careMistakes <= rule.maxCareMistakes &&
                            state.wins >= rule.minWins
                    }

                    val targetName = when {
                        matchedRule != null -> matchedRule.to
                        current.evolvesTo.isNotEmpty() -> {
                            val t = current.evolvesTo[state.evoBranchCursor % current.evolvesTo.size]
                            state = state.copy(evoBranchCursor = state.evoBranchCursor + 1)
                            t
                        }
                        else -> monsters[(currentIndex() + 1) % monsters.size].id
                    }

                    val target = monsters.firstOrNull {
                        it.id.equals(targetName, ignoreCase = true) ||
                            it.name.equals(targetName, ignoreCase = true)
                    } ?: monsters[(currentIndex() + 1) % monsters.size]

                    state = state.copy(
                        monsterId = target.id,
                        stage = target.stage,
                        strength = maxOf(state.strength, target.power),
                        ageMinutes = 0,
                        careMistakes = 0
                    )
                    noteText = "Tien hoa -> ${target.name}"
                }
            }

            "clear" -> {
                // Ép vẽ lại toàn bộ khung trên màn hình E Ink để xóa bóng mờ
                petView.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                petView.post { petView.setLayerType(android.view.View.LAYER_TYPE_NONE, null) }
                noteText = "Da xoa bong mo"
            }

            "tap" -> {
                blink = !blink
                val viewW = petView.width.takeIf { it > 0 } ?: 600
                val viewH = petView.height.takeIf { it > 0 } ?: 400
                val (pw, ph) = petView.getPetBounds()
                state = state.copy(
                    posX = Random.nextFloat() * (viewW - pw - 96f).coerceAtLeast(12f) + 12f,
                    posY = Random.nextFloat() * (viewH - ph - 140f).coerceAtLeast(72f) + 72f
                )
            }
        }

        clampAndRender()
        CareState.save(this, state)
    }

    private fun currentIndex(): Int {
        val i = monsters.indexOfFirst { it.id.equals(state.monsterId, ignoreCase = true) }
        return if (i >= 0) i else 0
    }

    private fun currentMonster(): Monster = monsters[currentIndex()]

    private fun clampAndRender() {
        val viewW = petView.width.takeIf { it > 0 } ?: 600
        val viewH = petView.height.takeIf { it > 0 } ?: 400
        val (pw, ph) = petView.getPetBounds()

        val clampedX = state.posX.coerceIn(12f, (viewW - pw - 96f).coerceAtLeast(12f))
        val clampedY = state.posY.coerceIn(72f, (viewH - ph - 130f).coerceAtLeast(72f))
        state = state.copy(posX = clampedX, posY = clampedY)

        val m = currentMonster()
        val rows = if (blink && m.art.size >= 4) {
            m.art.mapIndexed { r, line -> if (r == 3) line.replace('#', '.') else line }
        } else {
            m.art
        }

        val sleepTag = if (state.sleeping) "SLP" else m.sleepTime
        val status = "${m.name} | ${m.stage} | P${state.strength} | D${state.hunger} | CM${state.careMistakes} | $sleepTag"
        petView.render(
            rows = rows,
            sleeping = state.sleeping,
            sick = state.sick,
            waste = state.waste,
            status = status,
            note = noteText,
            posX = state.posX,
            posY = state.posY
        )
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
                val stage = obj.optString("stage", "CHILD")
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

                val rulesArr = obj.optJSONArray("evoRules")
                val rules = mutableListOf<EvoRule>()
                if (rulesArr != null) {
                    for (r in 0 until rulesArr.length()) {
                        val ro = rulesArr.optJSONObject(r) ?: continue
                        val to = ro.optString("to", "")
                        if (to.isBlank()) continue
                        rules.add(
                            EvoRule(
                                to = to,
                                minAgeMin = ro.optInt("minAgeMin", 0),
                                maxCareMistakes = ro.optInt("maxCareMistakes", 99),
                                minWins = ro.optInt("minWins", 0)
                            )
                        )
                    }
                }

                list.add(Monster(id, name, stage, power, sleepTime, art, evo, rules))
            }
            if (list.isNotEmpty()) list else fallbackMonsters
        } catch (_: Exception) {
            fallbackMonsters
        }
    }
}
