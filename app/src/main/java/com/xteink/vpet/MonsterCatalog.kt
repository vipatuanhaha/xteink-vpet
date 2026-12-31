package com.xteink.vpet

import android.content.Context
import org.json.JSONObject

data class EvoRule(
    val to: String,
    val minAgeSec: Long,
    val minLv: Int,
    val minWins: Int
)

data class MonsterSpec(
    val id: String,
    val name: String,
    val source: String, // "DM" or "PK"
    val stage: Int,
    val baseLv: Int,
    val evolutions: List<EvoRule>
)

class MonsterCatalog(private val specs: Map<String, MonsterSpec>) {

    fun get(id: String): MonsterSpec? = specs[id]

    fun findEligibleEvolution(pet: PetSlot): EvoRule? {
        val spec = specs[pet.speciesId] ?: return null
        return spec.evolutions.firstOrNull { rule ->
            pet.ageSec >= rule.minAgeSec &&
                pet.lv >= rule.minLv &&
                pet.wins >= rule.minWins
        }
    }

    fun applyEvolution(pet: PetSlot): String {
        val rule = findEligibleEvolution(pet) ?: return "EVO LOCKED"
        val target = specs[rule.to] ?: return "NO SPEC ${rule.to}"
        pet.speciesId = target.id
        pet.pwr += 2
        pet.spd += 2
        pet.def += 2
        pet.hp += 6
        return "EVO -> ${target.name}"
    }

    companion object {
        fun fromAssets(context: Context, assetName: String = "monsters.json"): MonsterCatalog {
            val raw = runCatching {
                context.assets.open(assetName).bufferedReader().use { it.readText() }
            }.getOrElse { "{}" }

            val root = JSONObject(raw)
            val map = mutableMapOf<String, MonsterSpec>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                val evoArr = obj.optJSONArray("evolutions")
                val rules = mutableListOf<EvoRule>()
                if (evoArr != null) {
                    for (i in 0 until evoArr.length()) {
                        val eo = evoArr.optJSONObject(i) ?: continue
                        rules.add(
                            EvoRule(
                                to = eo.optString("to", ""),
                                minAgeSec = eo.optLong("minAgeSec", 0L),
                                minLv = eo.optInt("minLv", 1),
                                minWins = eo.optInt("minWins", 0)
                            )
                        )
                    }
                }
                map[id] = MonsterSpec(
                    id = id,
                    name = obj.optString("name", id.uppercase()),
                    source = obj.optString("source", "DM"),
                    stage = obj.optInt("stage", 0),
                    baseLv = obj.optInt("baseLv", 1),
                    evolutions = rules.filter { it.to.isNotEmpty() }
                )
            }
            return MonsterCatalog(map)
        }
    }
}
