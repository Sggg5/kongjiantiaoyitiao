package com.example.vrjumpjump.p7a3c9e1b.game

import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * ECS System driving VR Jump Jump per-frame simulation:
 * - Third-person tabletop diorama & First-person full-scale VR leap modes
 * - Dynamic platforms: Moving Islands, Spring Auto-Bounce Pads, Fragile Collapsing Blocks, Golden Bonus
 * - Mid-air collectible 3D golden stars
 * - FEVER x2 combo mode (3 consecutive Perfect Centers)
 * - Hold-to-charge squash, glowing 3D aiming trajectory arc, ripples & burst particles
 */
class JumpGameSystem : System() {

    override fun update(context: SceneUpdateContext) {
        val dt = context.deltaTime.coerceIn(0f, 0.05f)
        val entities = context.scene.queryEntity(
            EntityQueryCondition.hasComponent(JumpGameComponent::class.java)
        )
        for (entity in entities) {
            val comp = entity.components[JumpGameComponent::class.java] ?: continue
            stepGame(comp, dt)
        }
    }

    private fun stepGame(comp: JumpGameComponent, dt: Float) {
        comp.elapsedTime += dt

        updateAmbientFloaters(comp)
        updateHeightOffset(comp, dt)
        updateMovingPlatforms(comp)
        updateAirStar(comp)
        updateChargeOrbVisual(comp)

        val nextSkin = comp.pendingThemeSkin
        if (nextSkin != null) {
            comp.pendingThemeSkin = null
            JumpSceneBuilder.applyThemeSkin(comp, nextSkin)
        }

        if (comp.pendingRestart) {
            comp.pendingRestart = false
            comp.pendingStartCharge = false
            comp.pendingReleaseCharge = false
            JumpSceneBuilder.resetGameEntities(comp)
            return
        }

        if (comp.pendingStartCharge) {
            comp.pendingStartCharge = false
            if (comp.phase == GamePhase.READY) {
                comp.phase = GamePhase.CHARGING
                comp.chargeSeconds = 0f
                comp.chargeSoundTimer = 0f
                comp.hudState.phase = GamePhase.CHARGING
                comp.hudState.feedback = "蓄力中… 凭手感松开起跳！"
                comp.soundEngine.playChargeTick(0f)
            }
        }

        if (comp.pendingReleaseCharge) {
            comp.pendingReleaseCharge = false
            if (comp.phase == GamePhase.CHARGING) {
                launchJump(comp)
            }
        }

        when (comp.phase) {
            GamePhase.READY -> {
                updateIdle(comp)
                updateFragileCountdown(comp, dt)
            }
            GamePhase.CHARGING -> {
                updateCharging(comp, dt)
                updateFragileCountdown(comp, dt)
            }
            GamePhase.JUMPING -> updateJumping(comp, dt)
            GamePhase.SLIDING -> updateSliding(comp, dt)
            GamePhase.FALLING -> updateFalling(comp, dt)
            GamePhase.GAME_OVER -> Unit
        }

        // Smoothly slide worldRoot toward target offset
        val lerp = JumpGameMath.smoothFactor(speed = 6.0f, dt = dt)
        comp.worldOffsetX += (comp.targetWorldOffsetX - comp.worldOffsetX) * lerp
        comp.worldOffsetY += (comp.targetWorldOffsetY - comp.worldOffsetY) * lerp
        comp.worldOffsetZ += (comp.targetWorldOffsetZ - comp.worldOffsetZ) * lerp
        comp.worldRoot.components[TransformComponent::class.java]?.position =
            Vector3(comp.worldOffsetX, comp.worldOffsetY, comp.worldOffsetZ)

        // Update platform transforms (live moving X/Z + bounce Y + fragile shake/drop)
        for ((idx, live) in comp.platforms.withIndex()) {
            val tf = live.entity.components[TransformComponent::class.java] ?: continue
            var jitterX = 0f
            var jitterZ = 0f
            if (idx == comp.currentIndex && comp.fragileTimer > 0f &&
                (comp.phase == GamePhase.READY || comp.phase == GamePhase.CHARGING)
            ) {
                val urgency = (1f - comp.fragileTimer / JumpGameMath.FRAGILE_LIFETIME_SEC).coerceIn(0f, 1f)
                val amp = 0.008f * urgency
                jitterX = sin(comp.elapsedTime * 58f) * amp
                jitterZ = cos(comp.elapsedTime * 51f) * amp
            }
            val desiredY = live.currentY + live.targetY
            val newY = if (idx == comp.collapsingPlatformIndex) {
                tf.position.y - 1.9f * dt
            } else {
                tf.position.y + (desiredY - tf.position.y) * JumpGameMath.smoothFactor(14f, dt)
            }
            tf.position = Vector3(live.currentX + jitterX, newY, live.currentZ + jitterZ)
        }

        updateRipple(comp, dt)
        updateBurstParticles(comp, dt)
        updateJumpTrail(comp, dt)
    }

    /** Gentle idle float + tactile press squash on the dedicated 3D Charge Orb. */
    private fun updateChargeOrbVisual(comp: JumpGameComponent) {
        val bob = sin(comp.elapsedTime * 2.2f) * 0.008f
        val isCharging = comp.phase == GamePhase.CHARGING
        val ratio = comp.chargeRatio
        val s = if (isCharging) 1f - 0.25f * ratio else 1f
        comp.chargeOrbEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(0f, -0.06f + bob - (if (isCharging) 0.025f * ratio else 0f), 0.36f)
            eulerAngles = EulerAngles(0f, (comp.elapsedTime * 35f) % 360f, 0f)
            scaleVector = Vector3(s, s, s)
        }
    }

    private fun updateMovingPlatforms(comp: JumpGameComponent) {
        val currentLive = comp.platforms.getOrNull(comp.currentIndex)
        val prevCurrentX = currentLive?.currentX ?: 0f
        val prevCurrentZ = currentLive?.currentZ ?: 0f

        for (live in comp.platforms) {
            if (live.spec.type == JumpGameMath.PlatformType.MOVING) {
                val (nx, nz) = JumpGameMath.computePlatformPosition(live.spec, comp.elapsedTime)
                live.currentX = nx
                live.currentZ = nz
            } else if (live.spec.type == JumpGameMath.PlatformType.ELEVATOR) {
                live.currentY = JumpGameMath.computePlatformY(live.spec, comp.elapsedTime)
            }
        }

        // Carry player smoothly if standing/charging on a moving or elevator platform
        if (currentLive != null && (comp.phase == GamePhase.READY || comp.phase == GamePhase.CHARGING)) {
            if (currentLive.spec.type == JumpGameMath.PlatformType.MOVING) {
                val dx = currentLive.currentX - prevCurrentX
                val dz = currentLive.currentZ - prevCurrentZ
                comp.playerEntity.components[TransformComponent::class.java]?.apply {
                    position = Vector3(position.x + dx, position.y, position.z + dz)
                }
            } else if (currentLive.spec.type == JumpGameMath.PlatformType.ELEVATOR && comp.phase == GamePhase.READY) {
                comp.playerEntity.components[TransformComponent::class.java]?.apply {
                    position = Vector3(position.x, currentLive.currentY, position.z)
                }
            }
        }
    }

    private fun updateFragileCountdown(comp: JumpGameComponent, dt: Float) {
        if (comp.fragileTimer < 0f) return
        comp.fragileTimer -= dt
        val quantized = (kotlin.math.ceil(comp.fragileTimer.coerceAtLeast(0f) * 10f) / 10f)
        if (quantized != comp.hudState.fragileCountdownSec) {
            comp.hudState.fragileCountdownSec = quantized
        }

        comp.fragileTickAccumulator += dt
        if (comp.fragileTickAccumulator >= 0.5f && comp.fragileTimer > 0f) {
            comp.fragileTickAccumulator = 0f
            comp.soundEngine.playFragileTick()
        }

        if (comp.fragileTimer <= 0f) {
            // Fragile block collapses beneath the player!
            comp.fragileTimer = -1f
            comp.hudState.fragileCountdownSec = -1f
            comp.collapsingPlatformIndex = comp.currentIndex
            hideAimingDots(comp)
            comp.chargeRingEntity.components[TransformComponent::class.java]?.scaleVector =
                Vector3(0.001f, 0.001f, 0.001f)
            comp.phase = GamePhase.FALLING
            comp.fallElapsed = 0f
            comp.fallVelocityY = -0.3f
            comp.fallTiltAngle = 0f
            comp.fallHorizontalDirX = 0f
            comp.fallHorizontalDirZ = 0f
            comp.hudState.combo = 0
            comp.feverRemaining = 0
            comp.hudState.feverRemaining = 0
            comp.hudState.phase = GamePhase.FALLING
            comp.soundEngine.playFall()
            comp.hudState.feedback = "限时方块塌陷了！下次要更快起跳！"
        }
    }

    private fun updateAirStar(comp: JumpGameComponent) {
        if (!comp.starActive) return
        val bobY = sin(comp.elapsedTime * 3.5f) * 0.014f
        val pulse = 1.0f + 0.12f * sin(comp.elapsedTime * 5.0f)
        comp.airStarEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(comp.starPosition.x, comp.starPosition.y + bobY, comp.starPosition.z)
            eulerAngles = EulerAngles(0f, (comp.elapsedTime * 110f) % 360f, 0f)
            scaleVector = Vector3(pulse, pulse, pulse)
        }
    }

    private fun maybeSpawnAirStar(comp: JumpGameComponent) {
        val current = comp.platforms.getOrNull(comp.currentIndex)
        val next = comp.platforms.getOrNull(comp.currentIndex + 1)
        if (current == null || next == null || comp.hudState.jumpsCount < 1 || Random.nextFloat() > 0.28f) {
            comp.starActive = false
            comp.airStarEntity.components[TransformComponent::class.java]?.scaleVector =
                Vector3(0.001f, 0.001f, 0.001f)
            return
        }
        val start = Vector3(current.currentX, 0f, current.currentZ)
        val end = Vector3(next.currentX, 0f, next.currentZ)
        // Place star right at the parabolic apex between current and next platform
        comp.starPosition = JumpGameMath.sampleJumpArc(start, end, 0.5f)
        comp.starActive = true
        comp.airStarEntity.components[TransformComponent::class.java]?.apply {
            position = comp.starPosition
            scaleVector = Vector3(1f, 1f, 1f)
        }
    }

    private fun updateHeightOffset(comp: JumpGameComponent, dt: Float) {
        if (comp.pendingResetHeight) {
            comp.pendingResetHeight = false
            comp.pendingHeightStepDelta = 0f
            comp.targetHeightOffsetMeters = 0f
        }
        val stepDelta = comp.pendingHeightStepDelta
        if (stepDelta != 0f) {
            comp.pendingHeightStepDelta = 0f
            comp.targetHeightOffsetMeters = (comp.targetHeightOffsetMeters + stepDelta)
                .coerceIn(JumpSceneBuilder.MIN_HEIGHT_OFFSET, JumpSceneBuilder.MAX_HEIGHT_OFFSET)
        }
        val stickY = comp.thumbstickHeightInput
        if (kotlin.math.abs(stickY) > 0.18f) {
            comp.targetHeightOffsetMeters = (comp.targetHeightOffsetMeters + stickY * 0.55f * dt)
                .coerceIn(JumpSceneBuilder.MIN_HEIGHT_OFFSET, JumpSceneBuilder.MAX_HEIGHT_OFFSET)
        }

        if (kotlin.math.abs(comp.targetHeightOffsetMeters - comp.heightOffsetMeters) > 0.0005f) {
            comp.heightOffsetMeters +=
                (comp.targetHeightOffsetMeters - comp.heightOffsetMeters) * JumpGameMath.smoothFactor(10f, dt)
            comp.hudState.heightOffsetMeters = comp.heightOffsetMeters
            JumpSceneBuilder.applyPanelHeight(comp)
        }
    }

    private fun updateAmbientFloaters(comp: JumpGameComponent) {
        val t = comp.elapsedTime
        val feverSpeedMult = if (comp.feverRemaining > 0) 2.6f else 1.0f
        for (floater in comp.ambientFloaters) {
            val bobY = sin(t * floater.bobSpeed * feverSpeedMult + floater.phaseOffset) * floater.bobAmplitude
            floater.entity.components[TransformComponent::class.java]?.apply {
                position = Vector3(
                    floater.basePosition.x,
                    floater.basePosition.y + bobY,
                    floater.basePosition.z,
                )
                eulerAngles = EulerAngles(
                    (t * floater.spinSpeed * feverSpeedMult * 0.5f) % 360f,
                    (t * floater.spinSpeed * feverSpeedMult) % 360f,
                    0f,
                )
            }
        }
    }

    private fun updateIdle(comp: JumpGameComponent) {
        val breath = 1f + 0.025f * (JumpGameMath.pulse(comp.elapsedTime, 1.2f) - 0.5f)
        comp.playerEntity.components[TransformComponent::class.java]?.scaleVector =
            Vector3(1f, breath, 1f)
    }

    private fun updateCharging(comp: JumpGameComponent, dt: Float) {
        val currentPlatform = comp.platforms.getOrNull(comp.currentIndex) ?: return
        val chargeRate = if (currentPlatform.spec.type == JumpGameMath.PlatformType.TURBO) {
            JumpGameMath.TURBO_CHARGE_MULTIPLIER
        } else {
            1.0f
        }
        comp.chargeSeconds = (comp.chargeSeconds + dt * chargeRate).coerceAtMost(JumpGameMath.MAX_CHARGE_SEC)
        val ratio = JumpGameMath.computeChargeRatio(comp.chargeSeconds)
        comp.chargeRatio = ratio

        comp.chargeSoundTimer += dt
        if (comp.chargeSoundTimer >= 0.095f) {
            comp.chargeSoundTimer = 0f
            comp.soundEngine.playChargeTick(ratio)
        }

        val scaleY = 1f - 0.44f * ratio
        val scaleXZ = 1f + 0.24f * ratio
        val platformSink = -0.028f * ratio

        currentPlatform.targetY = platformSink
        val surfaceY = currentPlatform.currentY + platformSink

        val playerPos = comp.playerEntity.components[TransformComponent::class.java]?.position ?: return
        comp.playerEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(playerPos.x, surfaceY, playerPos.z)
            scaleVector = Vector3(scaleXZ, scaleY, scaleXZ)
        }

        val ringScale = (0.72f + 1.35f * ratio) * if (comp.feverRemaining > 0) 1.22f else 1.0f
        val pulse = 0.85f + 0.15f * sin(comp.elapsedTime * 14f)
        val isFever = comp.feverRemaining > 0
        val isTurbo = currentPlatform.spec.type == JumpGameMath.PlatformType.TURBO
        val colorMode = when {
            isTurbo -> 2
            isFever -> 1
            else -> 0
        }
        if (colorMode != comp.lastChargeColorMode) {
            comp.lastChargeColorMode = colorMode
            comp.chargeCoreMaterial.setBaseColor(
                when (colorMode) {
                    2 -> Color4(1.0f, 0.45f, 0.18f, 1f)
                    1 -> Color4(1.0f, 0.82f, 0.30f, 1f)
                    else -> Color4(0.42f, 0.92f, 1.0f, 1f)
                }
            )
            comp.chargeAuraMaterial.setBaseColor(
                when (colorMode) {
                    2 -> Color4(1.0f, 0.28f, 0.12f, 1f)
                    1 -> Color4(1.0f, 0.65f, 0.18f, 1f)
                    else -> Color4(0.24f, 0.78f, 1.0f, 1f)
                }
            )
        }
        comp.chargeCoreMaterial.setOpacity((0.18f + 0.56f * ratio) * pulse)
        comp.chargeAuraMaterial.setOpacity((0.06f + 0.24f * ratio) * pulse)
        comp.chargeRingEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(playerPos.x, surfaceY + 0.005f, playerPos.z)
            scaleVector = Vector3(ringScale, ringScale, ringScale)
        }
    }

    private fun hideAimingDots(comp: JumpGameComponent) {
        comp.aimingDots.forEach {
            it.components[TransformComponent::class.java]?.scaleVector =
                Vector3(0.001f, 0.001f, 0.001f)
        }
    }

    private fun launchJump(comp: JumpGameComponent) {
        val current = comp.platforms.getOrNull(comp.currentIndex) ?: return
        val next = comp.platforms.getOrNull(comp.currentIndex + 1) ?: return

        current.targetY = 0f
        comp.chargeCoreMaterial.setOpacity(0f)
        comp.chargeAuraMaterial.setOpacity(0f)
        comp.chargeRingEntity.components[TransformComponent::class.java]?.scaleVector =
            Vector3(0.001f, 0.001f, 0.001f)
        hideAimingDots(comp)

        val dist = JumpGameMath.computeJumpDistance(comp.chargeSeconds)
        if (dist <= 0f) {
            comp.phase = GamePhase.READY
            comp.chargeSeconds = 0f
            comp.chargeRatio = 0f
            comp.hudState.phase = GamePhase.READY
            comp.hudState.feedback = "按住时间太短，再多蓄一点力！"
            comp.playerEntity.components[TransformComponent::class.java]?.apply {
                position = Vector3(position.x, current.currentY, position.z)
                scaleVector = Vector3(1f, 1f, 1f)
            }
            return
        }

        // Safely lifted off fragile platform!
        comp.fragileTimer = -1f
        comp.hudState.fragileCountdownSec = -1f

        val playerTf = comp.playerEntity.components[TransformComponent::class.java] ?: return
        val (dirX, dirZ) = JumpGameMath.directionToNext(
            playerTf.position.x,
            playerTf.position.z,
            next.spec.centerX,
            next.spec.centerZ,
        )
        comp.jumpDirX = dirX
        comp.jumpDirZ = dirZ
        comp.jumpStart = Vector3(playerTf.position.x, current.currentY, playerTf.position.z)
        comp.jumpEnd = Vector3(
            playerTf.position.x + dirX * dist,
            next.currentY,
            playerTf.position.z + dirZ * dist,
        )
        comp.jumpElapsed = 0f
        comp.jumpDuration = JumpGameMath.JUMP_DURATION_SEC
        comp.jumpExtraApex = 0f
        comp.isSpringAutoJump = false
        comp.phase = GamePhase.JUMPING
        comp.hudState.phase = GamePhase.JUMPING
        comp.chargeRatio = 0f
        comp.soundEngine.playJump()
    }

    private fun updateJumping(comp: JumpGameComponent, dt: Float) {
        comp.jumpElapsed += dt
        val t = (comp.jumpElapsed / comp.jumpDuration).coerceIn(0f, 1f)
        val next = comp.platforms.getOrNull(comp.currentIndex + 1)
        if (next != null) {
            comp.jumpEnd = Vector3(comp.jumpEnd.x, next.currentY, comp.jumpEnd.z)
        }

        val pos = JumpGameMath.sampleJumpArc(comp.jumpStart, comp.jumpEnd, t, comp.jumpExtraApex)
        val yaw = JumpGameMath.yawDegrees(comp.jumpDirX, comp.jumpDirZ)
        val flipPitch = (if (comp.isSpringAutoJump) 720f else 360f) * t
        val stretch = 1f + 0.15f * sin(t * PI.toFloat())

        comp.playerEntity.components[TransformComponent::class.java]?.apply {
            position = pos
            eulerAngles = EulerAngles(flipPitch, yaw, 0f)
            scaleVector = Vector3(1f / stretch, stretch, 1f / stretch)
        }

        // Check mid-air collectible star catch!
        if (comp.starActive) {
            val dx = pos.x - comp.starPosition.x
            val dy = pos.y - comp.starPosition.y
            val dz = pos.z - comp.starPosition.z
            if (hypot(hypot(dx, dy), dz) <= 0.095f) {
                comp.starActive = false
                comp.airStarEntity.components[TransformComponent::class.java]?.scaleVector =
                    Vector3(0.001f, 0.001f, 0.001f)
                val coinReward = 3 * if (comp.feverRemaining > 0) 2 else 1
                comp.hudState.starsCollected += 1
                comp.onCoinsEarned?.invoke(coinReward)
                comp.soundEngine.playStarCollect()
                triggerBurst(comp, comp.starPosition.x, comp.starPosition.z, strong = true)
                comp.hudState.feedback = "🪙 空中吃下金币！+$coinReward 🪙"
            }
        }

        if (t >= 1f) {
            onJumpLanded(comp)
        }
    }

    private fun onJumpLanded(comp: JumpGameComponent) {
        val current = comp.platforms.getOrNull(comp.currentIndex) ?: return
        val next = comp.platforms.getOrNull(comp.currentIndex + 1) ?: return

        val eval = JumpGameMath.evaluateLanding(
            landX = comp.jumpEnd.x,
            landZ = comp.jumpEnd.z,
            current = current.spec,
            next = next.spec,
            currentCombo = comp.hudState.combo,
            feverActive = comp.feverRemaining > 0,
            currentLiveX = current.currentX,
            currentLiveZ = current.currentZ,
            nextLiveX = next.currentX,
            nextLiveZ = next.currentZ,
        )

        comp.playerEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(comp.jumpEnd.x, next.currentY, comp.jumpEnd.z)
            scaleVector = Vector3(1f, 1f, 1f)
            eulerAngles = EulerAngles(0f, JumpGameMath.yawDegrees(comp.jumpDirX, comp.jumpDirZ), 0f)
        }

        when (eval.outcome) {
            JumpGameMath.LandingOutcome.STAYED_ON_CURRENT -> {
                comp.playerEntity.components[TransformComponent::class.java]?.position =
                    Vector3(comp.jumpEnd.x, current.currentY, comp.jumpEnd.z)
                comp.phase = GamePhase.READY
                comp.hudState.phase = GamePhase.READY
                comp.hudState.feedback = "还在当前方块上，继续蓄力！"
                comp.soundEngine.playLandNormal()
                triggerRipple(comp, comp.jumpEnd.x, comp.jumpEnd.z)
                if (current.spec.type == JumpGameMath.PlatformType.FRAGILE) {
                    comp.fragileTimer = JumpGameMath.FRAGILE_LIFETIME_SEC
                    comp.hudState.fragileCountdownSec = comp.fragileTimer
                }
            }

            JumpGameMath.LandingOutcome.LANDED_NEXT,
            JumpGameMath.LandingOutcome.PERFECT_CENTER -> {
                if (next.spec.type == JumpGameMath.PlatformType.ICE) {
                    // Start tactile ice-glide inertia slide!
                    comp.slideElapsed = 0f
                    comp.slideDuration = 0.24f
                    comp.slideStart = Vector3(comp.jumpEnd.x, next.currentY, comp.jumpEnd.z)
                    comp.slideEnd = Vector3(
                        comp.jumpEnd.x + comp.jumpDirX * JumpGameMath.ICE_SLIDE_DIST,
                        next.currentY,
                        comp.jumpEnd.z + comp.jumpDirZ * JumpGameMath.ICE_SLIDE_DIST,
                    )
                    comp.phase = GamePhase.SLIDING
                    comp.hudState.phase = GamePhase.SLIDING
                    comp.soundEngine.playLandNormal()
                    triggerRipple(comp, comp.jumpEnd.x, comp.jumpEnd.z)
                    return
                }
                completeLandingSuccess(comp, next, eval)
            }

            JumpGameMath.LandingOutcome.MISSED_SHORT,
            JumpGameMath.LandingOutcome.MISSED_OVER -> {
                triggerFall(
                    comp = comp,
                    feedback = if (eval.outcome == JumpGameMath.LandingOutcome.MISSED_SHORT) {
                        "力道差了一点点…"
                    } else {
                        "蓄力过猛，跳过去啦！"
                    },
                )
            }
        }
    }

    private fun updateSliding(comp: JumpGameComponent, dt: Float) {
        val next = comp.platforms.getOrNull(comp.currentIndex + 1) ?: return
        comp.slideElapsed += dt
        val t = (comp.slideElapsed / comp.slideDuration).coerceIn(0f, 1f)
        val easeOut = 1f - (1f - t) * (1f - t) * (1f - t)
        val sx = comp.slideStart.x + (comp.slideEnd.x - comp.slideStart.x) * easeOut
        val sz = comp.slideStart.z + (comp.slideEnd.z - comp.slideStart.z) * easeOut
        comp.playerEntity.components[TransformComponent::class.java]?.position =
            Vector3(sx, next.currentY, sz)

        if (t >= 1f) {
            comp.jumpEnd = Vector3(comp.slideEnd.x, next.currentY, comp.slideEnd.z)
            val current = comp.platforms.getOrNull(comp.currentIndex) ?: return
            val slideEval = JumpGameMath.evaluateLanding(
                landX = comp.slideEnd.x,
                landZ = comp.slideEnd.z,
                current = current.spec,
                next = next.spec,
                currentCombo = comp.hudState.combo,
                feverActive = comp.feverRemaining > 0,
                currentLiveX = current.currentX,
                currentLiveZ = current.currentZ,
                nextLiveX = next.currentX,
                nextLiveZ = next.currentZ,
            )
            if (slideEval.outcome == JumpGameMath.LandingOutcome.LANDED_NEXT ||
                slideEval.outcome == JumpGameMath.LandingOutcome.PERFECT_CENTER
            ) {
                completeLandingSuccess(comp, next, slideEval)
            } else {
                triggerFall(comp, "❄️ 冰面太滑，滑出边缘了！")
            }
        }
    }

    private fun triggerFall(comp: JumpGameComponent, feedback: String) {
        comp.phase = GamePhase.FALLING
        comp.fallElapsed = 0f
        comp.fallVelocityY = 0f
        comp.fallTiltAngle = 0f
        comp.fallHorizontalDirX = comp.jumpDirX
        comp.fallHorizontalDirZ = comp.jumpDirZ
        comp.hudState.combo = 0
        comp.feverRemaining = 0
        comp.hudState.feverRemaining = 0
        comp.fragileTimer = -1f
        comp.hudState.fragileCountdownSec = -1f
        comp.hudState.activePlatformBadge = null
        comp.hudState.phase = GamePhase.FALLING
        comp.soundEngine.playFall()
        comp.hudState.feedback = feedback
    }

    private fun completeLandingSuccess(
        comp: JumpGameComponent,
        next: JumpGameComponent.LivePlatform,
        eval: JumpGameMath.LandingEvaluation,
    ) {
        val wasFever = comp.feverRemaining > 0
        if (eval.triggeredFever) {
            comp.feverRemaining = JumpGameMath.FEVER_DURATION_JUMPS
            if (!wasFever) comp.soundEngine.playFeverActivate()
        } else if (comp.feverRemaining > 0) {
            comp.feverRemaining = (comp.feverRemaining - 1).coerceAtLeast(0)
        }
        comp.hudState.feverRemaining = comp.feverRemaining

        comp.hudState.score += eval.pointsEarned
        comp.hudState.combo = eval.newCombo
        comp.hudState.jumpsCount += 1
        if (comp.hudState.score > comp.hudState.bestScore) {
            comp.hudState.bestScore = comp.hudState.score
        }
        if (eval.newCombo > comp.hudState.maxCombo) {
            comp.hudState.maxCombo = eval.newCombo
        }

        next.entity.components[TransformComponent::class.java]?.apply {
            position = Vector3(next.currentX, next.currentY - 0.025f, next.currentZ)
        }
        next.targetY = 0f

        val isPerfect = eval.outcome == JumpGameMath.LandingOutcome.PERFECT_CENTER
        val isSpecial = next.spec.type != JumpGameMath.PlatformType.NORMAL
        if (next.spec.type == JumpGameMath.PlatformType.SPRING) {
            comp.soundEngine.playSpringBounce()
        } else if (isPerfect) {
            comp.soundEngine.playLandPerfect(eval.newCombo)
        } else {
            comp.soundEngine.playLandNormal()
        }

        triggerRipple(comp, comp.jumpEnd.x, comp.jumpEnd.z)
        triggerBurst(comp, comp.jumpEnd.x, comp.jumpEnd.z, strong = isPerfect || isSpecial)

        val feverPrefix = if (comp.feverRemaining > 0) "🔥FEVER x2 · " else ""
        comp.hudState.feedback = when {
            next.spec.type == JumpGameMath.PlatformType.SPRING ->
                "${feverPrefix}弹簧超级弹射！+${eval.pointsEarned}"
            next.spec.type == JumpGameMath.PlatformType.FRAGILE ->
                "${feverPrefix}⚠️ 限时塌陷方块！+${eval.pointsEarned}"
            next.spec.type == JumpGameMath.PlatformType.ICE ->
                "${feverPrefix}❄️ 冰霜滑行稳稳刹住！+${eval.pointsEarned}"
            next.spec.type == JumpGameMath.PlatformType.ELEVATOR ->
                "${feverPrefix}↕️ 稳落升降浮台！+${eval.pointsEarned}"
            next.spec.type == JumpGameMath.PlatformType.TINY_GOLD ->
                "${feverPrefix}🎯 迷你狙击台精准命中！+${eval.pointsEarned}"
            next.spec.type == JumpGameMath.PlatformType.TURBO ->
                "${feverPrefix}⚡ 极速蓄力台！下次蓄力 1.55x"
            next.spec.type == JumpGameMath.PlatformType.MOVING ->
                "${feverPrefix}稳落移动浮岛！+${eval.pointsEarned}"
            isPerfect && next.spec.isBonus ->
                "${feverPrefix}金色奖励 + 完美中心！+${eval.pointsEarned} (连击 x${eval.newCombo})"
            isPerfect ->
                "${feverPrefix}完美中心！+${eval.pointsEarned} (连击 x${eval.newCombo})"
            next.spec.isBonus ->
                "${feverPrefix}金色奖励方块！+${eval.pointsEarned}"
            else ->
                "${feverPrefix}稳稳落脚！+${eval.pointsEarned}"
        }

        advanceToNextPlatform(comp, landedType = next.spec.type)
    }

    private fun advanceToNextPlatform(
        comp: JumpGameComponent,
        landedType: JumpGameMath.PlatformType,
    ) {
        comp.currentIndex += 1
        val active = comp.platforms[comp.currentIndex]

        val newSpec = JumpGameMath.generateNextPlatform(
            current = active.spec,
            nextId = comp.nextPlatformId++,
            score = comp.hudState.score,
        )
        val newEntity = JumpSceneBuilder.createPlatformEntity(newSpec, comp.themeSkin)
        newEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(newSpec.centerX, 0.14f, newSpec.centerZ)
        }
        comp.worldRoot.addChild(newEntity)
        comp.platforms.add(JumpGameComponent.LivePlatform(newSpec, newEntity, targetY = 0f))

        while (comp.platforms.size > 6 && comp.currentIndex > 1) {
            val oldest = comp.platforms.removeAt(0)
            oldest.entity.destroy()
            comp.currentIndex -= 1
            if (comp.collapsingPlatformIndex >= 0) {
                comp.collapsingPlatformIndex -= 1
            }
        }

        val activeAfterPrune = comp.platforms[comp.currentIndex]
        val nextAfterPrune = comp.platforms[comp.currentIndex + 1]

        val midX = (activeAfterPrune.spec.centerX + nextAfterPrune.spec.centerX) * 0.5f
        val midZ = (activeAfterPrune.spec.centerZ + nextAfterPrune.spec.centerZ) * 0.5f
        comp.targetWorldOffsetX = -midX
        comp.targetWorldOffsetY = 0f
        comp.targetWorldOffsetZ = -midZ

        val (dirX, dirZ) = JumpGameMath.directionToNext(activeAfterPrune.spec, nextAfterPrune.spec)
        comp.playerEntity.components[TransformComponent::class.java]?.eulerAngles =
            EulerAngles(0f, JumpGameMath.yawDegrees(dirX, dirZ), 0f)

        maybeSpawnAirStar(comp)

        // Trigger special landed platform behaviors
        comp.hudState.activePlatformBadge = when (landedType) {
            JumpGameMath.PlatformType.TURBO -> "⚡ 极速蓄力 1.55x"
            JumpGameMath.PlatformType.ICE -> "❄️ 冰霜滑行台"
            JumpGameMath.PlatformType.ELEVATOR -> "↕️ 升降浮台"
            JumpGameMath.PlatformType.TINY_GOLD -> "🎯 迷你狙击台"
            else -> null
        }

        when (landedType) {
            JumpGameMath.PlatformType.SPRING -> {
                // Auto super-bounce right onto the center of the newly spawned next platform!
                comp.fragileTimer = -1f
                comp.hudState.fragileCountdownSec = -1f
                comp.jumpStart = Vector3(comp.jumpEnd.x, activeAfterPrune.currentY, comp.jumpEnd.z)
                comp.jumpEnd = Vector3(nextAfterPrune.currentX, nextAfterPrune.currentY, nextAfterPrune.currentZ)
                comp.jumpDirX = dirX
                comp.jumpDirZ = dirZ
                comp.jumpElapsed = 0f
                comp.jumpDuration = 0.56f
                comp.jumpExtraApex = 0.16f
                comp.isSpringAutoJump = true
                comp.phase = GamePhase.JUMPING
                comp.hudState.phase = GamePhase.JUMPING
            }

            JumpGameMath.PlatformType.FRAGILE -> {
                comp.fragileTimer = JumpGameMath.FRAGILE_LIFETIME_SEC
                comp.fragileTickAccumulator = 0f
                comp.hudState.fragileCountdownSec = comp.fragileTimer
                comp.phase = GamePhase.READY
                comp.hudState.phase = GamePhase.READY
            }

            else -> {
                comp.fragileTimer = -1f
                comp.hudState.fragileCountdownSec = -1f
                comp.phase = GamePhase.READY
                comp.hudState.phase = GamePhase.READY
            }
        }
    }

    private fun updateFalling(comp: JumpGameComponent, dt: Float) {
        comp.fallElapsed += dt
        comp.fallVelocityY -= 3.2f * dt
        comp.fallTiltAngle += 180f * dt

        val tf = comp.playerEntity.components[TransformComponent::class.java]
        if (tf != null) {
            val nextPos = Vector3(
                tf.position.x + comp.fallHorizontalDirX * 0.12f * dt,
                tf.position.y + comp.fallVelocityY * dt,
                tf.position.z + comp.fallHorizontalDirZ * 0.12f * dt,
            )
            tf.position = nextPos
            tf.eulerAngles = EulerAngles(
                comp.fallTiltAngle,
                JumpGameMath.yawDegrees(comp.fallHorizontalDirX, comp.fallHorizontalDirZ),
                comp.fallTiltAngle * 0.4f,
            )
        }

        if (comp.fallElapsed >= 0.65f) {
            comp.phase = GamePhase.GAME_OVER
            comp.hudState.phase = GamePhase.GAME_OVER
            comp.onRoundFinished?.invoke(comp.hudState.score, comp.hudState.maxCombo)
        }
    }

    private fun triggerRipple(comp: JumpGameComponent, x: Float, z: Float) {
        comp.rippleElapsed = 0f
        comp.rippleMaterial.setOpacity(0.75f)
        comp.landingRippleEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(x, 0.004f, z)
            scaleVector = Vector3(0.45f, 0.45f, 0.45f)
        }
    }

    private fun updateRipple(comp: JumpGameComponent, dt: Float) {
        if (comp.rippleElapsed < 0f) return
        comp.rippleElapsed += dt
        val t = (comp.rippleElapsed / comp.rippleDuration).coerceIn(0f, 1f)
        if (t >= 1f) {
            comp.rippleElapsed = -1f
            comp.rippleMaterial.setOpacity(0f)
            comp.landingRippleEntity.components[TransformComponent::class.java]?.scaleVector =
                Vector3(0.001f, 0.001f, 0.001f)
        } else {
            val easeOut = 1f - (1f - t) * (1f - t)
            val s = 0.45f + 2.3f * easeOut
            val alpha = 0.75f * (1f - t) * (1f - t)
            comp.rippleMaterial.setOpacity(alpha)
            comp.landingRippleEntity.components[TransformComponent::class.java]?.scaleVector =
                Vector3(s, s, s)
        }
    }

    private fun triggerBurst(comp: JumpGameComponent, x: Float, z: Float, strong: Boolean) {
        comp.burstElapsed = 0f
        comp.burstMaterial.setBaseColor(
            if (strong) Color4(1.0f, 0.88f, 0.36f, 1f) else Color4(0.45f, 0.92f, 1.0f, 1f)
        )
        comp.burstMaterial.setOpacity(0.85f)
        val count = comp.burstParticles.size
        val baseSpeed = if (strong) 0.42f else 0.24f
        val upSpeed = if (strong) 0.50f else 0.30f
        comp.burstParticles.forEachIndexed { idx, p ->
            val angle = (idx.toFloat() / count) * 2f * PI.toFloat()
            p.vx = cos(angle) * baseSpeed
            p.vy = upSpeed + (idx % 3) * 0.06f
            p.vz = sin(angle) * baseSpeed
            p.entity.components[TransformComponent::class.java]?.apply {
                position = Vector3(x, 0.018f, z)
                val s = if (strong) 1.25f else 0.85f
                scaleVector = Vector3(s, s, s)
            }
        }
    }

    private fun updateBurstParticles(comp: JumpGameComponent, dt: Float) {
        if (comp.burstElapsed < 0f) return
        comp.burstElapsed += dt
        val t = (comp.burstElapsed / comp.burstDuration).coerceIn(0f, 1f)
        if (t >= 1f) {
            comp.burstElapsed = -1f
            comp.burstMaterial.setOpacity(0f)
            comp.burstParticles.forEach {
                it.entity.components[TransformComponent::class.java]?.scaleVector =
                    Vector3(0.001f, 0.001f, 0.001f)
            }
            return
        }
        val fade = (1f - t) * (1f - t)
        comp.burstMaterial.setOpacity(0.85f * fade)
        val shrink = (0.35f + 0.65f * (1f - t)).coerceAtLeast(0.05f)
        comp.burstParticles.forEach { p ->
            p.vy -= 1.4f * dt
            p.entity.components[TransformComponent::class.java]?.apply {
                position = Vector3(
                    position.x + p.vx * dt,
                    (position.y + p.vy * dt).coerceAtLeast(0.005f),
                    position.z + p.vz * dt,
                )
                scaleVector = Vector3(shrink, shrink, shrink)
            }
        }
    }

    /**
     * Lightweight GPU-batched 3D stardust trail (1 shared mesh + 1 shared material, zero per-frame material uploads).
     * Respects the player's equipped [TrailStyle] unlocked from the Coin Shop.
     */
    private fun updateJumpTrail(comp: JumpGameComponent, dt: Float) {
        val style = comp.trailStyle
        val shouldEmit = style != TrailStyle.NONE &&
            (comp.phase == GamePhase.JUMPING || comp.phase == GamePhase.SLIDING)
        if (shouldEmit) {
            comp.trailSpawnAccum += dt
            val interval = if (style == TrailStyle.GOLD_COMET || style == TrailStyle.AURORA_PRISM) 0.020f else 0.024f
            if (comp.trailSpawnAccum >= interval) {
                comp.trailSpawnAccum = 0f
                val tf = comp.playerEntity.components[TransformComponent::class.java]
                if (tf != null && comp.trailNodes.isNotEmpty()) {
                    val isSliding = comp.phase == GamePhase.SLIDING
                    if (style == TrailStyle.AURORA_PRISM) {
                        val phase = comp.elapsedTime * 3.8f
                        val r = 0.52f + 0.44f * sin(phase)
                        val g = 0.62f + 0.34f * sin(phase + 2.1f)
                        val b = 0.72f + 0.26f * sin(phase + 4.2f)
                        comp.trailMaterial.setBaseColor(Color4(r, g, b, 1f))
                        comp.lastTrailColorMode = -2
                    } else {
                        val colorMode = style.ordinal
                        if (colorMode != comp.lastTrailColorMode) {
                            comp.lastTrailColorMode = colorMode
                            comp.trailMaterial.setBaseColor(
                                when (style) {
                                    TrailStyle.ICE_SILK -> Color4(0.50f, 0.92f, 1.0f, 1f)
                                    TrailStyle.EMERALD_MIST -> Color4(0.32f, 0.96f, 0.68f, 1f)
                                    TrailStyle.GOLD_COMET -> Color4(1.0f, 0.80f, 0.28f, 1f)
                                    TrailStyle.SAKURA_NEON -> Color4(1.0f, 0.56f, 0.78f, 1f)
                                    TrailStyle.CRIMSON_FLAME -> Color4(1.0f, 0.34f, 0.16f, 1f)
                                    TrailStyle.AMETHYST_STAR -> Color4(0.72f, 0.44f, 1.0f, 1f)
                                    else -> Color4(0.55f, 0.90f, 1.0f, 1f)
                                }
                            )
                        }
                    }

                    val node = comp.trailNodes[comp.trailCursor % comp.trailNodes.size]
                    comp.trailCursor = (comp.trailCursor + 1) % comp.trailNodes.size
                    val jitterX = (Random.nextFloat() - 0.5f) * 0.008f
                    val jitterZ = (Random.nextFloat() - 0.5f) * 0.008f
                    node.posX = tf.position.x + jitterX
                    node.posY = tf.position.y + if (isSliding) 0.012f else 0.036f
                    node.posZ = tf.position.z + jitterZ
                    node.age = 0f
                    node.maxAge = when (style) {
                        TrailStyle.GOLD_COMET, TrailStyle.CRIMSON_FLAME,
                        TrailStyle.AMETHYST_STAR, TrailStyle.AURORA_PRISM -> 0.34f
                        else -> 0.26f
                    }
                    node.baseScale = when (style) {
                        TrailStyle.GOLD_COMET, TrailStyle.CRIMSON_FLAME,
                        TrailStyle.AMETHYST_STAR, TrailStyle.AURORA_PRISM -> 1.22f
                        else -> 0.96f
                    }
                    node.entity.components[TransformComponent::class.java]?.apply {
                        position = Vector3(node.posX, node.posY, node.posZ)
                        scaleVector = Vector3(node.baseScale, node.baseScale, node.baseScale)
                    }
                }
            }
        } else {
            comp.trailSpawnAccum = 0f
        }

        for (node in comp.trailNodes) {
            if (node.age < 0f) continue
            node.age += dt
            val t = (node.age / node.maxAge).coerceIn(0f, 1f)
            if (t >= 1f) {
                node.age = -1f
                node.entity.components[TransformComponent::class.java]?.scaleVector =
                    Vector3(0.001f, 0.001f, 0.001f)
            } else {
                val remain = 1f - t
                val s = (node.baseScale * remain * remain).coerceAtLeast(0.02f)
                node.posY += 0.028f * dt
                node.entity.components[TransformComponent::class.java]?.apply {
                    position = Vector3(node.posX, node.posY, node.posZ)
                    scaleVector = Vector3(s, s, s)
                }
            }
        }
    }
}
