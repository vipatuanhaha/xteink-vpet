package com.xteink.vpet

enum class VitType { PWR, SPD, DEF, HP, LUC, CAL }
enum class BattleMode { TEAM, WILD, TOWER }

data class PetSlot(
    val slot: Char, // 'A' or 'B'
    var speciesId: String,
    var ageSec: Long = 0L,
    var lv: Int = 1,
    var exp: Int = 0,
    var wins: Int = 0,
    var trainCount: Int = 0,
    var hunger: Int = 80,      // 0..100
    var poopCount: Int = 0,
    var sick: Boolean = false,
    var injured: Boolean = false,
    var manualSleep: Boolean = false,
    var xNorm: Float = if (slot == 'A') 0.25f else 0.75f,
    var dir: Int = if (slot == 'A') 1 else -1,
    var pwr: Int = 5,
    var spd: Int = 5,
    var def: Int = 5,
    var hp: Int = 20,
    var luc: Int = 3,
    var cal: Int = 2
) {
    fun needExp(): Int = 40 + lv * 25
    fun powerScore(): Int = lv * 12 + pwr * 3 + spd * 2 + def * 2 + hp + luc * 2
}

data class TowerCampUsed(
    var feed: Int = 0,
    var med: Int = 0,
    val vit: MutableMap<VitType, Int> = VitType.entries.associateWith { 0 }.toMutableMap()
) {
    fun reset() {
        feed = 0; med = 0
        VitType.entries.forEach { vit[it] = 0 }
    }
}

data class CareState(
    var lastTickEpochSec: Long = 0L,
    var activeSlot: Char = 'A',
    val pets: MutableMap<Char, PetSlot> = mutableMapOf(),
    // Kho 6 Vitamin giới hạn 0..99/loại
    val vitStock: MutableMap<VitType, Int> = VitType.entries.associateWith { 0 }.toMutableMap(),
    // Rank xếp hạng (VS WILD)
    var rankPoints: Int = 0,
    // Leo tháp (TOWER)
    var towerActive: Boolean = false,
    var towerCampOpen: Boolean = false,
    var towerFloor: Int = 0,
    var towerBestFloor: Int = 0,
    var towerWeekKey: String = "",
    val towerClaimedFloors: MutableSet<Int> = mutableSetOf(),
    val towerCampUsed: TowerCampUsed = TowerCampUsed(),
    // Dòng thông báo 1 dòng cho E Ink
    var lastNote: String = "READY"
) {
    fun addVit(type: VitType, amount: Int) {
        val cur = vitStock[type] ?: 0
        vitStock[type] = (cur + amount).coerceIn(0, 99)
    }

    fun rankTier(): String = when {
        rankPoints >= 600 -> "S"
        rankPoints >= 450 -> "A"
        rankPoints >= 320 -> "B"
        rankPoints >= 200 -> "C"
        rankPoints >= 100 -> "D"
        rankPoints >= 40  -> "E"
        else -> "F"
    }
}
