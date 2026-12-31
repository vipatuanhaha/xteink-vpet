package com.xteink.vpet

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private lateinit var petView: PetView
    private var state: CareState = CareState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ensureInitialPets(state)

        petView = PetView(this) { action ->
            handlePetAction(action)
        }
        syncViewState()
        setContentView(petView)
        enableImmersiveMode()
    }

    private fun handlePetAction(action: String) {
        val activeSlot = state.activeSlot
        val pet = state.pets[activeSlot] ?: return

        when (action) {
            "FEED" -> {
                pet.hunger = min(100, pet.hunger + 25)
                pet.exp += 6
                levelUpIfNeeded(pet)
                state.lastNote = "$activeSlot ${pet.speciesId.uppercase()} EAT +25 HGR"
                petView.triggerActionFx("EAT", activeSlot, 700L)
            }

            "CLEAN" -> {
                pet.poopCount = 0
                pet.exp += 4
                levelUpIfNeeded(pet)
                state.lastNote = "$activeSlot CLEANED"
                petView.triggerActionFx("CLN", activeSlot, 700L)
            }

            "MED" -> {
                pet.sick = false
                pet.injured = false
                state.lastNote = "$activeSlot HEALED"
                petView.triggerActionFx("MED", activeSlot, 700L)
            }

            "TRAIN" -> {
                pet.trainCount += 1
                pet.pwr += 1
                pet.exp += 12
                levelUpIfNeeded(pet)
                state.lastNote = "$activeSlot TRAIN +1 PWR"
                petView.triggerActionFx("TRN", activeSlot, 900L)
            }

            "BATTLE" -> {
                petView.showModeBar = !petView.showModeBar
                state.lastNote = if (petView.showModeBar) {
                    "SELECT VS MODE"
                } else {
                    "VS BAR CLOSED"
                }
            }

            "SLEEP" -> {
                pet.manualSleep = !pet.manualSleep
                state.lastNote = if (pet.manualSleep) {
                    "$activeSlot SLEEPING"
                } else {
                    "$activeSlot AWAKE"
                }
            }

            "EVO" -> {
                val nextSpecies = nextEvolutionOf(pet.speciesId)
                if (nextSpecies != null && pet.lv >= 5) {
                    pet.speciesId = nextSpecies
                    pet.pwr += 2
                    pet.spd += 2
                    pet.def += 2
                    state.lastNote = "EVO -> ${nextSpecies.uppercase()}"
                    petView.triggerActionFx("EVO", activeSlot, 900L)
                } else {
                    state.lastNote = "EVO NOT READY (LV5)"
                }
            }

            "REFRESH" -> {
                petView.showModeBar = false
                petView.battleBannerText = null
                petView.battleHitFlash = false
                petView.battleFlashSlot = null
                state.lastNote = "UI REFRESHED"
            }

            "MODE_TEAM", "MODE_WILD", "MODE_TOWER" -> {
                val targetSlot = if (activeSlot == 'A') 'B' else 'A'
                pet.wins += 1
                pet.exp += 15
                state.rankPoints += 10
                levelUpIfNeeded(pet)
                petView.showModeBar = false
                petView.battleFlashSlot = targetSlot
                state.lastNote = "$action WIN +10 RK"
                petView.triggerActionFx("VS", activeSlot, 1100L)
            }

            "CAMP_FEED" -> {
                if (state.towerCampUsed.feed < 3) {
                    state.towerCampUsed.feed += 1
                    pet.hunger = min(100, pet.hunger + 25)
                    state.lastNote = "CAMP FEED ${state.towerCampUsed.feed}/3"
                    petView.triggerActionFx("EAT", activeSlot, 700L)
                } else {
                    state.lastNote = "CAMP FEED LIMIT 3/3"
                }
            }

            "CAMP_MED" -> {
                if (state.towerCampUsed.med < 3) {
                    state.towerCampUsed.med += 1
                    pet.sick = false
                    pet.injured = false
                    state.lastNote = "CAMP MED ${state.towerCampUsed.med}/3"
                    petView.triggerActionFx("MED", activeSlot, 700L)
                } else {
                    state.lastNote = "CAMP MED LIMIT 3/3"
                }
            }

            "CAMP_VIT_NEXT" -> {
                val order = VitType.entries
                val idx = order.indexOf(petView.selectedCampVit)
                petView.selectedCampVit = order[(idx + 1) % order.size]
                state.lastNote = "VIT: ${petView.selectedCampVit.name}"
            }

            "CAMP_VIT_USE" -> {
                val vit = petView.selectedCampVit
                val stock = state.vitStock[vit] ?: 0
                val used = state.towerCampUsed.vit[vit] ?: 0
                if (stock > 0 && used < 3) {
                    state.vitStock[vit] = stock - 1
                    state.towerCampUsed.vit[vit] = used + 1
                    applyVit(pet, vit)
                    state.lastNote = "USED ${vit.name} (${used + 1}/3)"
                } else {
                    state.lastNote = "VIT LIMIT OR EMPTY"
                }
            }

            "CAMP_NEXT" -> {
                state.towerFloor += 1
                state.towerBestFloor = max(state.towerBestFloor, state.towerFloor)
                state.towerCampUsed.reset()
                state.lastNote = "FLOOR ${state.towerFloor}"
            }

            "CAMP_SAVE" -> {
                state.towerCampOpen = false
                state.lastNote = "CAMP SAVED"
            }

            "CAMP_ABANDON" -> {
                state.towerActive = false
                state.towerCampOpen = false
                state.towerFloor = 1
                state.towerCampUsed.reset()
                state.lastNote = "TOWER RESET"
            }
        }

        syncViewState()
        petView.invalidate()
    }

    private fun applyVit(pet: PetSlot, vit: VitType) {
        when (vit) {
            VitType.PWR -> pet.pwr += 2
            VitType.SPD -> pet.spd += 2
            VitType.DEF -> pet.def += 2
            VitType.HP -> pet.hp += 10
            VitType.LUC -> pet.luc += 2
            VitType.CAL -> pet.cal += 2
        }
    }

    private fun levelUpIfNeeded(pet: PetSlot) {
        while (pet.exp >= pet.needExp()) {
            pet.exp -= pet.needExp()
            pet.lv += 1
            pet.hp += 5
            pet.pwr += 1
        }
    }

    private fun nextEvolutionOf(speciesId: String): String? = when (speciesId) {
        "dm_botamon" -> "dm_koromon"
        "dm_koromon" -> "dm_agumon"
        "pk_bulbasaur" -> "pk_ivysaur"
        "pk_ivysaur" -> "pk_venusaur"
        "pk_pikachu" -> "pk_raichu"
        else -> null
    }

    private fun ensureInitialPets(careState: CareState) {
        if (!careState.pets.containsKey('A')) {
            careState.pets['A'] = PetSlot(
                slot = 'A',
                speciesId = "dm_agumon",
                xNorm = 0.34f,
                dir = 1
            )
        }
        if (!careState.pets.containsKey('B')) {
            careState.pets['B'] = PetSlot(
                slot = 'B',
                speciesId = "pk_pikachu",
                xNorm = 0.66f,
                dir = -1
            )
        }
    }

    private fun syncViewState() {
        petView.state = state
        val activePet = state.pets[state.activeSlot]
        val nextEvo = activePet?.let { nextEvolutionOf(it.speciesId) }
        petView.evoHintText = if (nextEvo != null) {
            "EVO: ${nextEvo.uppercase()} (LV5)"
        } else {
            "EVO: MAX"
        }
    }

    private fun enableImmersiveMode() {
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.WHITE
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.WHITE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { ctrl ->
                ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                ctrl.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }
}
