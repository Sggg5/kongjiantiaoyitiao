package com.example.vrjumpjump.p7a3c9e1b.game

import android.content.Context

/**
 * Pure unlock & currency rules for the in-game Coin Shop.
 */
object ShopCatalog {
    fun skinPrice(skin: ArenaThemeSkin): Int = when (skin) {
        ArenaThemeSkin.ARCHITECTURAL -> 0
        ArenaThemeSkin.ZEN_KYOTO -> 300
        ArenaThemeSkin.CUTE_PASTEL -> 500
        ArenaThemeSkin.DESERT_SANDSTONE -> 750
        ArenaThemeSkin.GLACIER_PALACE -> 1050
        ArenaThemeSkin.ROYAL_OBSIDIAN -> 1500
    }

    fun pawnPrice(preset: PawnPreset): Int = when (preset) {
        PawnPreset.CLASSIC -> 0
        PawnPreset.ROBOT -> 200
        PawnPreset.ROCKET -> 450
        PawnPreset.CRYSTAL -> 700
        PawnPreset.PAGODA -> 950
        PawnPreset.KNIGHT -> 1250
        PawnPreset.ASTRONAUT -> 1600
    }

    fun trailPrice(trail: TrailStyle): Int = when (trail) {
        TrailStyle.NONE -> 0
        TrailStyle.ICE_SILK -> 150
        TrailStyle.EMERALD_MIST -> 300
        TrailStyle.GOLD_COMET -> 480
        TrailStyle.SAKURA_NEON -> 680
        TrailStyle.CRIMSON_FLAME -> 920
        TrailStyle.AMETHYST_STAR -> 1200
        TrailStyle.AURORA_PRISM -> 1800
    }

    fun defaultUnlockedSkins(): Set<String> = setOf(ArenaThemeSkin.ARCHITECTURAL.name)
    fun defaultUnlockedPawns(): Set<String> = setOf(PawnPreset.CLASSIC.name)
    fun defaultUnlockedTrails(): Set<String> = setOf(TrailStyle.NONE.name)
}

data class ShopSnapshot(
    val coins: Int,
    val unlockedSkins: Set<String>,
    val unlockedPawns: Set<String>,
    val unlockedTrails: Set<String>,
    val equippedSkin: ArenaThemeSkin,
    val equippedPawn: PawnPreset,
    val equippedTrail: TrailStyle,
)

/**
 * SharedPreferences persistence for player coins, unlocked items, and equipped loadout.
 */
class ShopStore(context: Context) {

    private val prefs = context.getSharedPreferences("vr_jump_jump_shop_v1", Context.MODE_PRIVATE)

    fun load(): ShopSnapshot {
        val coins = prefs.getInt(KEY_COINS, 0).coerceAtLeast(0)
        val skins = (prefs.getStringSet(KEY_SKINS, null) ?: emptySet()) + ShopCatalog.defaultUnlockedSkins()
        val pawns = (prefs.getStringSet(KEY_PAWNS, null) ?: emptySet()) + ShopCatalog.defaultUnlockedPawns()
        val trails = (prefs.getStringSet(KEY_TRAILS, null) ?: emptySet()) + ShopCatalog.defaultUnlockedTrails()

        val equippedSkin = prefs.getString(KEY_EQUIPPED_SKIN, null)
            ?.let { name -> ArenaThemeSkin.entries.firstOrNull { it.name == name && it.name in skins } }
            ?: ArenaThemeSkin.ARCHITECTURAL
        val equippedPawn = prefs.getString(KEY_EQUIPPED_PAWN, null)
            ?.let { name -> PawnPreset.entries.firstOrNull { it.name == name && it.name in pawns } }
            ?: PawnPreset.CLASSIC
        val equippedTrail = prefs.getString(KEY_EQUIPPED_TRAIL, null)
            ?.let { name -> TrailStyle.entries.firstOrNull { it.name == name && it.name in trails } }
            ?: TrailStyle.NONE

        return ShopSnapshot(
            coins = coins,
            unlockedSkins = skins,
            unlockedPawns = pawns,
            unlockedTrails = trails,
            equippedSkin = equippedSkin,
            equippedPawn = equippedPawn,
            equippedTrail = equippedTrail,
        )
    }

    fun saveCoins(coins: Int) {
        prefs.edit().putInt(KEY_COINS, coins.coerceAtLeast(0)).apply()
    }

    fun saveUnlockedSkins(skins: Set<String>) {
        prefs.edit().putStringSet(KEY_SKINS, skins.toSet()).apply()
    }

    fun saveUnlockedPawns(pawns: Set<String>) {
        prefs.edit().putStringSet(KEY_PAWNS, pawns.toSet()).apply()
    }

    fun saveUnlockedTrails(trails: Set<String>) {
        prefs.edit().putStringSet(KEY_TRAILS, trails.toSet()).apply()
    }

    fun saveEquipped(skin: ArenaThemeSkin, pawn: PawnPreset, trail: TrailStyle) {
        prefs.edit()
            .putString(KEY_EQUIPPED_SKIN, skin.name)
            .putString(KEY_EQUIPPED_PAWN, pawn.name)
            .putString(KEY_EQUIPPED_TRAIL, trail.name)
            .apply()
    }

    private companion object {
        const val KEY_COINS = "coins"
        const val KEY_SKINS = "unlocked_skins"
        const val KEY_PAWNS = "unlocked_pawns"
        const val KEY_TRAILS = "unlocked_trails"
        const val KEY_EQUIPPED_SKIN = "equipped_skin"
        const val KEY_EQUIPPED_PAWN = "equipped_pawn"
        const val KEY_EQUIPPED_TRAIL = "equipped_trail"
    }
}
