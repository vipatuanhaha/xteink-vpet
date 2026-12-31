package com.xteink.vpet

import android.app.Activity
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private data class Monster(
        val name: String,
        val art: List<String>,
        val evolvesTo: List<String>
    )

    private val fallbackMonsters = listOf(
        Monster(
            name = "Botamon",
            art = listOf(
                "........", "......##", "....####", "...#####",
                "..######", "..###.##", "..######", "...#####"
            ),
            evolvesTo = listOf("Koromon")
        ),
        Monster(
            name = "Koromon",
            art = listOf(
                "..####..", ".######.", "########", "##.##.##",
                "########", ".######.", "..#..#..", ".##..##."
            ),
            evolvesTo = emptyList()
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val petView = PetView(this)
        setContentView(petView)

        val monsters = loadMonsters()
        val prefs = getSharedPreferences("vpet_state", MODE_PRIVATE)

        var idx = prefs.getInt("monster_idx", 0).coerceIn(0, monsters.lastIndex)
        var hunger = prefs.getInt("hunger", 50).coerceIn(0, 100)
        var exp = prefs.getInt("exp", 0)
        var sleeping = prefs.getBoolean("sleeping", false)
        var blink = false

        fun refresh() {
            val m = monsters[idx]
            val rows = if (blink && m.art.size >= 4) {
                m.art.mapIndexed { r, line -> if (r == 3) line.replace('#', '.') else line }
            } else {
                m.art
            }
            val status = "${m.name} | EXP $exp | Đói $hunger"
            petView.render(rows, sleeping, status)

            prefs.edit()
                .putInt("monster_idx", idx)
                .putInt("hunger", hunger)
                .putInt("exp", exp)
                .putBoolean("sleeping", sleeping)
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
                        val nextIdx = monsters.indexOfFirst { it.name == targets.first() }
                        idx = if (nextIdx >= 0) nextIdx else (idx + 1) % monsters.size
                    } else {
                        idx = (idx + 1) % monsters.size
                    }
                    exp = 0
                }
                "tap" -> {
                    blink = !blink
                }
            }
            refresh()
        }

        refresh()
    }

    private fun loadMonsters(): List<Monster> {
        return try {
            val raw = assets.open("monsters.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            val list = mutableListOf<Monster>()
            for (i in 0 until arr.length()) {
                val obj: JSONObject = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", obj.optString("id", "Pet $i"))
                val artArr = obj.optJSONArray("art") ?: continue
                val art = (0 until artArr.length()).map { artArr.optString(it) }
                if (art.isEmpty()) continue
                val evoArr = obj.optJSONArray("evolve")
                val evo = if (evoArr != null) {
                    (0 until evoArr.length()).map { evoArr.optString(it) }
                } else {
                    emptyList()
                }
                list.add(Monster(name, art, evo))
            }
            if (list.isNotEmpty()) list else fallbackMonsters
        } catch (_: Exception) {
            fallbackMonsters
        }
    }
}
