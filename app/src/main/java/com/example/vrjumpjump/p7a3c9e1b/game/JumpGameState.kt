package com.example.vrjumpjump.p7a3c9e1b.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Vector3

enum class GamePhase {
    READY,
    CHARGING,
    JUMPING,
    SLIDING,
    FALLING,
    GAME_OVER,
}

enum class PawnPreset(val displayName: String) {
    CLASSIC("黑曜石棋子"),
    ROBOT("迷你机器人"),
    ROCKET("星际小火箭"),
    CRYSTAL("水晶皇冠"),
    PAGODA("东方宝塔"),
    KNIGHT("黄金战棋"),
    ASTRONAUT("太空漫步者");

    fun next(): PawnPreset = entries[(ordinal + 1) % entries.size]
}

enum class ArenaThemeSkin(val displayName: String) {
    ARCHITECTURAL("极简建筑"),
    ZEN_KYOTO("禅意木石"),
    CUTE_PASTEL("清新萌趣"),
    DESERT_SANDSTONE("大漠砂岩"),
    GLACIER_PALACE("冰川琉璃"),
    ROYAL_OBSIDIAN("黑金殿堂"),
}

enum class TrailStyle(val displayName: String) {
    NONE("朴素无拖尾"),
    ICE_SILK("冰蓝流光"),
    EMERALD_MIST("翡翠青岚"),
    GOLD_COMET("流金彗星"),
    SAKURA_NEON("樱粉星尘"),
    CRIMSON_FLAME("赤焰流星"),
    AMETHYST_STAR("紫晶星河"),
    AURORA_PRISM("极光幻彩"),
}

enum class PanelTab(val label: String) {
    SKIN("棋盘"),
    PAWN("棋子"),
    TRAIL("拖尾"),
    RANK("排行"),
}

/**
 * Compose-observable UI state synchronized from the ECS JumpGameSystem.
 */
class JumpHudState {
    var score by mutableIntStateOf(0)
    var bestScore by mutableIntStateOf(0)
    var combo by mutableIntStateOf(0)
    var maxCombo by mutableIntStateOf(0)
    var feverRemaining by mutableIntStateOf(0)
    var starsCollected by mutableIntStateOf(0)
    var fragileCountdownSec by mutableFloatStateOf(-1f)
    var activePlatformBadge by mutableStateOf<String?>(null)
    var chargeRatio by mutableFloatStateOf(0f)
    var phase by mutableStateOf(GamePhase.READY)
    var soundEnabled by mutableStateOf(true)
    var heightOffsetMeters by mutableFloatStateOf(0f)
    var isMenuExpanded by mutableStateOf(false)
    var isImmersiveVr by mutableStateOf(false)
    var activeTab by mutableStateOf(PanelTab.SKIN)
    var themeSkin by mutableStateOf(ArenaThemeSkin.ARCHITECTURAL)
    var pawnPreset by mutableStateOf(PawnPreset.CLASSIC)
    var trailStyle by mutableStateOf(TrailStyle.NONE)
    var coins by mutableIntStateOf(0)
    var unlockedSkins by mutableStateOf(ShopCatalog.defaultUnlockedSkins())
    var unlockedPawns by mutableStateOf(ShopCatalog.defaultUnlockedPawns())
    var unlockedTrails by mutableStateOf(ShopCatalog.defaultUnlockedTrails())
    var customModelName by mutableStateOf<String?>(null)
    var isLoadingModel by mutableStateOf(false)
    var scannedModels by mutableStateOf<List<ModelSource>>(emptyList())
    var modelsDirHint by mutableStateOf("Android/data/com.example.vrjumpjump.p7a3c9e1b/files/models")
    var playerName by mutableStateOf("PICO 玩家")
    var leaderboard by mutableStateOf<List<LeaderboardEntry>>(LeaderboardRanker.defaultBenchmarks())
    var lastRecordedEntryId by mutableStateOf<Long?>(null)
    var feedback by mutableStateOf("裸手捏合长按、手柄 Grip/A/X 键或按住下方蓄力区即可起跳！")
    var jumpsCount by mutableIntStateOf(0)
}

/**
 * Runtime ECS state attached to the arena root entity and driven by [JumpGameSystem].
 */
class JumpGameComponent(
    val hudState: JumpHudState,
    val soundEngine: JumpSoundEngine,
    val arenaRoot: Entity,
    val worldRoot: Entity,
    val keyLightEntity: Entity,
    val skyFillLightEntity: Entity,
    val playerEntity: Entity,
    val playerVisualSlot: Entity,
    val chargeOrbEntity: Entity,
    val chargeRingEntity: Entity,
    val chargeCoreMaterial: UnlitMaterial,
    val chargeAuraMaterial: UnlitMaterial,
    val landingRippleEntity: Entity,
    val rippleMaterial: UnlitMaterial,
    val airStarEntity: Entity,
    val aimingDots: List<Entity>,
    val burstParticles: List<BurstParticle>,
    val burstMaterial: UnlitMaterial,
    val trailNodes: List<TrailNode>,
    val trailMaterial: UnlitMaterial,
    val vrEnvironmentRoot: Entity,
    val vrSkyMaterial: UnlitMaterial,
    val vrHorizonMaterial: UnlitMaterial,
    val vrFloorMaterial: com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial,
    val vrAccentMaterial: com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial,
    val ambientFloaters: MutableList<AmbientFloater>,
) : Component() {

    var unifiedPanelEntity: Entity? = null
    var onRoundFinished: ((score: Int, maxCombo: Int) -> Unit)? = null
    var onCoinsEarned: ((deltaCoins: Int) -> Unit)? = null

    /** Smooth vertical ergonomic offset in meters (applies to 3D arena + unified panel). */
    var heightOffsetMeters = 0f
    var targetHeightOffsetMeters = 0f
    var themeSkin: ArenaThemeSkin = ArenaThemeSkin.ARCHITECTURAL
    var trailStyle: TrailStyle = TrailStyle.NONE

    /** Continuous vertical velocity from controller thumbstick Y (-1..1). */
    @Volatile var thumbstickHeightInput = 0f
    @Volatile var pendingHeightStepDelta = 0f
    @Volatile var pendingResetHeight = false
    @Volatile var pendingThemeSkin: ArenaThemeSkin? = null

    data class LivePlatform(
        val spec: JumpGameMath.PlatformSpec,
        val entity: Entity,
        var targetY: Float = 0f,
        var currentX: Float = spec.centerX,
        var currentY: Float = 0f,
        var currentZ: Float = spec.centerZ,
    )

    data class BurstParticle(
        val entity: Entity,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vz: Float = 0f,
    )

    data class TrailNode(
        val entity: Entity,
        var age: Float = -1f,
        var maxAge: Float = 0.30f,
        var posX: Float = 0f,
        var posY: Float = 0f,
        var posZ: Float = 0f,
        var baseScale: Float = 1f,
    )

    data class AmbientFloater(
        val entity: Entity,
        val basePosition: Vector3,
        val bobAmplitude: Float,
        val bobSpeed: Float,
        val spinSpeed: Float,
        val phaseOffset: Float,
    )

    val platforms = mutableListOf<LivePlatform>()
    var currentIndex = 0
    var nextPlatformId = 1

    var phase: GamePhase = GamePhase.READY
    var chargeSeconds = 0f
    var chargeRatio = 0f
    var lastChargeColorMode = -1
    var lastTrailColorMode = -1
    var chargeSoundTimer = 0f
    var elapsedTime = 0f

    // Jump animation state
    var jumpElapsed = 0f
    var jumpDuration = JumpGameMath.JUMP_DURATION_SEC
    var jumpExtraApex = 0f
    var isSpringAutoJump = false
    var jumpStart = Vector3.ZERO
    var jumpEnd = Vector3.ZERO
    var jumpDirX = 0f
    var jumpDirZ = -1f

    // Mid-air collectible star state
    var starActive = false
    var starPosition = Vector3.ZERO

    // Fragile platform collapse timer (-1f when not on a fragile block)
    var fragileTimer = -1f
    var fragileTickAccumulator = 0f
    var collapsingPlatformIndex = -1

    // FEVER x2 state
    var feverRemaining = 0

    // Ice slide animation state
    var slideElapsed = 0f
    var slideDuration = 0.24f
    var slideStart = Vector3.ZERO
    var slideEnd = Vector3.ZERO

    // Fall animation state
    var fallElapsed = 0f
    var fallVelocityY = 0f
    var fallHorizontalDirX = 0f
    var fallHorizontalDirZ = 0f
    var fallTiltAngle = 0f

    // Camera/world follow smoothing
    var worldOffsetX = 0f
    var worldOffsetY = 0f
    var worldOffsetZ = 0f
    var targetWorldOffsetX = 0f
    var targetWorldOffsetY = 0f
    var targetWorldOffsetZ = 0f

    // Landing ripple & burst particle animation
    var rippleElapsed = -1f
    var rippleDuration = 0.55f
    var burstElapsed = -1f
    var burstDuration = 0.60f
    var trailSpawnAccum = 0f
    var trailCursor = 0

    // Pending commands from SpatialUI / Controller callbacks (consumed on main thread in ECS update)
    @Volatile var pendingStartCharge = false
    @Volatile var pendingReleaseCharge = false
    @Volatile var pendingRestart = false

    override fun clone(): Component {
        return JumpGameComponent(
            hudState = hudState,
            soundEngine = soundEngine,
            arenaRoot = arenaRoot,
            worldRoot = worldRoot,
            keyLightEntity = keyLightEntity,
            skyFillLightEntity = skyFillLightEntity,
            playerEntity = playerEntity,
            playerVisualSlot = playerVisualSlot,
            chargeOrbEntity = chargeOrbEntity,
            chargeRingEntity = chargeRingEntity,
            chargeCoreMaterial = chargeCoreMaterial,
            chargeAuraMaterial = chargeAuraMaterial,
            landingRippleEntity = landingRippleEntity,
            rippleMaterial = rippleMaterial,
            airStarEntity = airStarEntity,
            aimingDots = aimingDots,
            burstParticles = burstParticles,
            burstMaterial = burstMaterial,
            trailNodes = trailNodes,
            trailMaterial = trailMaterial,
            vrEnvironmentRoot = vrEnvironmentRoot,
            vrSkyMaterial = vrSkyMaterial,
            vrHorizonMaterial = vrHorizonMaterial,
            vrFloorMaterial = vrFloorMaterial,
            vrAccentMaterial = vrAccentMaterial,
            ambientFloaters = ambientFloaters.toMutableList(),
        )
    }
}
