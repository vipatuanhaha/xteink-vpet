package com.xteink.vpet

import android.app.Activity
import android.os.Bundle
import org.json.JSONArray

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val petView = PetView(this)
        setContentView(petView)

        val fallbackArt = listOf(
            "........", "......##", "....####", "...#####",
            "..######", "..###.##", "..######", "...#####"
        )

        val rows = try {
            val raw = assets.open("monsters.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            val artArr = arr.optJSONObject(0)?.optJSONArray("art")
            if (artArr != null && artArr.length() > 0) {
                (0 until artArr.length()).map { artArr.optString(it) }
            } else {
                fallbackArt
            }
        } catch (_: Exception) {
            fallbackArt
        }

        val sleeping = try {
            getSharedPreferences("vpet_state", MODE_PRIVATE).getBoolean("sleeping", false)
        } catch (_: Exception) {
            false
        }

        petView.show(rows, sleeping)
    }
}
