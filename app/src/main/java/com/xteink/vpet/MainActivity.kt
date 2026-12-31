package com.xteink.vpet

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.random.Random

class MainActivity : Activity() {

    private lateinit var petView: PetView
    private lateinit var catalog: MonsterCatalog
    private lateinit var state: CareState

    private val stateFile by lazy { File(filesDir, "vpet_state.json") }
    private val handler = Handler(Looper.getMainLooper())
    private val rng = Random.Default

    private val loopRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis() / 1000L
            TimeEngine.tick(state, now)
            syncEvoHint()
            petView.invalidate()
            saveState()
            handler.postDelayed(this, 5_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        catalog = MonsterCatalog.fromAssets(this)
        state = loadState()

        val now = System.currentTimeMillis() / 1000L
        TimeEngine.tick(state, now)

        petView = PetView(this) { cmd -> handleCommand(cmd) }.apply {
            state = this@MainActivity.state
            infoTabSlot = this@MainActivity.state.activeSlot
        }
        syncEvoHint()
        setContentView(petView)
    }

    override fun onResume() {
        super.onResume()
        val now = System.currentTimeMillis() / 1000L
        TimeEngine.tick(state, now)
        syncEvoHint()
        petView.invalidate()
        handler.removeCallbacks(loopRunnable)
        handler.postDelayed(loopRunnable, 5_000L)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(loopRunnable)
        saveState()
    }

    private fun syncEvoHint() {
        val active = state.pets[state.activeSlot] ?: return
        val rule = catalog.findEligibleEvolution(active)
        petView.evoHintText = if (rule != null) {
            "EVO READY -> ${rule.to.uppercase()}"
        } else {
            val spec = catalog.get(active.speciesId)
            val next = spec?.evolutions?.firstOrNull()
            if (next != null) {
                "EVO REQ: ${next.minAgeSec / 60}m LV${next.minLv} W${next.minWins}"
            } else {
                "EVO: MAX / NONE"
            }
        }
    }

    private fun handleCommand(cmd: String) {
        val now = System.currentTimeMillis() / 1000L
        val active = state.pets[state.activeSlot] ?: return
        val sleeping = TimeEngine.isAutoSleepTime(now) || active.manualSleep

        when (cmd) {
            "FEED" -> {
                if (sleeping) {
                    state.lastNote = "SLEEPING"
                } else {
                    active.hunger = (active.hunger + 20).coerceAtMost(100)
                    if (rng.nextFloat() < 0.2f) {
                        active.poopCount = (active.poopCount + 1).coerceAtMost(4)
                    }
                    state.lastNote = "FED -> HGR ${active.hunger}%"
                }
            }
            "CLEAN" -> {
                active.poopCount = 0
                active.sick = false
                state.lastNote = "CLEANED"
            }
            "MED" -> {
                active.sick = false
                active.injured = false
                state.lastNote = "MED OK"
            }
            "TRAIN" -> {
                if (sleeping) {
                    state.lastNote = "SLEEPING"
                } else {
                    active.trainCount += 1
                    val ok = rng.nextFloat() < 0.72f
                    state.lastNote = if (ok) {
                        "TRN " + TimeEngine.grantExpAndRoll(state, active, 12, 0.58f, 0.25f, rng)
                    } else {
                        active.exp += 4
                        "TRN MISS +4EXP"
                    }
                }
            }
            "BATTLE" -> {
                petView.showModeBar = !petView.showModeBar
                state.lastNote = if (petView.showModeBar) {
                    "SELECT: TEAM / WILD / TOWER"
                } else {
                    "READY"
                }
            }
            "MODE_TEAM" -> {
                petView.showModeBar = false
                val otherSlot = if (state.activeSlot == 'A') 'B' else 'A'
                val other = state.pets[otherSlot]
                if (other == null) {
                    state.lastNote = "NO PET $otherSlot"
                } else {
                    val aWins = active.powerScore() + rng.nextInt(15) >= other.powerScore() + rng.nextInt(15)
                    state.lastNote = if (aWins) {
                        active.wins += 1
                        "TEAM WIN " + TimeEngine.grantExpAndRoll(state, active, 10, 0.45f, 0.15f, rng)
                    } else {
                        "TEAM LOSE +4EXP"
                    }
                }
            }
            "MODE_WILD" -> {
                petView.showModeBar = false
                if (sleeping || active.injured) {
                    state.lastNote = "CANNOT FIGHT"
                } else {
                    state.lastNote = TimeEngine.resolveWildBattle(state, active, rng)
                }
            }
            "MODE_TOWER" -> {
                petView.showModeBar = false
                if (sleeping || active.injured) {
                    state.lastNote = "CANNOT FIGHT"
                } else {
                    state.lastNote = TimeEngine.stepTowerFloor(state, active, now, rng)
                }
            }
            "CAMP_FEED" -> {
                val ok = TimeEngine.useTowerCampItem(state, active, "FEED")
                state.lastNote = if (ok) {
                    "CAMP FEED (${state.towerCampUsed.feed}/3)"
                } else {
                    "CAMP FEED LIMIT"
                }
            }
            "CAMP_MED" -> {
                val ok = TimeEngine.useTowerCampItem(state, active, "MED")
                state.lastNote = if (ok) {
                    "CAMP MED (${state.towerCampUsed.med}/3)"
                } else {
                    "CAMP MED LIMIT"
                }
            }
            "CAMP_VIT_NEXT" -> {
                val all = VitType.values()
                val nextIdx = (all.indexOf(petView.selectedCampVit) + 1) % all.size
                petView.selectedCampVit = all[nextIdx]
                val stock = state.vitStock[petView.selectedCampVit] ?: 0
                state.lastNote = "VIT PICK: ${petView.selectedCampVit.name} ($stock/99)"
            }
            "CAMP_VIT_USE" -> {
                val v = petView.selectedCampVit
                val ok = TimeEngine.useTowerCampItem(state, active, "VIT", v)
                val used = state.towerCampUsed.vit[v] ?: 0
                state.lastNote = if (ok) {
                    "USED V-${v.name.first()} ($used/3)"
                } else {
                    "VIT LIMIT/EMPTY"
                }
            }
            "CAMP_NEXT" -> {
                if (sleeping || active.injured) {
                    state.lastNote = "CANNOT FIGHT"
                } else {
                    state.towerCampOpen = false
                    state.lastNote = TimeEngine.stepTowerFloor(state, active, now, rng)
                }
            }
            "CAMP_SAVE" -> {
                state.lastNote = "TOWER SAVED FL${state.towerFloor}"
            }
            "CAMP_ABANDON" -> {
                state.towerActive = false
                state.towerCampOpen = false
                state.towerFloor = 0
                state.towerCampUsed.reset()
                state.lastNote = "TOWER RESET (WEEK CLAIMS KEPT)"
            }
            "SLEEP" -> {
                active.manualSleep = !active.manualSleep
                state.lastNote = if (active.manualSleep) "MANUAL SLEEP" else "AWAKE"
            }
            "EVO" -> {
                val result = catalog.applyEvolution(active)
                state.lastNote = result
            }
            "REFRESH" -> {
                petView.postInvalidateOnAnimation()
                state.lastNote = "E-INK CLEARED"
            }
        }

        syncEvoHint()
        saveState()
        petView.invalidate()
    }

    private fun saveState() {
        val root = JSONObject().apply {
            put("lastTickEpochSec", state.lastTickEpochSec)
            put("activeSlot", state.activeSlot.toString())
            put("rankPoints", state.rankPoints)
            put("towerActive", state.towerActive)
            put("towerCampOpen", state.towerCampOpen)
            put("towerFloor", state.towerFloor)
            put("towerBestFloor", state.towerBestFloor)
            put("towerWeekKey", state.towerWeekKey)
            put("lastNote", state.lastNote)
            put("towerClaimedFloors", JSONArray(state.towerClaimedFloors.toList()))

            val vitObj = JSONObject()
            state.vitStock.forEach { (k, v) -> vitObj.put(k.name, v.coerceIn(0, 99)) }
            put("vitStock", vitObj)

            val petsObj = JSONObject()
            state.pets.forEach { (slot, p) ->
                petsObj.put(
                    slot.toString(),
                    JSONObject().apply {
                        put("speciesId", p.speciesId)
                        put("ageSec", p.ageSec)
                        put("lv", p.lv)
                        put("exp", p.exp)
                        put("wins", p.wins)
                        put("trainCount", p.trainCount)
                        put("hunger", p.hunger)
                        put("poopCount", p.poopCount)
                        put("sick", p.sick)
                        put("injured", p.injured)
                        put("manualSleep", p.manualSleep)
                        put("xNorm", p.xNorm)
                        put("dir", p.dir)
                        put("pwr", p.pwr)
                        put("spd", p.spd)
                        put("def", p.def)
                        put("hp", p.hp)
                        put("luc", p.luc)
                        put("cal", p.cal)
                    }
                )
            }
            put("pets", petsObj)
        }
        stateFile.writeText(root.toString())
    }

    private fun loadState(): CareState {
        if (!stateFile.exists()) return defaultState()
        return runCatching {
            val root = JSONObject(stateFile.readText())
            val s = CareState(
                lastTickEpochSec = root.optLong("lastTickEpochSec", 0L),
                activeSlot = root.optString("activeSlot", "A").firstOrNull() ?: 'A',
                rankPoints = root.optInt("rankPoints", 0),
                towerActive = root.optBoolean("towerActive", false),
                towerCampOpen = root.optBoolean("towerCampOpen", false),
                towerFloor = root.optInt("towerFloor", 0),
                towerBestFloor = root.optInt("towerBestFloor", 0),
                towerWeekKey = root.optString("towerWeekKey", ""),
                lastNote = root.optString("lastNote", "READY")
            )
            val claimed = root.optJSONArray("towerClaimedFloors")
            if (claimed != null) {
                for (i in 0 until claimed.length()) {
                    s.towerClaimedFloors.add(claimed.getInt(i))
                }
            }
            val vitObj = root.optJSONObject("vitStock")
            VitType.values().forEach { v ->
                s.vitStock[v] = (vitObj?.optInt(v.name, 0) ?: 0).coerceIn(0, 99)
            }
            val petsObj = root.optJSONObject("pets")
            listOf('A', 'B').forEach { slot ->
                val po = petsObj?.optJSONObject(slot.toString())
                if (po != null) {
                    s.pets[slot] = PetSlot(
                        slot = slot,
                        speciesId = po.optString("speciesId", if (slot == 'A') "dm_botamon" else "pk_bulbasaur"),
                        ageSec = po.optLong("ageSec", 0L),
                        lv = po.optInt("lv", 1),
                        exp = po.optInt("exp", 0),
                        wins = po.optInt("wins", 0),
                        trainCount = po.optInt("trainCount", 0),
                        hunger = po.optInt("hunger", 80),
                        poopCount = po.optInt("poopCount", 0),
                        sick = po.optBoolean("sick", false),
                        injured = po.optBoolean("injured", false),
                        manualSleep = po.optBoolean("manualSleep", false),
                        xNorm = po.optDouble("xNorm", if (slot == 'A') 0.25 else 0.75).toFloat(),
                        dir = po.optInt("dir", if (slot == 'A') 1 else -1),
                        pwr = po.optInt("pwr", 5),
                        spd = po.optInt("spd", 5),
                        def = po.optInt("def", 5),
                        hp = po.optInt("hp", 20),
                        luc = po.optInt("luc", 3),
                        cal = po.optInt("cal", 2)
                    )
                }
            }
            if (s.pets.size < 2) defaultState() else s
        }.getOrElse { defaultState() }
    }

    private fun defaultState(): CareState = CareState().apply {
        pets['A'] = PetSlot('A', "dm_botamon", xNorm = 0.25f, dir = 1)
        pets['B'] = PetSlot('B', "pk_bulbasaur", xNorm = 0.75f, dir = -1, lv = 3, pwr = 7, spd = 7, def = 7, hp = 26)
    }
}
when (action) {
    "FEED", "CAMP_FEED" -> petView.triggerActionFx("EAT", state.activeSlot, 700L)
    "CLEAN" -> petView.triggerActionFx("CLN", state.activeSlot, 700L)
    "MED", "CAMP_MED" -> petView.triggerActionFx("MED", state.activeSlot, 700L)
    "TRAIN" -> petView.triggerActionFx("TRN", state.activeSlot, 900L)
    "EVO" -> petView.triggerActionFx("EVO", state.activeSlot, 900L)
    "MODE_TEAM", "MODE_WILD", "MODE_TOWER" -> {
        petView.battleFlashSlot = if (state.activeSlot == 'A') 'B' else 'A'
        petView.triggerActionFx("VS", state.activeSlot, 1100L)
    }
}
private fun applyActionFx(action: String) {
    when (action) {
        "FEED", "CAMP_FEED" -> petView.triggerActionFx("EAT", state.activeSlot, 700L)
        "CLEAN" -> petView.triggerActionFx("CLN", state.activeSlot, 700L)
        "MED", "CAMP_MED" -> petView.triggerActionFx("MED", state.activeSlot, 700L)
        "TRAIN" -> petView.triggerActionFx("TRN", state.activeSlot, 900L)
        "EVO" -> petView.triggerActionFx("EVO", state.activeSlot, 900L)
        "MODE_TEAM", "MODE_WILD", "MODE_TOWER" -> {
            petView.battleFlashSlot = if (state.activeSlot == 'A') 'B' else 'A'
            petView.triggerActionFx("VS", state.activeSlot, 1100L)
        }
    }
}
