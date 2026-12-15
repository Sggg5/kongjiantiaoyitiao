package com.example.vrjumpjump.p7a3c9e1b.game

import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure game physics, geometry, special platform rules, and scoring math for VR Jump Jump.
 * Right-handed meter coordinate system (+X right, +Y up, +Z toward user).
 */
object JumpGameMath {

    /** Arena anchor in Stage space: ~0.82m ahead at natural hand height, original 1:1 tabletop scale. */
    val ARENA_ANCHOR = Vector3(0f, 0.94f, -0.82f)

    /** Platform top height (meters). */
    const val PLATFORM_HEIGHT = 0.14f

    /** Minimum / maximum charge duration (seconds). */
    const val MIN_CHARGE_SEC = 0.08f
    const val MAX_CHARGE_SEC = 1.45f

    /** Horizontal jump speed factor: distance (meters) = chargeSec * CHARGE_TO_DISTANCE. */
    const val CHARGE_TO_DISTANCE = 0.72f

    /** Duration of a jump arc in seconds. */
    const val JUMP_DURATION_SEC = 0.44f

    /** Peak height of jump arc in meters (scales slightly with distance). */
    const val BASE_JUMP_APEX = 0.24f

    /** Perfect center landing radius threshold (fraction of platform half-size). */
    const val PERFECT_RATIO = 0.28f

    /** Seconds before a FRAGILE platform collapses after landing on it. */
    const val FRAGILE_LIFETIME_SEC = 2.8f

    /** Forward glide distance (meters) when landing on an ICE platform. */
    const val ICE_SLIDE_DIST = 0.052f

    /** Charge speed multiplier when standing on a TURBO platform. */
    const val TURBO_CHARGE_MULTIPLIER = 1.55f

    /** Combo threshold to ignite FEVER x2 mode. */
    const val FEVER_COMBO_THRESHOLD = 3

    /** Number of jumps granted per FEVER trigger/refresh. */
    const val FEVER_DURATION_JUMPS = 3

    /** Points awarded for catching a mid-air collectible star (before FEVER multiplier). */
    const val STAR_BASE_POINTS = 3

    enum class JumpDirection(val dx: Float, val dz: Float) {
        FORWARD_RIGHT(0.70710677f, -0.70710677f),
        FORWARD_LEFT(-0.70710677f, -0.70710677f),
    }

    enum class PlatformShape {
        BOX,
        CYLINDER,
    }

    enum class PlatformType {
        NORMAL,
        BONUS,
        MOVING,
        SPRING,
        FRAGILE,
        ICE,
        ELEVATOR,
        TINY_GOLD,
        TURBO,
    }

    data class PlatformSpec(
        val id: Int,
        val centerX: Float,
        val centerZ: Float,
        val halfExtent: Float,
        val shape: PlatformShape,
        val paletteIndex: Int,
        val type: PlatformType = PlatformType.NORMAL,
        val moveAxisX: Float = 0f,
        val moveAxisZ: Float = 0f,
        val moveAmplitude: Float = 0f,
        val moveSpeed: Float = 0f,
        val movePhase: Float = 0f,
    ) {
        val isBonus: Boolean get() = type == PlatformType.BONUS
    }

    enum class LandingOutcome {
        STAYED_ON_CURRENT,
        LANDED_NEXT,
        PERFECT_CENTER,
        MISSED_SHORT,
        MISSED_OVER,
    }

    data class LandingEvaluation(
        val outcome: LandingOutcome,
        val pointsEarned: Int,
        val newCombo: Int,
        val triggeredFever: Boolean,
    )

    fun computeJumpDistance(chargeSeconds: Float): Float {
        val clamped = chargeSeconds.coerceIn(0f, MAX_CHARGE_SEC)
        if (clamped < MIN_CHARGE_SEC) return 0f
        return clamped * CHARGE_TO_DISTANCE
    }

    fun computeChargeRatio(chargeSeconds: Float): Float =
        (chargeSeconds / MAX_CHARGE_SEC).coerceIn(0f, 1f)

    fun sampleJumpArc(
        start: Vector3,
        end: Vector3,
        t: Float,
        extraApex: Float = 0f,
    ): Vector3 {
        val clampedT = t.coerceIn(0f, 1f)
        val horizDist = hypot(end.x - start.x, end.z - start.z)
        val apex = BASE_JUMP_APEX + horizDist * 0.25f + extraApex
        val x = start.x + (end.x - start.x) * clampedT
        val z = start.z + (end.z - start.z) * clampedT
        val y = start.y + (end.y - start.y) * clampedT + 4f * apex * clampedT * (1f - clampedT)
        return Vector3(x, y, z)
    }

    /** Compute live (x, z) of a platform at [elapsedTime], accounting for MOVING oscillation. */
    fun computePlatformPosition(spec: PlatformSpec, elapsedTime: Float): Pair<Float, Float> {
        if (spec.type != PlatformType.MOVING || spec.moveAmplitude <= 0f) {
            return spec.centerX to spec.centerZ
        }
        val offset = sin(elapsedTime * spec.moveSpeed + spec.movePhase) * spec.moveAmplitude
        return (spec.centerX + spec.moveAxisX * offset) to (spec.centerZ + spec.moveAxisZ * offset)
    }

    /** Compute live vertical Y offset of a platform at [elapsedTime], accounting for ELEVATOR oscillation. */
    fun computePlatformY(spec: PlatformSpec, elapsedTime: Float): Float {
        if (spec.type != PlatformType.ELEVATOR || spec.moveAmplitude <= 0f) {
            return 0f
        }
        return sin(elapsedTime * spec.moveSpeed + spec.movePhase) * spec.moveAmplitude
    }

    /** Generate the next platform relative to [current], progressively unlocking special mechanics. */
    fun generateNextPlatform(
        current: PlatformSpec,
        nextId: Int,
        score: Int,
        random: Random = Random.Default,
    ): PlatformSpec {
        val direction =
            if (random.nextBoolean()) JumpDirection.FORWARD_RIGHT else JumpDirection.FORWARD_LEFT

        val difficulty = (score / 65f).coerceIn(0f, 1f)
        val minHalf = 0.095f - 0.018f * difficulty
        val maxHalf = 0.136f - 0.022f * difficulty
        val halfExtent = minHalf + random.nextFloat() * (maxHalf - minHalf)

        // Progressive unlock of dynamic platform types with a smooth difficulty curve
        val type = choosePlatformType(nextId, score, current.type, random)
        val shape = when (type) {
            PlatformType.SPRING, PlatformType.TINY_GOLD -> PlatformShape.CYLINDER
            PlatformType.ICE, PlatformType.TURBO -> PlatformShape.BOX
            else -> if (random.nextFloat() < 0.38f) PlatformShape.CYLINDER else PlatformShape.BOX
        }

        // Perpendicular axis for MOVING platforms so player predicts lateral timing
        val perpX = -direction.dz
        val perpZ = direction.dx
        val isMoving = type == PlatformType.MOVING
        val isElevator = type == PlatformType.ELEVATOR
        val finalHalfExtent = when (type) {
            PlatformType.MOVING -> maxOf(halfExtent, 0.102f)
            PlatformType.ICE -> maxOf(halfExtent, 0.112f)
            PlatformType.TINY_GOLD -> 0.066f
            else -> halfExtent
        }

        val moveAmp = when {
            isMoving -> 0.055f + 0.025f * difficulty
            isElevator -> 0.065f + 0.025f * difficulty
            else -> 0f
        }
        val moveSpd = when {
            isMoving -> 1.25f + 0.55f * difficulty
            isElevator -> 1.35f + 0.50f * difficulty
            else -> 0f
        }

        // Account for 45-degree diagonal bounding radius of axis-aligned BOXes + full oscillation clearance
        // so moving platforms can NEVER clip or overlap with adjacent platforms!
        val currentEffRadius =
            if (current.shape == PlatformShape.BOX) current.halfExtent * 1.4142f else current.halfExtent
        val nextEffRadius =
            if (shape == PlatformShape.BOX) finalHalfExtent * 1.4142f else finalHalfExtent
        val movingClearance =
            (if (current.type == PlatformType.MOVING) current.moveAmplitude + 0.035f else 0f) +
                (if (isMoving) moveAmp + 0.035f else 0f)

        val minGap = 0.055f + movingClearance
        val maxGap = minGap + 0.16f + 0.09f * difficulty
        val centerDist = currentEffRadius + nextEffRadius + minGap + random.nextFloat() * (maxGap - minGap)

        val nextX = current.centerX + direction.dx * centerDist
        val nextZ = current.centerZ + direction.dz * centerDist

        return PlatformSpec(
            id = nextId,
            centerX = nextX,
            centerZ = nextZ,
            halfExtent = finalHalfExtent,
            shape = shape,
            paletteIndex = random.nextInt(0, 6),
            type = type,
            moveAxisX = if (isMoving) perpX else 0f,
            moveAxisZ = if (isMoving) perpZ else 0f,
            moveAmplitude = moveAmp,
            moveSpeed = moveSpd,
            movePhase = if (isMoving || isElevator) random.nextFloat() * 2f * PI.toFloat() else 0f,
        )
    }

    private fun choosePlatformType(
        nextId: Int,
        score: Int,
        previousType: PlatformType,
        random: Random,
    ): PlatformType {
        // Warm-up jumps 1..3: calm normal blocks with occasional gold bonus
        if (nextId <= 3) {
            return if (nextId == 3 && random.nextFloat() < 0.35f) PlatformType.BONUS else PlatformType.NORMAL
        }

        // Smooth tiered unlock curve as score rises; never repeat the same special block back-to-back
        val roll = random.nextFloat()
        val candidate = when {
            score < 8 -> when {
                roll < 0.16f -> PlatformType.BONUS
                roll < 0.30f -> PlatformType.SPRING
                roll < 0.42f -> PlatformType.ELEVATOR
                else -> PlatformType.NORMAL
            }
            score < 18 -> when {
                roll < 0.12f -> PlatformType.BONUS
                roll < 0.22f -> PlatformType.SPRING
                roll < 0.34f -> PlatformType.ELEVATOR
                roll < 0.46f -> PlatformType.MOVING
                roll < 0.56f -> PlatformType.ICE
                else -> PlatformType.NORMAL
            }
            score < 30 -> when {
                roll < 0.10f -> PlatformType.BONUS
                roll < 0.18f -> PlatformType.SPRING
                roll < 0.28f -> PlatformType.ELEVATOR
                roll < 0.40f -> PlatformType.MOVING
                roll < 0.50f -> PlatformType.ICE
                roll < 0.60f -> PlatformType.TURBO
                roll < 0.68f -> PlatformType.FRAGILE
                else -> PlatformType.NORMAL
            }
            else -> when {
                roll < 0.08f -> PlatformType.BONUS
                roll < 0.16f -> PlatformType.SPRING
                roll < 0.26f -> PlatformType.ELEVATOR
                roll < 0.38f -> PlatformType.MOVING
                roll < 0.48f -> PlatformType.ICE
                roll < 0.58f -> PlatformType.TURBO
                roll < 0.67f -> PlatformType.FRAGILE
                roll < 0.77f -> PlatformType.TINY_GOLD
                else -> PlatformType.NORMAL
            }
        }
        return if (candidate != PlatformType.NORMAL && candidate == previousType) {
            PlatformType.NORMAL
        } else {
            candidate
        }
    }

    fun isPointOnPlatform(
        x: Float,
        z: Float,
        platform: PlatformSpec,
        liveX: Float = platform.centerX,
        liveZ: Float = platform.centerZ,
    ): Boolean {
        val dx = x - liveX
        val dz = z - liveZ
        val r = platform.halfExtent + 0.016f
        return when (platform.shape) {
            PlatformShape.CYLINDER -> hypot(dx, dz) <= r
            PlatformShape.BOX -> kotlin.math.abs(dx) <= r && kotlin.math.abs(dz) <= r
        }
    }

    /** Evaluate landing on [current] vs [next] (using live positions for moving platforms). */
    fun evaluateLanding(
        landX: Float,
        landZ: Float,
        current: PlatformSpec,
        next: PlatformSpec,
        currentCombo: Int,
        feverActive: Boolean = false,
        currentLiveX: Float = current.centerX,
        currentLiveZ: Float = current.centerZ,
        nextLiveX: Float = next.centerX,
        nextLiveZ: Float = next.centerZ,
    ): LandingEvaluation {
        if (isPointOnPlatform(landX, landZ, next, nextLiveX, nextLiveZ)) {
            val distToCenter = hypot(landX - nextLiveX, landZ - nextLiveZ)
            val isPerfect = distToCenter <= next.halfExtent * PERFECT_RATIO
            val specialBonus = when (next.type) {
                PlatformType.TINY_GOLD -> 6
                PlatformType.BONUS -> 5
                PlatformType.ICE -> 3
                PlatformType.ELEVATOR -> 3
                PlatformType.TURBO -> 3
                PlatformType.SPRING -> 3
                PlatformType.MOVING -> 2
                PlatformType.FRAGILE -> 2
                PlatformType.NORMAL -> 0
            }
            val newCombo = if (isPerfect) currentCombo + 1 else 0
            val triggeredFever = isPerfect && newCombo >= FEVER_COMBO_THRESHOLD
            val multiplier = if (feverActive || triggeredFever) 2 else 1
            val basePoints = if (isPerfect) 2 * newCombo + specialBonus else 1 + specialBonus
            return LandingEvaluation(
                outcome = if (isPerfect) LandingOutcome.PERFECT_CENTER else LandingOutcome.LANDED_NEXT,
                pointsEarned = basePoints * multiplier,
                newCombo = newCombo,
                triggeredFever = triggeredFever,
            )
        }

        if (isPointOnPlatform(landX, landZ, current, currentLiveX, currentLiveZ)) {
            return LandingEvaluation(LandingOutcome.STAYED_ON_CURRENT, 0, currentCombo, false)
        }

        val vx = nextLiveX - currentLiveX
        val vz = nextLiveZ - currentLiveZ
        val targetDist = hypot(vx, vz).coerceAtLeast(0.001f)
        val proj = ((landX - currentLiveX) * vx + (landZ - currentLiveZ) * vz) / targetDist
        val outcome = if (proj < targetDist) LandingOutcome.MISSED_SHORT else LandingOutcome.MISSED_OVER
        return LandingEvaluation(outcome, 0, 0, false)
    }

    fun directionToNext(
        fromX: Float,
        fromZ: Float,
        toX: Float,
        toZ: Float,
    ): Pair<Float, Float> {
        val dx = toX - fromX
        val dz = toZ - fromZ
        val len = hypot(dx, dz).coerceAtLeast(0.0001f)
        return (dx / len) to (dz / len)
    }

    fun directionToNext(from: PlatformSpec, to: PlatformSpec): Pair<Float, Float> =
        directionToNext(from.centerX, from.centerZ, to.centerX, to.centerZ)

    fun yawDegrees(dx: Float, dz: Float): Float =
        (kotlin.math.atan2(dx.toDouble(), dz.toDouble()) * 180.0 / PI).toFloat()

    fun smoothFactor(speed: Float, dt: Float): Float =
        (1f - kotlin.math.exp(-speed * dt)).coerceIn(0f, 1f)

    fun pulse(timeSec: Float, freqHz: Float): Float =
        0.5f + 0.5f * sin(2f * PI.toFloat() * freqHz * timeSec)

    fun cosRad(rad: Float): Float = cos(rad)
}
