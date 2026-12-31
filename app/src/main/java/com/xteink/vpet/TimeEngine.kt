package com.xteink.vpet

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.random.Random

object TimeEngine {
    private val zone = ZoneId.systemDefault()

    fun isAutoSleepTime(nowSec: Long): Boolean {
        val t = Instant.ofEpochSecond(nowSec).atZone(zone).toLocalTime()
        val start = LocalTime.of(22, 0)
        val end = LocalTime.of(6, 0)
        return t >= start || t < end
    }

    fun currentWeekKey(nowSec: Long): String {
        val dt = Instant.ofEpochSecond(nowSec).atZone(zone).toLocalDate()
        val wf = WeekFields.ISO
        val week = dt.get(wf.weekOfWeekBasedYear())
        return "${dt.get(wf.weekBasedYear())}-W$week"
    }

    fun syncWeekReset(state: CareState, nowSec: Long) {
        val wk = currentWeekKey(nowSec)
        if (state.towerWeekKey != wk) {
            state.towerWeekKey = wk
            state.towerClaimedFloors.clear()
        }
    }

    fun tick(state: CareState, nowSec: Long) {
        syncWeekReset(state, nowSec)
        if (state.lastTickEpochSec == 0L) {
            state.lastTickEpochSec = nowSec
            return
        }
        val dt = (nowSec - state.lastTickEpochSec).coerceAtLeast(0L)
        state.lastTickEpochSec = nowSec
        val autoSleep = isAutoSleepTime(nowSec)

        state.pets.values.forEach { pet ->
            val sleeping = autoSleep || pet.manualSleep
            pet.ageSec += dt
            if (!sleeping) {
                // Giảm đói chậm theo thời gian thực
                val hungerDrop = (dt / 1800L).toInt()
                if (hungerDrop > 0) pet.hunger = (pet.hunger - hungerDrop).coerceAtLeast(0)

                // Đi ngang 1 làn & quay đầu khi chạm biên
                val step = (dt * 0.03f).coerceAtMost(0.18f)
                pet.xNorm += pet.dir * step
                if (pet.xNorm <= 0.08f) { pet.xNorm = 0.08f; pet.dir = 1 }
                if (pet.xNorm >= 0.92f) { pet.xNorm = 0.92f; pet.dir = -1 }
            }
        }

        // Va chạm 2 pet trên cùng làn -> quay đầu
        val a = state.pets['A']
        val b = state.pets['B']
        if (a != null && b != null && kotlin.math.abs(a.xNorm - b.xNorm) < 0.09f) {
            a.dir = if (a.xNorm < b.xNorm) -1 else 1
            b.dir = -a.dir
        }
    }

    fun grantExpAndRoll(state: CareState, pet: PetSlot, expGain: Int, statChance: Float, vitChance: Float, rng: Random = Random): String {
        pet.exp += expGain
        var lvUps = 0
        while (pet.exp >= pet.needExp()) {
            pet.exp -= pet.needExp()
            pet.lv += 1
            lvUps += 1
        }

        val statMsg = if (rng.nextFloat() < statChance) {
            val delta = if (rng.nextFloat() < 0.2f) 2 else 1
            when (rng.nextInt(5)) {
                0 -> { pet.pwr += delta; "+${delta}PWR" }
                1 -> { pet.spd += delta; "+${delta}SPD" }
                2 -> { pet.def += delta; "+${delta}DEF" }
                3 -> { pet.hp += delta * 2; "+${delta * 2}HP" }
                else -> { pet.luc += delta; "+${delta}LUC" }
            }
        } else "NO STAT"

        val vitMsg = if (rng.nextFloat() < vitChance) {
            val v = VitType.entries[rng.nextInt(VitType.entries.size)]
            state.addVit(v, 1)
            "+1V-${v.name.first()}"
        } else ""

        val lvMsg = if (lvUps > 0) " LV$lvUps!" else ""
        return "+${expGain}EXP $statMsg $vitMsg$lvMsg".trim()
    }

    fun resolveWildBattle(state: CareState, pet: PetSlot, rng: Random = Random): String {
        val myPower = pet.powerScore()
        val rankBoost = (state.rankPoints / 200).coerceAtMost(3)
        val capFactor = 1.12f + rankBoost * 0.05f
        val enemyPower = (myPower * rng.nextDouble(0.80, capFactor.toDouble())).toInt().coerceAtLeast(1)
        val diffTier = ((enemyPower - myPower) / 25).coerceIn(-2, 3)

        val winProb = (0.55f - diffTier * 0.09f + pet.luc * 0.005f).coerceIn(0.20f, 0.85f)
        val won = rng.nextFloat() < winProb

        return if (won) {
            pet.wins += 1
            val rpGain = (16 + diffTier * 8).coerceAtLeast(8)
            state.rankPoints += rpGain
            val expGain = (20 + diffTier * 9).coerceAtLeast(10)
            val roll = grantExpAndRoll(state, pet, expGain, (0.62f + diffTier * 0.06f).coerceIn(0.4f, 0.9f), (0.35f + diffTier * 0.06f).coerceIn(0.2f, 0.7f), rng)
            "WILD WIN +${rpGain}RP $roll"
        } else {
            val rpLoss = (14 - diffTier * 4).coerceIn(0, 22)
            state.rankPoints = (state.rankPoints - rpLoss).coerceAtLeast(0)
            if (rng.nextFloat() < 0.25f) pet.injured = true
            "WILD LOSE -${rpLoss}RP"
        }
    }

    fun useTowerCampItem(state: CareState, pet: PetSlot, kind: String, vit: VitType? = null): Boolean {
        if (!state.towerActive || !state.towerCampOpen) return false
        val used = state.towerCampUsed
        return when (kind) {
            "FEED" -> {
                if (used.feed >= 3) return false
                used.feed += 1
                pet.hunger = (pet.hunger + 25).coerceAtMost(100)
                true
            }
            "MED" -> {
                if (used.med >= 3) return false
                used.med += 1
                pet.sick = false; pet.injured = false
                true
            }
            "VIT" -> {
                val v = vit ?: return false
                val vUsed = used.vit[v] ?: 0
                val stock = state.vitStock[v] ?: 0
                if (vUsed >= 3 || stock <= 0) return false
                used.vit[v] = vUsed + 1
                state.vitStock[v] = stock - 1
                when (v) {
                    VitType.PWR -> pet.pwr += 1
                    VitType.SPD -> pet.spd += 1
                    VitType.DEF -> pet.def += 1
                    VitType.HP  -> pet.hp += 3
                    VitType.LUC -> pet.luc += 1
                    VitType.CAL -> pet.cal += 1
                }
                true
            }
            else -> false
        }
    }

    fun stepTowerFloor(state: CareState, pet: PetSlot, nowSec: Long, rng: Random = Random): String {
        syncWeekReset(state, nowSec)
        if (!state.towerActive) {
            state.towerActive = true
            state.towerFloor = 1
            state.towerCampOpen = false
            state.towerCampUsed.reset()
        }
        val floor = state.towerFloor
        val enemyPower = pet.powerScore() + floor * 14 + (if (floor % 5 == 0) 25 else 0)
        val winProb = (0.78f - floor * 0.025f + pet.luc * 0.004f).coerceIn(0.15f, 0.90f)
        val won = rng.nextFloat() < winProb

        return if (won) {
            pet.wins += 1
            if (floor > state.towerBestFloor) state.towerBestFloor = floor
            val firstTimeThisWeek = state.towerClaimedFloors.add(floor)
            val expGain = 18 + floor * 4
            val rewardNote = if (firstTimeThisWeek) {
                val bonusVit = if (floor % 5 == 0) 2 else 1
                val v = VitType.entries[floor % VitType.entries.size]
                state.addVit(v, bonusVit)
                grantExpAndRoll(state, pet, expGain, 0.65f, 0.45f, rng) + " +${bonusVit}V-${v.name.first()}"
            } else {
                grantExpAndRoll(state, pet, expGain / 2, 0.25f, 0.0f, rng) + " (CLAIMED)"
            }
            state.towerFloor += 1
            state.towerCampOpen = true
            state.towerCampUsed.reset()
            "FL $floor OK $rewardNote"
        } else {
            state.towerCampOpen = false
            state.towerActive = false
            if (rng.nextFloat() < 0.4f) pet.injured = true
            "FL $floor FAIL (SAVE/RESET)"
        }
    }
}
