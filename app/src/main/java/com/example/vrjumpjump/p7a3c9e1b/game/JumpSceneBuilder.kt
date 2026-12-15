package com.example.vrjumpjump.p7a3c9e1b.game

import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural 3D entity factory for VR Jump Jump.
 * Builds PBR platforms, pawn, glowing aiming trajectory dots, burst particles,
 * and floating sky-island ambient crystals.
 */
object JumpSceneBuilder {

    const val TABLETOP_WORLD_SCALE = 1.0f
    private const val PAWN_VISUAL_SCALE = 0.78f
    private const val AIMING_DOT_COUNT = 8
    private const val BURST_PARTICLE_COUNT = 8
    private const val TRAIL_NODE_COUNT = 12
    private const val AMBIENT_FLOATER_COUNT = 6

    private data class ArchitecturalFinish(
        val bodyColor: Color4,
        val bodyRoughness: Float,
        val bodyMetallic: Float,
        val plinthColor: Color4,
        val inlayColor: Color4,
        val inlayMetallic: Float,
        val inlayRoughness: Float,
    )

    /** Grounded real-world architectural & industrial PBR finishes (marble, concrete, walnut, titanium, ceramic, bronze). */
    private val ARCHITECTURAL_FINISHES = listOf(
        // Honed Warm Marble + Dark Bronze plinth + Brushed Brass inlay
        ArchitecturalFinish(
            bodyColor = Color4(0.84f, 0.82f, 0.78f, 1f),
            bodyRoughness = 0.26f,
            bodyMetallic = 0.02f,
            plinthColor = Color4(0.18f, 0.16f, 0.15f, 1f),
            inlayColor = Color4(0.78f, 0.64f, 0.36f, 1f),
            inlayMetallic = 0.88f,
            inlayRoughness = 0.22f,
        ),
        // Architectural Slate Concrete + Charcoal plinth + Brushed Titanium inlay
        ArchitecturalFinish(
            bodyColor = Color4(0.30f, 0.32f, 0.35f, 1f),
            bodyRoughness = 0.74f,
            bodyMetallic = 0.04f,
            plinthColor = Color4(0.14f, 0.15f, 0.17f, 1f),
            inlayColor = Color4(0.72f, 0.75f, 0.78f, 1f),
            inlayMetallic = 0.85f,
            inlayRoughness = 0.26f,
        ),
        // Oiled American Walnut + Matte Iron plinth + Satin Brass inlay
        ArchitecturalFinish(
            bodyColor = Color4(0.38f, 0.25f, 0.17f, 1f),
            bodyRoughness = 0.56f,
            bodyMetallic = 0.02f,
            plinthColor = Color4(0.15f, 0.14f, 0.14f, 1f),
            inlayColor = Color4(0.82f, 0.68f, 0.38f, 1f),
            inlayMetallic = 0.86f,
            inlayRoughness = 0.24f,
        ),
        // Brushed Anodized Titanium + Graphite plinth + Polished Silver inlay
        ArchitecturalFinish(
            bodyColor = Color4(0.64f, 0.67f, 0.71f, 1f),
            bodyRoughness = 0.30f,
            bodyMetallic = 0.84f,
            plinthColor = Color4(0.19f, 0.20f, 0.23f, 1f),
            inlayColor = Color4(0.88f, 0.90f, 0.92f, 1f),
            inlayMetallic = 0.94f,
            inlayRoughness = 0.14f,
        ),
        // Matte Celadon Ceramic + Basalt plinth + Warm Gold inlay
        ArchitecturalFinish(
            bodyColor = Color4(0.28f, 0.40f, 0.42f, 1f),
            bodyRoughness = 0.24f,
            bodyMetallic = 0.06f,
            plinthColor = Color4(0.15f, 0.17f, 0.18f, 1f),
            inlayColor = Color4(0.80f, 0.67f, 0.40f, 1f),
            inlayMetallic = 0.85f,
            inlayRoughness = 0.22f,
        ),
        // Aged Patina Bronze + Obsidian plinth + Polished Brass inlay
        ArchitecturalFinish(
            bodyColor = Color4(0.46f, 0.34f, 0.24f, 1f),
            bodyRoughness = 0.38f,
            bodyMetallic = 0.78f,
            plinthColor = Color4(0.14f, 0.13f, 0.12f, 1f),
            inlayColor = Color4(0.86f, 0.72f, 0.42f, 1f),
            inlayMetallic = 0.90f,
            inlayRoughness = 0.18f,
        ),
    )

    /** Returns the curated 6-finish PBR palette for the selected [skin]. */
    private fun finishesForSkin(skin: ArenaThemeSkin): List<ArchitecturalFinish> = when (skin) {
        ArenaThemeSkin.ARCHITECTURAL -> ARCHITECTURAL_FINISHES
        ArenaThemeSkin.ZEN_KYOTO -> ZEN_KYOTO_FINISHES
        ArenaThemeSkin.CUTE_PASTEL -> CUTE_PASTEL_FINISHES
        ArenaThemeSkin.DESERT_SANDSTONE -> DESERT_SANDSTONE_FINISHES
        ArenaThemeSkin.GLACIER_PALACE -> GLACIER_PALACE_FINISHES
        ArenaThemeSkin.ROYAL_OBSIDIAN -> ROYAL_OBSIDIAN_FINISHES
    }

    private val DESERT_SANDSTONE_FINISHES = listOf(
        ArchitecturalFinish(Color4(0.84f, 0.68f, 0.46f, 1f), 0.72f, 0.02f, Color4(0.42f, 0.28f, 0.18f, 1f), Color4(0.86f, 0.68f, 0.34f, 1f), 0.84f, 0.24f),
        ArchitecturalFinish(Color4(0.76f, 0.48f, 0.32f, 1f), 0.76f, 0.02f, Color4(0.36f, 0.20f, 0.14f, 1f), Color4(0.92f, 0.78f, 0.44f, 1f), 0.80f, 0.26f),
        ArchitecturalFinish(Color4(0.90f, 0.80f, 0.62f, 1f), 0.66f, 0.02f, Color4(0.48f, 0.36f, 0.24f, 1f), Color4(0.78f, 0.56f, 0.26f, 1f), 0.86f, 0.22f),
        ArchitecturalFinish(Color4(0.64f, 0.42f, 0.28f, 1f), 0.70f, 0.04f, Color4(0.28f, 0.18f, 0.12f, 1f), Color4(0.88f, 0.72f, 0.38f, 1f), 0.85f, 0.22f),
        ArchitecturalFinish(Color4(0.78f, 0.62f, 0.48f, 1f), 0.64f, 0.03f, Color4(0.38f, 0.26f, 0.18f, 1f), Color4(0.84f, 0.64f, 0.30f, 1f), 0.82f, 0.25f),
        ArchitecturalFinish(Color4(0.54f, 0.36f, 0.26f, 1f), 0.68f, 0.05f, Color4(0.24f, 0.15f, 0.11f, 1f), Color4(0.90f, 0.74f, 0.40f, 1f), 0.88f, 0.20f),
    )

    private val GLACIER_PALACE_FINISHES = listOf(
        ArchitecturalFinish(Color4(0.76f, 0.90f, 0.98f, 1f), 0.12f, 0.08f, Color4(0.22f, 0.34f, 0.46f, 1f), Color4(0.92f, 0.96f, 1.0f, 1f), 0.90f, 0.16f),
        ArchitecturalFinish(Color4(0.48f, 0.72f, 0.88f, 1f), 0.16f, 0.12f, Color4(0.16f, 0.26f, 0.38f, 1f), Color4(0.84f, 0.94f, 1.0f, 1f), 0.88f, 0.18f),
        ArchitecturalFinish(Color4(0.88f, 0.94f, 0.98f, 1f), 0.14f, 0.06f, Color4(0.32f, 0.44f, 0.56f, 1f), Color4(0.56f, 0.84f, 0.98f, 1f), 0.82f, 0.20f),
        ArchitecturalFinish(Color4(0.30f, 0.52f, 0.68f, 1f), 0.20f, 0.24f, Color4(0.12f, 0.20f, 0.30f, 1f), Color4(0.88f, 0.95f, 1.0f, 1f), 0.92f, 0.14f),
        ArchitecturalFinish(Color4(0.62f, 0.82f, 0.92f, 1f), 0.14f, 0.10f, Color4(0.18f, 0.30f, 0.42f, 1f), Color4(0.90f, 0.96f, 1.0f, 1f), 0.86f, 0.18f),
        ArchitecturalFinish(Color4(0.40f, 0.58f, 0.74f, 1f), 0.18f, 0.20f, Color4(0.14f, 0.22f, 0.32f, 1f), Color4(0.76f, 0.92f, 1.0f, 1f), 0.90f, 0.16f),
    )

    private val ROYAL_OBSIDIAN_FINISHES = listOf(
        ArchitecturalFinish(Color4(0.12f, 0.13f, 0.16f, 1f), 0.14f, 0.38f, Color4(0.06f, 0.06f, 0.08f, 1f), Color4(0.92f, 0.76f, 0.36f, 1f), 0.95f, 0.14f),
        ArchitecturalFinish(Color4(0.16f, 0.18f, 0.22f, 1f), 0.18f, 0.45f, Color4(0.08f, 0.08f, 0.10f, 1f), Color4(0.95f, 0.80f, 0.40f, 1f), 0.94f, 0.15f),
        ArchitecturalFinish(Color4(0.10f, 0.22f, 0.18f, 1f), 0.16f, 0.26f, Color4(0.05f, 0.10f, 0.08f, 1f), Color4(0.90f, 0.74f, 0.34f, 1f), 0.94f, 0.16f),
        ArchitecturalFinish(Color4(0.22f, 0.12f, 0.15f, 1f), 0.18f, 0.28f, Color4(0.10f, 0.05f, 0.07f, 1f), Color4(0.92f, 0.78f, 0.38f, 1f), 0.94f, 0.15f),
        ArchitecturalFinish(Color4(0.15f, 0.14f, 0.22f, 1f), 0.16f, 0.34f, Color4(0.07f, 0.06f, 0.11f, 1f), Color4(0.90f, 0.76f, 0.42f, 1f), 0.92f, 0.16f),
        ArchitecturalFinish(Color4(0.18f, 0.18f, 0.20f, 1f), 0.12f, 0.52f, Color4(0.08f, 0.08f, 0.09f, 1f), Color4(0.96f, 0.82f, 0.42f, 1f), 0.96f, 0.12f),
    )

    private val CUTE_PASTEL_FINISHES = listOf(
        ArchitecturalFinish(Color4(0.96f, 0.97f, 0.99f, 1f), 0.36f, 0.04f, Color4(0.84f, 0.87f, 0.92f, 1f), Color4(0.28f, 0.56f, 0.88f, 1f), 0.15f, 0.35f),
        ArchitecturalFinish(Color4(0.42f, 0.78f, 0.98f, 1f), 0.36f, 0.04f, Color4(0.28f, 0.62f, 0.84f, 1f), Color4(1.0f, 0.98f, 0.92f, 1f), 0.10f, 0.35f),
        ArchitecturalFinish(Color4(0.99f, 0.68f, 0.42f, 1f), 0.38f, 0.04f, Color4(0.86f, 0.52f, 0.28f, 1f), Color4(1.0f, 0.96f, 0.88f, 1f), 0.10f, 0.35f),
        ArchitecturalFinish(Color4(0.50f, 0.88f, 0.68f, 1f), 0.38f, 0.04f, Color4(0.34f, 0.72f, 0.52f, 1f), Color4(1.0f, 0.98f, 0.92f, 1f), 0.10f, 0.35f),
        ArchitecturalFinish(Color4(0.78f, 0.62f, 0.97f, 1f), 0.38f, 0.04f, Color4(0.62f, 0.46f, 0.82f, 1f), Color4(1.0f, 0.96f, 0.92f, 1f), 0.10f, 0.35f),
        ArchitecturalFinish(Color4(0.98f, 0.54f, 0.64f, 1f), 0.38f, 0.04f, Color4(0.82f, 0.38f, 0.48f, 1f), Color4(1.0f, 0.96f, 0.92f, 1f), 0.10f, 0.35f),
    )

    private val ZEN_KYOTO_FINISHES = listOf(
        ArchitecturalFinish(Color4(0.82f, 0.76f, 0.66f, 1f), 0.62f, 0.02f, Color4(0.24f, 0.20f, 0.16f, 1f), Color4(0.76f, 0.56f, 0.32f, 1f), 0.82f, 0.26f),
        ArchitecturalFinish(Color4(0.58f, 0.44f, 0.30f, 1f), 0.54f, 0.02f, Color4(0.22f, 0.16f, 0.12f, 1f), Color4(0.84f, 0.68f, 0.42f, 1f), 0.80f, 0.28f),
        ArchitecturalFinish(Color4(0.38f, 0.44f, 0.36f, 1f), 0.68f, 0.03f, Color4(0.18f, 0.21f, 0.17f, 1f), Color4(0.82f, 0.72f, 0.50f, 1f), 0.78f, 0.28f),
        ArchitecturalFinish(Color4(0.42f, 0.40f, 0.37f, 1f), 0.78f, 0.02f, Color4(0.20f, 0.19f, 0.17f, 1f), Color4(0.72f, 0.52f, 0.34f, 1f), 0.84f, 0.24f),
        ArchitecturalFinish(Color4(0.70f, 0.58f, 0.44f, 1f), 0.50f, 0.03f, Color4(0.26f, 0.20f, 0.15f, 1f), Color4(0.86f, 0.74f, 0.46f, 1f), 0.85f, 0.22f),
        ArchitecturalFinish(Color4(0.32f, 0.26f, 0.22f, 1f), 0.58f, 0.04f, Color4(0.15f, 0.12f, 0.10f, 1f), Color4(0.80f, 0.62f, 0.36f, 1f), 0.86f, 0.22f),
    )

    private val BONUS_COLOR = Color4(0.84f, 0.70f, 0.34f, 1f) // Brushed Champagne Gold
    private val MOVING_COLOR = Color4(0.22f, 0.46f, 0.62f, 1f) // Anodized Steel Blue
    private val SPRING_COLOR = Color4(0.20f, 0.54f, 0.42f, 1f) // Anodized Emerald Alloy
    private val FRAGILE_COLOR = Color4(0.62f, 0.28f, 0.22f, 1f) // Terracotta Sandstone
    private val ICE_COLOR = Color4(0.68f, 0.88f, 0.98f, 1f) // Glacial Frosted Crystal
    private val ELEVATOR_COLOR = Color4(0.54f, 0.40f, 0.72f, 1f) // Anodized Amethyst Alloy
    private val TINY_GOLD_COLOR = Color4(0.16f, 0.16f, 0.19f, 1f) // Obsidian Precision Pillar
    private val TURBO_COLOR = Color4(0.86f, 0.34f, 0.16f, 1f) // Crimson-Amber Overclock Alloy
    private val PLAYER_BODY_COLOR = Color4(0.11f, 0.12f, 0.15f, 1f) // Polished Obsidian
    private val PLAYER_ACCENT_COLOR = Color4(0.84f, 0.70f, 0.38f, 1f) // Machined Brushed Brass

    /** Build the full arena hierarchy and attach [JumpGameComponent] to the root. */
    fun createArenaRoot(hudState: JumpHudState, soundEngine: JumpSoundEngine): Entity {
        val arenaRoot = Entity().apply {
            setName("jump_arena_root")
            components[TransformComponent::class.java]?.apply {
                position = JumpGameMath.ARENA_ANCHOR
                scaleVector = Vector3(1f, 1f, 1f)
            }
        }

        // 3-Point Studio Lighting: warm shadow-casting key + cool skylight fill + subtle metallic rim
        val keyLight = Entity().apply {
            setName("jump_key_light")
            components[TransformComponent::class.java]?.apply {
                position = Vector3(1.4f, 2.6f, 1.2f)
                eulerAngles = EulerAngles(-54f, 38f, 0f)
            }
            components.set(
                DirectionalLightComponent(
                    color = Color4(1.0f, 0.96f, 0.90f, 1.0f),
                    intensity = 2.1f,
                    castsShadowEnabled = true,
                ).apply {
                    shadowDepthBias = 0.005f
                }
            )
        }
        arenaRoot.addChild(keyLight)

        val skyFillLight = Entity().apply {
            setName("jump_sky_fill_light")
            components[TransformComponent::class.java]?.apply {
                position = Vector3(-1.4f, 1.7f, -1.2f)
                eulerAngles = EulerAngles(-30f, -148f, 0f)
            }
            components.set(
                DirectionalLightComponent(
                    color = Color4(0.82f, 0.88f, 1.0f, 1.0f),
                    intensity = 0.85f,
                    castsShadowEnabled = false,
                )
            )
        }
        arenaRoot.addChild(skyFillLight)

        // Ambient floating world decorations surrounding the arena (rebuilt per theme skin!)
        val ambientFloaters = createAmbientFloaters(arenaRoot, ArenaThemeSkin.ARCHITECTURAL)

        // Toggleable 360° Immersive VR Sky Sanctuary (hidden in MR Passthrough, full 360° occlusion in VR!)
        val vrSkyMaterial = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setCullingMode(MaterialCullingMode.FRONT)
            setBaseColor(Color4(0.08f, 0.11f, 0.17f, 1f))
        }
        val vrHorizonMaterial = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setCullingMode(MaterialCullingMode.FRONT)
            setBaseColor(Color4(0.14f, 0.20f, 0.29f, 1f))
        }
        val vrFloorMaterial = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.11f, 0.13f, 0.17f, 1f))
            setRoughness(0.55f)
            setMetallic(0.15f)
        }
        val vrAccentMaterial = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.76f, 0.64f, 0.38f, 1f))
            setRoughness(0.26f)
            setMetallic(0.85f)
        }
        val vrEnvironmentRoot = createVrEnvironmentRoot(
            skyMat = vrSkyMaterial,
            horizonMat = vrHorizonMaterial,
            floorMat = vrFloorMaterial,
            accentMat = vrAccentMaterial,
        )
        arenaRoot.addChild(vrEnvironmentRoot)

        // Sliding world container
        val worldRoot = Entity().apply {
            setName("jump_world_root")
        }
        arenaRoot.addChild(worldRoot)

        // Player piece root + native collider/interactable (NO HoverEffectComponent so the pawn stays crisp without white wash!)
        val playerEntity = Entity().apply {
            setName("jump_player")
            components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createSphere(radius = 0.085f)),
                    physicsMaterial = PhysicsMaterialResource(),
                )
            )
            components.set(InteractableComponent())
        }
        val playerVisualSlot = Entity().apply {
            setName("jump_player_visual_slot")
            components[TransformComponent::class.java]?.scaleVector =
                Vector3(PAWN_VISUAL_SCALE, PAWN_VISUAL_SCALE, PAWN_VISUAL_SCALE)
        }
        playerVisualSlot.addChild(createDefaultPawnVisual())
        playerEntity.addChild(playerVisualSlot)
        worldRoot.addChild(playerEntity)

        // Dedicated floating 3D interactive Charge Orb right in front of the tabletop (works with hand ray pinch, poke, & controller!)
        val chargeOrbEntity = createChargeOrbEntity()
        arenaRoot.addChild(chargeOrbEntity)

        // Dual-layer soft additive charge halo (thin luminous core + soft outer aura)
        val chargeCoreMaterial = createAdditiveGlowMaterial(
            color = Color4(0.42f, 0.92f, 1.0f, 1f),
            opacity = 0f,
        )
        val chargeAuraMaterial = createAdditiveGlowMaterial(
            color = Color4(0.24f, 0.78f, 1.0f, 1f),
            opacity = 0f,
        )
        val chargeRing = Entity().apply {
            setName("jump_charge_ring")
            components[TransformComponent::class.java]?.scaleVector = Vector3(0.001f, 0.001f, 0.001f)
            addChild(
                ModelEntity(
                    mesh = MeshResource.createTorus(outerRingRadius = 0.044f, innerRingRadius = 0.0016f),
                    material = chargeCoreMaterial,
                ).apply {
                    setName("charge_ring_core")
                    components[TransformComponent::class.java]?.eulerAngles = EulerAngles(90f, 0f, 0f)
                }
            )
            addChild(
                ModelEntity(
                    mesh = MeshResource.createTorus(outerRingRadius = 0.049f, innerRingRadius = 0.0042f),
                    material = chargeAuraMaterial,
                ).apply {
                    setName("charge_ring_aura")
                    components[TransformComponent::class.java]?.eulerAngles = EulerAngles(90f, 0f, 0f)
                }
            )
        }
        worldRoot.addChild(chargeRing)

        // Delicate additive landing shockwave ripple (fades out smoothly in opacity)
        val rippleMaterial = createAdditiveGlowMaterial(
            color = Color4(1.0f, 0.92f, 0.55f, 1f),
            opacity = 0f,
        )
        val landingRipple = ModelEntity(
            mesh = MeshResource.createTorus(outerRingRadius = 0.055f, innerRingRadius = 0.0015f),
            material = rippleMaterial,
        ).apply {
            setName("jump_landing_ripple")
            components[TransformComponent::class.java]?.apply {
                eulerAngles = EulerAngles(90f, 0f, 0f)
                scaleVector = Vector3(0.001f, 0.001f, 0.001f)
            }
        }
        worldRoot.addChild(landingRipple)

        // Mid-air collectible 3D golden star (glossy PBR gem + whisper-thin additive halo)
        val airStar = createAirStarEntity().apply {
            components[TransformComponent::class.java]?.scaleVector = Vector3(0.001f, 0.001f, 0.001f)
        }
        worldRoot.addChild(airStar)

        // Aiming guide dots removed per user preference (zero unused draw calls)
        val aimingDots = emptyList<Entity>()

        // Soft additive spark burst particle pool (fades smoothly in opacity)
        val particleMesh = MeshResource.createSphere(radius = 0.0048f)
        val burstMaterial = createAdditiveGlowMaterial(
            color = Color4(1.0f, 0.90f, 0.50f, 1f),
            opacity = 0f,
        )
        val burstParticles = List(BURST_PARTICLE_COUNT) { idx ->
            val entity = ModelEntity(mesh = particleMesh, material = burstMaterial).apply {
                setName("jump_burst_particle_$idx")
                components[TransformComponent::class.java]?.scaleVector =
                    Vector3(0.001f, 0.001f, 0.001f)
            }
            worldRoot.addChild(entity)
            JumpGameComponent.BurstParticle(entity)
        }

        // Lightweight GPU-batched additive jump trail pool (1 shared mesh + 1 shared material!)
        val trailMesh = MeshResource.createSphere(radius = 0.0085f)
        val trailMaterial = createAdditiveGlowMaterial(
            color = Color4(0.55f, 0.90f, 1.0f, 1f),
            opacity = 0.52f,
        )
        val trailNodes = List(TRAIL_NODE_COUNT) { idx ->
            val entity = ModelEntity(mesh = trailMesh, material = trailMaterial).apply {
                setName("jump_trail_node_$idx")
                components[TransformComponent::class.java]?.scaleVector =
                    Vector3(0.001f, 0.001f, 0.001f)
            }
            worldRoot.addChild(entity)
            JumpGameComponent.TrailNode(entity = entity)
        }

        val gameComp = JumpGameComponent(
            hudState = hudState,
            soundEngine = soundEngine,
            arenaRoot = arenaRoot,
            worldRoot = worldRoot,
            keyLightEntity = keyLight,
            skyFillLightEntity = skyFillLight,
            playerEntity = playerEntity,
            playerVisualSlot = playerVisualSlot,
            chargeOrbEntity = chargeOrbEntity,
            chargeRingEntity = chargeRing,
            chargeCoreMaterial = chargeCoreMaterial,
            chargeAuraMaterial = chargeAuraMaterial,
            landingRippleEntity = landingRipple,
            rippleMaterial = rippleMaterial,
            airStarEntity = airStar,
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
            ambientFloaters = ambientFloaters,
        )
        arenaRoot.components.set(gameComp)

        resetGameEntities(gameComp)
        return arenaRoot
    }

    private fun createAmbientFloaters(
        parent: Entity,
        skin: ArenaThemeSkin,
    ): MutableList<JumpGameComponent.AmbientFloater> {
        val result = mutableListOf<JumpGameComponent.AmbientFloater>()
        val palette = finishesForSkin(skin)

        for (i in 0 until AMBIENT_FLOATER_COUNT) {
            val angle = (i.toFloat() / AMBIENT_FLOATER_COUNT) * 2f * PI.toFloat()
            val radius = 0.88f + (i % 3) * 0.28f
            val height = -0.22f + (i % 4) * 0.22f
            val basePos = Vector3(cos(angle) * radius, height, sin(angle) * radius)
            val finish = palette[i % palette.size]

            val entity = buildAmbientPropForSkin(skin, i, finish).apply {
                components[TransformComponent::class.java]?.apply {
                    position = basePos
                    eulerAngles = EulerAngles(i * 15f, i * 31f, i * 9f)
                }
            }
            parent.addChild(entity)
            result.add(
                JumpGameComponent.AmbientFloater(
                    entity = entity,
                    basePosition = basePos,
                    bobAmplitude = 0.020f + (i % 3) * 0.010f,
                    bobSpeed = 0.35f + (i % 4) * 0.10f,
                    spinSpeed = 8f + (i % 5) * 4f,
                    phaseOffset = i * 0.9f,
                )
            )
        }
        return result
    }

    /** Build distinct surrounding 3D world decorations for each theme skin. */
    private fun buildAmbientPropForSkin(
        skin: ArenaThemeSkin,
        index: Int,
        finish: ArchitecturalFinish,
    ): Entity {
        val root = Entity().apply { setName("jump_ambient_floater_${skin.ordinal}_$index") }
        val mainMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(finish.bodyColor)
            setRoughness(finish.bodyRoughness)
            setMetallic(finish.bodyMetallic)
        }
        val accentMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(finish.inlayColor)
            setRoughness(finish.inlayRoughness)
            setMetallic(finish.inlayMetallic)
        }

        when (skin) {
            ArenaThemeSkin.ARCHITECTURAL -> {
                val mesh = when (index % 3) {
                    0 -> MeshResource.createBox(Vector3(0.048f, 0.088f, 0.022f), cornerRadius = 0.004f)
                    1 -> MeshResource.createCylinder(radius = 0.018f, height = 0.095f)
                    else -> MeshResource.createTorus(outerRingRadius = 0.036f, innerRingRadius = 0.0035f)
                }
                root.addChild(ModelEntity(mesh, if (index % 3 == 2) accentMat else mainMat).apply {
                    setName("arch_prop_$index")
                })
            }

            ArenaThemeSkin.ZEN_KYOTO -> {
                // Floating warm paper/stone lantern with soft amber core
                val warmGlow = createAdditiveGlowMaterial(Color4(1.0f, 0.78f, 0.36f, 1f), opacity = 0.42f)
                root.addChild(
                    ModelEntity(MeshResource.createBox(Vector3(0.056f, 0.010f, 0.056f), cornerRadius = 0.002f), mainMat).apply {
                        setName("zen_roof_$index")
                        components[TransformComponent::class.java]?.position = Vector3(0f, 0.028f, 0f)
                    }
                )
                root.addChild(
                    ModelEntity(MeshResource.createCylinder(radius = 0.018f, height = 0.042f), warmGlow).apply {
                        setName("zen_core_$index")
                    }
                )
                root.addChild(
                    ModelEntity(MeshResource.createBox(Vector3(0.046f, 0.010f, 0.046f), cornerRadius = 0.002f), mainMat).apply {
                        setName("zen_base_$index")
                        components[TransformComponent::class.java]?.position = Vector3(0f, -0.026f, 0f)
                    }
                )
            }

            ArenaThemeSkin.CUTE_PASTEL -> {
                // Playful rounded pastel candy blocks floating gently in the distance
                val mesh = when (index % 2) {
                    0 -> MeshResource.createBox(Vector3(0.048f, 0.048f, 0.048f), cornerRadius = 0.012f)
                    else -> MeshResource.createCone(radius = 0.026f, height = 0.062f)
                }
                root.addChild(ModelEntity(mesh, mainMat).apply {
                    setName("cute_prop_$index")
                })
            }

            ArenaThemeSkin.DESERT_SANDSTONE -> {
                val mesh = when (index % 2) {
                    0 -> MeshResource.createCone(radius = 0.028f, height = 0.072f)
                    else -> MeshResource.createBox(Vector3(0.044f, 0.064f, 0.032f), cornerRadius = 0.003f)
                }
                root.addChild(ModelEntity(mesh, if (index % 3 == 0) accentMat else mainMat).apply {
                    setName("desert_prop_$index")
                })
            }

            ArenaThemeSkin.GLACIER_PALACE -> {
                val mesh = when (index % 2) {
                    0 -> MeshResource.createCone(radius = 0.022f, height = 0.092f)
                    else -> MeshResource.createBox(Vector3(0.030f, 0.084f, 0.030f), cornerRadius = 0.002f)
                }
                root.addChild(ModelEntity(mesh, if (index % 2 == 0) mainMat else accentMat).apply {
                    setName("glacier_prop_$index")
                })
            }

            ArenaThemeSkin.ROYAL_OBSIDIAN -> {
                val mesh = when (index % 2) {
                    0 -> MeshResource.createBox(Vector3(0.036f, 0.090f, 0.036f), cornerRadius = 0.003f)
                    else -> MeshResource.createCylinder(radius = 0.016f, height = 0.095f)
                }
                root.addChild(ModelEntity(mesh, if (index % 2 == 1) accentMat else mainMat).apply {
                    setName("royal_prop_$index")
                })
            }
        }
        return root
    }

    /** Build a built-in 3D pawn visual by [preset] (pivot at bottom center y = 0). */
    fun createPawnPresetVisual(preset: PawnPreset): Entity = when (preset) {
        PawnPreset.CLASSIC -> createDefaultPawnVisual()
        PawnPreset.ROBOT -> createRobotPawnVisual()
        PawnPreset.ROCKET -> createRocketPawnVisual()
        PawnPreset.CRYSTAL -> createCrystalPawnVisual()
        PawnPreset.PAGODA -> createPagodaPawnVisual()
        PawnPreset.KNIGHT -> createKnightPawnVisual()
        PawnPreset.ASTRONAUT -> createAstronautPawnVisual()
    }

    /** Build the default precision-machined obsidian & brushed-brass chess pawn (pivot at y = 0). */
    fun createDefaultPawnVisual(): Entity {
        val root = Entity().apply {
            setName("jump_default_pawn")
        }

        val obsidianMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(PLAYER_BODY_COLOR)
            setRoughness(0.14f)
            setMetallic(0.28f)
        }

        val brassMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(PLAYER_ACCENT_COLOR)
            setRoughness(0.22f)
            setMetallic(0.92f)
        }

        // Weighted brushed-brass foot ring
        val footRing = ModelEntity(
            mesh = MeshResource.createCylinder(radius = 0.029f, height = 0.007f),
            material = brassMat,
        ).apply {
            setName("player_foot_brass")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.0035f, 0f)
        }
        root.addChild(footRing)

        // Obsidian pedestal tier
        val baseDisc = ModelEntity(
            mesh = MeshResource.createCylinder(radius = 0.026f, height = 0.011f),
            material = obsidianMat,
        ).apply {
            setName("player_base")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.012f, 0f)
        }
        root.addChild(baseDisc)

        // Turned obsidian torso
        val bodyCone = ModelEntity(
            mesh = MeshResource.createCone(radius = 0.024f, height = 0.074f),
            material = obsidianMat,
        ).apply {
            setName("player_body")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.052f, 0f)
        }
        root.addChild(bodyCone)

        // Precision machined brass collar ring
        val collar = ModelEntity(
            mesh = MeshResource.createTorus(outerRingRadius = 0.0145f, innerRingRadius = 0.0026f),
            material = brassMat,
        ).apply {
            setName("player_collar")
            components[TransformComponent::class.java]?.apply {
                position = Vector3(0f, 0.081f, 0f)
                eulerAngles = EulerAngles(90f, 0f, 0f)
            }
        }
        root.addChild(collar)

        // Polished obsidian finial sphere
        val head = ModelEntity(
            mesh = MeshResource.createSphere(radius = 0.020f),
            material = obsidianMat,
        ).apply {
            setName("player_head")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.106f, 0f)
        }
        root.addChild(head)

        return root
    }

    /** Mini space robot pawn with glowing visor eyes and antenna. */
    private fun createRobotPawnVisual(): Entity {
        val root = Entity().apply { setName("jump_robot_pawn") }
        val metalMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.84f, 0.89f, 0.96f, 1f))
            setRoughness(0.25f)
            setMetallic(0.65f)
        }
        val trimMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.22f, 0.48f, 0.88f, 1f))
            setRoughness(0.35f)
            setMetallic(0.35f)
        }
        val glowMat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.20f, 0.96f, 1.0f, 1f))
        }

        // Hover base
        root.addChild(
            ModelEntity(MeshResource.createCylinder(radius = 0.026f, height = 0.014f), trimMat).apply {
                setName("robot_base")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.007f, 0f)
            }
        )
        // Torso
        root.addChild(
            ModelEntity(MeshResource.createBox(Vector3(0.048f, 0.048f, 0.042f), cornerRadius = 0.008f), metalMat).apply {
                setName("robot_torso")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.040f, 0f)
            }
        )
        // Head
        root.addChild(
            ModelEntity(MeshResource.createBox(Vector3(0.056f, 0.040f, 0.046f), cornerRadius = 0.010f), metalMat).apply {
                setName("robot_head")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.090f, 0f)
            }
        )
        // Glowing visor
        root.addChild(
            ModelEntity(MeshResource.createBox(Vector3(0.040f, 0.014f, 0.008f), cornerRadius = 0.003f), glowMat).apply {
                setName("robot_visor")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.091f, 0.022f)
            }
        )
        // Antenna stem & glowing tip
        root.addChild(
            ModelEntity(MeshResource.createCylinder(radius = 0.003f, height = 0.020f), trimMat).apply {
                setName("robot_antenna")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.118f, 0f)
            }
        )
        root.addChild(
            ModelEntity(MeshResource.createSphere(radius = 0.007f), glowMat).apply {
                setName("robot_antenna_tip")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.130f, 0f)
            }
        )
        return root
    }

    /** Retro red-and-white space rocket pawn with glowing blue thruster. */
    private fun createRocketPawnVisual(): Entity {
        val root = Entity().apply { setName("jump_rocket_pawn") }
        val hullMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.96f, 0.96f, 0.98f, 1f))
            setRoughness(0.26f)
            setMetallic(0.25f)
        }
        val redMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.92f, 0.26f, 0.28f, 1f))
            setRoughness(0.32f)
            setMetallic(0.18f)
        }
        val flameMat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.30f, 0.88f, 1.0f, 1f))
        }

        // Glowing thruster ring
        root.addChild(
            ModelEntity(MeshResource.createCylinder(radius = 0.015f, height = 0.014f), flameMat).apply {
                setName("rocket_flame")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.007f, 0f)
            }
        )
        // Main fuselage
        root.addChild(
            ModelEntity(MeshResource.createCylinder(radius = 0.023f, height = 0.068f), hullMat).apply {
                setName("rocket_hull")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.048f, 0f)
            }
        )
        // Red nose cone
        root.addChild(
            ModelEntity(MeshResource.createCone(radius = 0.023f, height = 0.044f), redMat).apply {
                setName("rocket_nose")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.104f, 0f)
            }
        )
        // Porthole window
        root.addChild(
            ModelEntity(MeshResource.createSphere(radius = 0.011f), flameMat).apply {
                setName("rocket_window")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.062f, 0.018f)
            }
        )
        // Crossed tail fins
        root.addChild(
            ModelEntity(MeshResource.createBox(Vector3(0.072f, 0.024f, 0.006f), cornerRadius = 0.002f), redMat).apply {
                setName("rocket_fin_x")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.024f, 0f)
            }
        )
        root.addChild(
            ModelEntity(MeshResource.createBox(Vector3(0.006f, 0.024f, 0.072f), cornerRadius = 0.002f), redMat).apply {
                setName("rocket_fin_z")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.024f, 0f)
            }
        )
        return root
    }

    /** Radiant emerald-and-gold crystal crown pawn. */
    private fun createCrystalPawnVisual(): Entity {
        val root = Entity().apply { setName("jump_crystal_pawn") }
        val gemMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.24f, 0.90f, 0.74f, 1f))
            setRoughness(0.14f)
            setMetallic(0.45f)
        }
        val goldMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(BONUS_COLOR)
            setRoughness(0.20f)
            setMetallic(0.75f)
        }
        val haloMat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.92f, 0.45f, 1f))
        }

        // Gold pedestal
        root.addChild(
            ModelEntity(MeshResource.createCylinder(radius = 0.026f, height = 0.014f), goldMat).apply {
                setName("crystal_base")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.007f, 0f)
            }
        )
        // Lower inverted cone
        root.addChild(
            ModelEntity(MeshResource.createCone(radius = 0.028f, height = 0.048f), gemMat).apply {
                setName("crystal_lower")
                components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, 0.038f, 0f)
                    eulerAngles = EulerAngles(180f, 0f, 0f)
                }
            }
        )
        // Upper crystal spire
        root.addChild(
            ModelEntity(MeshResource.createCone(radius = 0.028f, height = 0.068f), gemMat).apply {
                setName("crystal_upper")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.094f, 0f)
            }
        )
        // Floating golden halo
        root.addChild(
            ModelEntity(MeshResource.createTorus(outerRingRadius = 0.032f, innerRingRadius = 0.0035f), haloMat).apply {
                setName("crystal_halo")
                components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, 0.066f, 0f)
                    eulerAngles = EulerAngles(75f, 0f, 18f)
                }
            }
        )
        return root
    }

    /** Sculpted 3-tier miniature Kyoto pagoda with vermilion pillars, slate eaves, and gold finial. */
    private fun createPagodaPawnVisual(): Entity {
        val root = Entity().apply { setName("jump_pagoda_pawn") }
        val vermilionMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.76f, 0.22f, 0.16f, 1f))
            setRoughness(0.36f)
            setMetallic(0.08f)
        }
        val slateMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.18f, 0.20f, 0.23f, 1f))
            setRoughness(0.42f)
            setMetallic(0.24f)
        }
        val goldMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.92f, 0.76f, 0.36f, 1f))
            setRoughness(0.18f)
            setMetallic(0.92f)
        }
        // Stone base
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.058f, 0.014f, 0.058f), cornerRadius = 0.002f), slateMat).apply {
            setName("pagoda_base")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.007f, 0f)
        })
        // Tier 1 body + eave
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.044f, 0.028f, 0.044f), cornerRadius = 0.002f), vermilionMat).apply {
            setName("pagoda_t1")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.028f, 0f)
        })
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.064f, 0.009f, 0.064f), cornerRadius = 0.002f), slateMat).apply {
            setName("pagoda_eave1")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.045f, 0f)
        })
        // Tier 2 body + eave
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.032f, 0.024f, 0.032f), cornerRadius = 0.002f), vermilionMat).apply {
            setName("pagoda_t2")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.061f, 0f)
        })
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.050f, 0.008f, 0.050f), cornerRadius = 0.002f), slateMat).apply {
            setName("pagoda_eave2")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.076f, 0f)
        })
        // Top roof + golden spire
        root.addChild(ModelEntity(MeshResource.createCone(radius = 0.026f, height = 0.024f), slateMat).apply {
            setName("pagoda_roof")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.092f, 0f)
        })
        root.addChild(ModelEntity(MeshResource.createCylinder(radius = 0.004f, height = 0.022f), goldMat).apply {
            setName("pagoda_spire")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.112f, 0f)
        })
        return root
    }

    /** Brushed-gold & obsidian royal chess king sentinel with crown cross. */
    private fun createKnightPawnVisual(): Entity {
        val root = Entity().apply { setName("jump_knight_pawn") }
        val goldMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.92f, 0.76f, 0.34f, 1f))
            setRoughness(0.18f)
            setMetallic(0.94f)
        }
        val obsidianMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.12f, 0.13f, 0.16f, 1f))
            setRoughness(0.20f)
            setMetallic(0.35f)
        }
        root.addChild(ModelEntity(MeshResource.createCylinder(radius = 0.030f, height = 0.012f), obsidianMat).apply {
            setName("king_base")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.006f, 0f)
        })
        root.addChild(ModelEntity(MeshResource.createCylinder(radius = 0.022f, height = 0.060f), goldMat).apply {
            setName("king_body")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.042f, 0f)
        })
        root.addChild(ModelEntity(MeshResource.createCylinder(radius = 0.026f, height = 0.014f), obsidianMat).apply {
            setName("king_collar")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.078f, 0f)
        })
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.010f, 0.030f, 0.010f), cornerRadius = 0.002f), goldMat).apply {
            setName("king_cross_v")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.102f, 0f)
        })
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.026f, 0.009f, 0.010f), cornerRadius = 0.002f), goldMat).apply {
            setName("king_cross_h")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.106f, 0f)
        })
        return root
    }

    /** Ceramic-white EVA astronaut with gold-mirrored visor helmet and compact jetpack. */
    private fun createAstronautPawnVisual(): Entity {
        val root = Entity().apply { setName("jump_astronaut_pawn") }
        val suitMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.95f, 0.96f, 0.98f, 1f))
            setRoughness(0.30f)
            setMetallic(0.10f)
        }
        val trimMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.24f, 0.28f, 0.34f, 1f))
            setRoughness(0.45f)
            setMetallic(0.35f)
        }
        val visorMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.96f, 0.76f, 0.24f, 1f))
            setRoughness(0.08f)
            setMetallic(0.96f)
        }
        // Boots
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.044f, 0.016f, 0.034f), cornerRadius = 0.006f), trimMat).apply {
            setName("astro_boots")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.008f, 0f)
        })
        // Torso
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.048f, 0.048f, 0.036f), cornerRadius = 0.012f), suitMat).apply {
            setName("astro_torso")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.040f, 0f)
        })
        // Jetpack
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.036f, 0.040f, 0.018f), cornerRadius = 0.005f), trimMat).apply {
            setName("astro_pack")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.044f, -0.024f)
        })
        // Helmet
        root.addChild(ModelEntity(MeshResource.createSphere(radius = 0.026f), suitMat).apply {
            setName("astro_helmet")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.090f, 0f)
        })
        // Mirrored gold visor
        root.addChild(ModelEntity(MeshResource.createSphere(radius = 0.021f), visorMat).apply {
            setName("astro_visor")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.091f, 0.010f)
        })
        return root
    }

    fun createPlatformEntity(
        spec: JumpGameMath.PlatformSpec,
        skin: ArenaThemeSkin = ArenaThemeSkin.ARCHITECTURAL,
    ): Entity {
        val root = Entity().apply {
            setName("jump_platform_${spec.id}")
            components[TransformComponent::class.java]?.apply {
                position = Vector3(spec.centerX, 0f, spec.centerZ)
            }
        }

        val palette = finishesForSkin(skin)
        val finish = palette[spec.paletteIndex.mod(palette.size)]
        val bodyMaterial = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            when (spec.type) {
                JumpGameMath.PlatformType.BONUS -> {
                    setBaseColor(BONUS_COLOR)
                    setRoughness(0.22f)
                    setMetallic(0.88f)
                }
                JumpGameMath.PlatformType.MOVING -> {
                    setBaseColor(MOVING_COLOR)
                    setRoughness(0.28f)
                    setMetallic(0.72f)
                }
                JumpGameMath.PlatformType.SPRING -> {
                    setBaseColor(SPRING_COLOR)
                    setRoughness(0.26f)
                    setMetallic(0.68f)
                }
                JumpGameMath.PlatformType.FRAGILE -> {
                    setBaseColor(FRAGILE_COLOR)
                    setRoughness(0.78f)
                    setMetallic(0.05f)
                }
                JumpGameMath.PlatformType.ICE -> {
                    setBaseColor(ICE_COLOR)
                    setRoughness(0.06f)
                    setMetallic(0.12f)
                }
                JumpGameMath.PlatformType.ELEVATOR -> {
                    setBaseColor(ELEVATOR_COLOR)
                    setRoughness(0.24f)
                    setMetallic(0.78f)
                }
                JumpGameMath.PlatformType.TINY_GOLD -> {
                    setBaseColor(TINY_GOLD_COLOR)
                    setRoughness(0.18f)
                    setMetallic(0.65f)
                }
                JumpGameMath.PlatformType.TURBO -> {
                    setBaseColor(TURBO_COLOR)
                    setRoughness(0.26f)
                    setMetallic(0.76f)
                }
                JumpGameMath.PlatformType.NORMAL -> {
                    setBaseColor(finish.bodyColor)
                    setRoughness(finish.bodyRoughness)
                    setMetallic(finish.bodyMetallic)
                }
            }
        }

        val plinthMaterial = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(finish.plinthColor)
            setRoughness(0.62f)
            setMetallic(0.18f)
        }

        val inlayMaterial = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(finish.inlayColor)
            setRoughness(finish.inlayRoughness)
            setMetallic(finish.inlayMetallic)
        }

        val h = JumpGameMath.PLATFORM_HEIGHT
        val mainH = h * 0.72f
        val plinthH = h * 0.28f
        val topCapH = 0.008f

        // 1. Main block (soft chubby rounded corners in Cute Pastel, crisp 6mm chamfer in Architectural/Zen)
        val boxCorner = if (skin == ArenaThemeSkin.CUTE_PASTEL) 0.016f else 0.006f
        val mainMesh = when (spec.shape) {
            JumpGameMath.PlatformShape.BOX -> {
                val side = spec.halfExtent * 2f
                MeshResource.createBox(size = Vector3(side, mainH, side), cornerRadius = boxCorner)
            }
            JumpGameMath.PlatformShape.CYLINDER -> {
                MeshResource.createCylinder(radius = spec.halfExtent, height = mainH)
            }
        }
        root.addChild(
            ModelEntity(mesh = mainMesh, material = bodyMaterial).apply {
                setName("platform_body_${spec.id}")
                components[TransformComponent::class.java]?.position = Vector3(0f, -topCapH - mainH * 0.5f, 0f)
            }
        )

        // 2. Recessed dark stone/metal plinth underneath for grounded architectural depth
        val plinthMesh = when (spec.shape) {
            JumpGameMath.PlatformShape.BOX -> {
                val side = spec.halfExtent * 1.82f
                MeshResource.createBox(size = Vector3(side, plinthH, side), cornerRadius = 0.004f)
            }
            JumpGameMath.PlatformShape.CYLINDER -> {
                MeshResource.createCylinder(radius = spec.halfExtent * 0.91f, height = plinthH)
            }
        }
        root.addChild(
            ModelEntity(mesh = plinthMesh, material = plinthMaterial).apply {
                setName("platform_plinth_${spec.id}")
                components[TransformComponent::class.java]?.position =
                    Vector3(0f, -topCapH - mainH - plinthH * 0.5f, 0f)
            }
        )

        // 3. Flush top bezel plate
        val capMesh = when (spec.shape) {
            JumpGameMath.PlatformShape.BOX -> {
                val side = spec.halfExtent * 1.94f
                MeshResource.createBox(size = Vector3(side, topCapH, side), cornerRadius = 0.002f)
            }
            JumpGameMath.PlatformShape.CYLINDER -> {
                MeshResource.createCylinder(radius = spec.halfExtent * 0.97f, height = topCapH)
            }
        }
        root.addChild(
            ModelEntity(mesh = capMesh, material = bodyMaterial).apply {
                setName("platform_cap_${spec.id}")
                components[TransformComponent::class.java]?.position = Vector3(0f, -topCapH * 0.5f, 0f)
            }
        )

        // 4. Subtle flush metallic center dot (clean, unobtrusive)
        val centerDot = ModelEntity(
            mesh = MeshResource.createCylinder(
                radius = spec.halfExtent * JumpGameMath.PERFECT_RATIO * 0.42f,
                height = 0.001f,
            ),
            material = inlayMaterial,
        ).apply {
            setName("platform_bullseye_${spec.id}")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.0005f, 0f)
        }
        root.addChild(centerDot)

        // 4.5. Distinct 3D architectural props & silhouette per world theme skin!
        attachSkinArchitecture(
            root = root,
            spec = spec,
            skin = skin,
            finish = finish,
            plinthMaterial = plinthMaterial,
            inlayMaterial = inlayMaterial,
        )

        return root
    }

    /**
     * Adds genuine 3D geometric architecture & props unique to each [ArenaThemeSkin]
     * so skins transform the actual 3D silhouette rather than only swapping colors.
     */
    private fun attachSkinArchitecture(
        root: Entity,
        spec: JumpGameMath.PlatformSpec,
        skin: ArenaThemeSkin,
        finish: ArchitecturalFinish,
        plinthMaterial: PhysicallyBasedMaterial,
        inlayMaterial: PhysicallyBasedMaterial,
    ) {
        val h = JumpGameMath.PLATFORM_HEIGHT
        val r = spec.halfExtent
        when (skin) {
            ArenaThemeSkin.ARCHITECTURAL -> {
                val bandMesh = when (spec.shape) {
                    JumpGameMath.PlatformShape.BOX ->
                        MeshResource.createBox(Vector3(r * 2.02f, 0.006f, r * 2.02f), cornerRadius = 0.001f)
                    JumpGameMath.PlatformShape.CYLINDER ->
                        MeshResource.createCylinder(radius = r * 1.015f, height = 0.006f)
                }
                root.addChild(
                    ModelEntity(bandMesh, inlayMaterial).apply {
                        setName("skin_arch_band_${spec.id}")
                        components[TransformComponent::class.java]?.position = Vector3(0f, -h * 0.72f, 0f)
                    }
                )
            }

            ArenaThemeSkin.ZEN_KYOTO -> {
                val woodMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4(0.42f, 0.28f, 0.18f, 1f))
                    setRoughness(0.58f)
                    setMetallic(0.02f)
                }
                val deckMesh = when (spec.shape) {
                    JumpGameMath.PlatformShape.BOX ->
                        MeshResource.createBox(Vector3(r * 2.12f, 0.012f, r * 2.12f), cornerRadius = 0.003f)
                    JumpGameMath.PlatformShape.CYLINDER ->
                        MeshResource.createCylinder(radius = r * 1.06f, height = 0.012f)
                }
                root.addChild(
                    ModelEntity(deckMesh, woodMat).apply {
                        setName("skin_zen_deck_${spec.id}")
                        components[TransformComponent::class.java]?.position = Vector3(0f, -0.018f, 0f)
                    }
                )

                if (spec.id > 0 && spec.id % 2 == 1) {
                    val corner = r * 0.78f
                    val warmLight = createAdditiveGlowMaterial(Color4(1.0f, 0.78f, 0.35f, 1f), opacity = 0.55f)
                    root.addChild(
                        ModelEntity(MeshResource.createCylinder(radius = 0.008f, height = 0.024f), plinthMaterial).apply {
                            setName("skin_zen_lantern_post_${spec.id}")
                            components[TransformComponent::class.java]?.position = Vector3(-corner, 0.012f, -corner)
                        }
                    )
                    root.addChild(
                        ModelEntity(MeshResource.createBox(Vector3(0.014f, 0.014f, 0.014f), cornerRadius = 0.002f), warmLight).apply {
                            setName("skin_zen_lantern_glow_${spec.id}")
                            components[TransformComponent::class.java]?.position = Vector3(-corner, 0.030f, -corner)
                        }
                    )
                    root.addChild(
                        ModelEntity(MeshResource.createCone(radius = 0.016f, height = 0.012f), plinthMaterial).apply {
                            setName("skin_zen_lantern_roof_${spec.id}")
                            components[TransformComponent::class.java]?.position = Vector3(-corner, 0.042f, -corner)
                        }
                    )
                } else if (spec.id > 0) {
                    val mossMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                        setBaseColor(Color4(0.30f, 0.44f, 0.30f, 1f))
                        setRoughness(0.82f)
                        setMetallic(0.0f)
                    }
                    val corner = r * 0.74f
                    root.addChild(
                        ModelEntity(MeshResource.createSphere(radius = 0.012f), mossMat).apply {
                            setName("skin_zen_pebble_a_${spec.id}")
                            components[TransformComponent::class.java]?.apply {
                                position = Vector3(corner, 0.006f, -corner)
                                scaleVector = Vector3(1.2f, 0.65f, 1.0f)
                            }
                        }
                    )
                }
            }

            ArenaThemeSkin.CUTE_PASTEL -> {
                // Clean soft cream trim band around the playful macaron block
                val creamMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4(1.0f, 0.98f, 0.94f, 1f))
                    setRoughness(0.40f)
                    setMetallic(0.02f)
                }
                val trimMesh = when (spec.shape) {
                    JumpGameMath.PlatformShape.BOX ->
                        MeshResource.createBox(Vector3(r * 2.02f, 0.012f, r * 2.02f), cornerRadius = 0.006f)
                    JumpGameMath.PlatformShape.CYLINDER ->
                        MeshResource.createCylinder(radius = r * 1.015f, height = 0.012f)
                }
                root.addChild(
                    ModelEntity(trimMesh, creamMat).apply {
                        setName("skin_cute_cream_band_${spec.id}")
                        components[TransformComponent::class.java]?.position = Vector3(0f, -h * 0.68f, 0f)
                    }
                )
            }

            ArenaThemeSkin.DESERT_SANDSTONE,
            ArenaThemeSkin.GLACIER_PALACE,
            ArenaThemeSkin.ROYAL_OBSIDIAN -> {
                // Clean architectural inlaid trim band (stepped sandstone / glacier crystal / royal 24K gold)
                val bandMesh = when (spec.shape) {
                    JumpGameMath.PlatformShape.BOX ->
                        MeshResource.createBox(Vector3(r * 2.04f, 0.008f, r * 2.04f), cornerRadius = 0.002f)
                    JumpGameMath.PlatformShape.CYLINDER ->
                        MeshResource.createCylinder(radius = r * 1.02f, height = 0.008f)
                }
                root.addChild(
                    ModelEntity(bandMesh, inlayMaterial).apply {
                        setName("skin_luxury_band_${spec.id}")
                        components[TransformComponent::class.java]?.position = Vector3(0f, -h * 0.70f, 0f)
                    }
                )
            }
        }
    }

    /**
     * Sleek floating 3D touch/pinch orb positioned cleanly in front of the tabletop.
     * Supports native PICO hand-tracking ray pinch, direct finger poke, and controller trigger with hover highlight.
     */
    private fun createChargeOrbEntity(): Entity {
        val root = Entity().apply {
            setName("jump_charge_orb")
            components[TransformComponent::class.java]?.position = Vector3(0f, -0.06f, 0.36f)
            components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createSphere(radius = 0.068f)),
                    physicsMaterial = PhysicsMaterialResource(),
                )
            )
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
        }

        val coreMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.86f, 0.72f, 0.38f, 1f))
            setRoughness(0.18f)
            setMetallic(0.88f)
            setEmissiveColor(Color4(0.24f, 0.18f, 0.05f, 1f))
        }
        root.addChild(
            ModelEntity(MeshResource.createSphere(radius = 0.036f), coreMat).apply {
                setName("charge_orb_core")
            }
        )

        val ringMat = createAdditiveGlowMaterial(Color4(0.42f, 0.90f, 1.0f, 1f), opacity = 0.35f)
        root.addChild(
            ModelEntity(
                MeshResource.createTorus(outerRingRadius = 0.052f, innerRingRadius = 0.0022f),
                ringMat,
            ).apply {
                setName("charge_orb_ring")
                components[TransformComponent::class.java]?.eulerAngles = EulerAngles(68f, 0f, 0f)
            }
        )

        return root
    }

    /** Create a glossy PBR golden double-pyramid star with a soft translucent light halo. */
    private fun createAirStarEntity(): Entity {
        val root = Entity().apply { setName("jump_air_star") }
        val starMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.84f, 0.22f, 1f))
            setRoughness(0.14f)
            setMetallic(0.85f)
            setEmissiveColor(Color4(0.45f, 0.34f, 0.05f, 1f))
        }
        val haloMat = createAdditiveGlowMaterial(
            color = Color4(1.0f, 0.92f, 0.45f, 1f),
            opacity = 0.26f,
        )
        root.addChild(
            ModelEntity(MeshResource.createCone(radius = 0.020f, height = 0.030f), starMat).apply {
                setName("air_star_top")
                components[TransformComponent::class.java]?.position = Vector3(0f, 0.015f, 0f)
            }
        )
        root.addChild(
            ModelEntity(MeshResource.createCone(radius = 0.020f, height = 0.030f), starMat).apply {
                setName("air_star_bottom")
                components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, -0.015f, 0f)
                    eulerAngles = EulerAngles(180f, 0f, 0f)
                }
            }
        )
        root.addChild(
            ModelEntity(MeshResource.createTorus(outerRingRadius = 0.032f, innerRingRadius = 0.0018f), haloMat).apply {
                setName("air_star_halo")
                components[TransformComponent::class.java]?.eulerAngles = EulerAngles(60f, 0f, 0f)
            }
        )
        return root
    }

    private fun createAdditiveGlowMaterial(color: Color4, opacity: Float): UnlitMaterial {
        return UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(color)
            setDepthWrite(false)
            setOpacity(opacity.coerceIn(0f, 1f))
        }
    }

    private fun createRingEntity(
        name: String,
        outerRadius: Float,
        innerRadius: Float,
        color: Color4,
    ): Entity {
        val mat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(color)
        }
        return ModelEntity(
            mesh = MeshResource.createTorus(
                outerRingRadius = outerRadius,
                innerRingRadius = innerRadius,
            ),
            material = mat,
        ).apply {
            setName(name)
            components[TransformComponent::class.java]?.eulerAngles = EulerAngles(90f, 0f, 0f)
        }
    }

    const val UNIFIED_PANEL_BASE_X = 0f
    const val UNIFIED_PANEL_BASE_Y = 1.48f
    const val UNIFIED_PANEL_BASE_Z = -1.08f
    const val MIN_HEIGHT_OFFSET = -0.55f
    const val MAX_HEIGHT_OFFSET = 0.55f
    private const val CUSTOM_PAWN_TARGET_SIZE = 0.135f

    /** Live-switch the world theme skin: updates studio lighting and rebuilds visible platforms in place. */
    fun applyThemeSkin(comp: JumpGameComponent, skin: ArenaThemeSkin) {
        comp.themeSkin = skin
        comp.hudState.themeSkin = skin

        // Adjust 3-point lighting tint to match the chosen world mood
        val (keyColor, fillColor) = when (skin) {
            ArenaThemeSkin.ARCHITECTURAL ->
                Color4(1.0f, 0.96f, 0.90f, 1f) to Color4(0.74f, 0.84f, 1.0f, 1f)
            ArenaThemeSkin.ZEN_KYOTO ->
                Color4(1.0f, 0.90f, 0.78f, 1f) to Color4(0.84f, 0.90f, 0.82f, 1f)
            ArenaThemeSkin.CUTE_PASTEL ->
                Color4(1.0f, 0.99f, 0.97f, 1f) to Color4(0.86f, 0.92f, 1.0f, 1f)
            ArenaThemeSkin.DESERT_SANDSTONE ->
                Color4(1.0f, 0.88f, 0.68f, 1f) to Color4(0.88f, 0.76f, 0.62f, 1f)
            ArenaThemeSkin.GLACIER_PALACE ->
                Color4(0.88f, 0.96f, 1.0f, 1f) to Color4(0.64f, 0.84f, 1.0f, 1f)
            ArenaThemeSkin.ROYAL_OBSIDIAN ->
                Color4(1.0f, 0.92f, 0.74f, 1f) to Color4(0.76f, 0.78f, 0.94f, 1f)
        }
        comp.keyLightEntity.components[DirectionalLightComponent::class.java]?.color = keyColor
        comp.skyFillLightEntity.components[DirectionalLightComponent::class.java]?.color = fillColor
        applyVrEnvironmentPalette(comp, skin)

        // Hot-swap visible platforms in place so the skin change is immediate
        for (i in comp.platforms.indices) {
            val old = comp.platforms[i]
            val oldY = old.entity.components[TransformComponent::class.java]?.position?.y ?: 0f
            val replacement = createPlatformEntity(old.spec, skin).apply {
                components[TransformComponent::class.java]?.position = Vector3(old.currentX, oldY, old.currentZ)
            }
            comp.worldRoot.addChild(replacement)
            old.entity.destroy()
            comp.platforms[i] = old.copy(entity = replacement)
        }

        // Also rebuild surrounding 3D ambient world props to match the new skin!
        comp.ambientFloaters.forEach { it.entity.destroy() }
        comp.ambientFloaters.clear()
        comp.ambientFloaters.addAll(createAmbientFloaters(comp.arenaRoot, skin))

        comp.hudState.feedback = "已切换 3D 主题世界：${skin.displayName}"
    }

    /** Toggle between Mixed Passthrough MR (false) and Full 360° Immersive VR Sanctuary (true). */
    fun setImmersiveVrMode(comp: JumpGameComponent, enabled: Boolean) {
        comp.hudState.isImmersiveVr = enabled
        val s = if (enabled) 1f else 0.001f
        comp.vrEnvironmentRoot.components[TransformComponent::class.java]?.scaleVector = Vector3(s, s, s)
        if (enabled) {
            applyVrEnvironmentPalette(comp, comp.themeSkin)
        }
    }

    private fun applyVrEnvironmentPalette(comp: JumpGameComponent, skin: ArenaThemeSkin) {
        val (sky, horizon, floor, accent) = when (skin) {
            ArenaThemeSkin.ARCHITECTURAL -> listOf(
                Color4(0.08f, 0.11f, 0.17f, 1f),
                Color4(0.15f, 0.21f, 0.30f, 1f),
                Color4(0.12f, 0.14f, 0.18f, 1f),
                Color4(0.78f, 0.65f, 0.38f, 1f),
            )
            ArenaThemeSkin.ZEN_KYOTO -> listOf(
                Color4(0.14f, 0.11f, 0.10f, 1f),
                Color4(0.28f, 0.20f, 0.15f, 1f),
                Color4(0.16f, 0.13f, 0.10f, 1f),
                Color4(0.80f, 0.58f, 0.32f, 1f),
            )
            ArenaThemeSkin.CUTE_PASTEL -> listOf(
                Color4(0.42f, 0.66f, 0.90f, 1f),
                Color4(0.76f, 0.86f, 0.96f, 1f),
                Color4(0.86f, 0.90f, 0.95f, 1f),
                Color4(0.98f, 0.72f, 0.52f, 1f),
            )
            ArenaThemeSkin.DESERT_SANDSTONE -> listOf(
                Color4(0.26f, 0.17f, 0.12f, 1f),
                Color4(0.56f, 0.36f, 0.20f, 1f),
                Color4(0.32f, 0.22f, 0.15f, 1f),
                Color4(0.88f, 0.70f, 0.36f, 1f),
            )
            ArenaThemeSkin.GLACIER_PALACE -> listOf(
                Color4(0.06f, 0.15f, 0.24f, 1f),
                Color4(0.16f, 0.34f, 0.48f, 1f),
                Color4(0.12f, 0.22f, 0.32f, 1f),
                Color4(0.74f, 0.92f, 1.0f, 1f),
            )
            ArenaThemeSkin.ROYAL_OBSIDIAN -> listOf(
                Color4(0.04f, 0.04f, 0.07f, 1f),
                Color4(0.10f, 0.09f, 0.14f, 1f),
                Color4(0.06f, 0.06f, 0.08f, 1f),
                Color4(0.94f, 0.78f, 0.36f, 1f),
            )
        }
        comp.vrSkyMaterial.setBaseColor(sky)
        comp.vrHorizonMaterial.setBaseColor(horizon)
        comp.vrFloorMaterial.setBaseColor(floor)
        comp.vrAccentMaterial.setBaseColor(accent)
    }

    /** Lightweight 360° VR Sky Sanctuary (starts hidden at 0.001x for MR Passthrough). */
    private fun createVrEnvironmentRoot(
        skyMat: UnlitMaterial,
        horizonMat: UnlitMaterial,
        floorMat: PhysicallyBasedMaterial,
        accentMat: PhysicallyBasedMaterial,
    ): Entity {
        val root = Entity().apply {
            setName("jump_vr_environment_root")
            components[TransformComponent::class.java]?.scaleVector = Vector3(0.001f, 0.001f, 0.001f)
        }
        // 1. 360° enclosing sky dome (FRONT culled -> renders interior!)
        root.addChild(
            ModelEntity(MeshResource.createSphere(radius = 12f), skyMat).apply {
                setName("vr_sky_dome")
            }
        )
        // 2. Atmospheric lower horizon band for rich depth
        root.addChild(
            ModelEntity(MeshResource.createCylinder(radius = 11.2f, height = 5.2f), horizonMat).apply {
                setName("vr_horizon_band")
                components[TransformComponent::class.java]?.position = Vector3(0f, -1.6f, 0f)
            }
        )
        // 3. Grounded architectural sanctuary deck beneath the tabletop
        root.addChild(
            ModelEntity(MeshResource.createCylinder(radius = 4.5f, height = 0.04f), floorMat).apply {
                setName("vr_sanctuary_floor")
                components[TransformComponent::class.java]?.position = Vector3(0f, -0.98f, 0f)
            }
        )
        root.addChild(
            ModelEntity(MeshResource.createTorus(outerRingRadius = 4.45f, innerRingRadius = 0.025f), accentMat).apply {
                setName("vr_sanctuary_rim")
                components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, -0.95f, 0f)
                    eulerAngles = EulerAngles(90f, 0f, 0f)
                }
            }
        )
        // 4. 8 distant sculpted monoliths sharing 1 mesh + 1 material for stereoscopic parallax
        val pillarMesh = MeshResource.createBox(Vector3(0.32f, 3.6f, 0.32f), cornerRadius = 0.02f)
        for (i in 0 until 8) {
            val angle = (i / 8f) * 2f * PI.toFloat() + 0.39f
            root.addChild(
                ModelEntity(pillarMesh, floorMat).apply {
                    setName("vr_monolith_$i")
                    components[TransformComponent::class.java]?.apply {
                        position = Vector3(cos(angle) * 6.4f, 0.6f, sin(angle) * 6.4f)
                        eulerAngles = EulerAngles(0f, -angle * 180f / PI.toFloat(), 0f)
                    }
                }
            )
        }
        return root
    }

    /** Switch to one of the 4 built-in 3D pawns. Must be called on the main thread. */
    fun applyPawnPreset(comp: JumpGameComponent, preset: PawnPreset) {
        clearPlayerVisualSlot(comp)
        comp.playerVisualSlot.addChild(createPawnPresetVisual(preset))
        comp.hudState.pawnPreset = preset
        comp.hudState.customModelName = null
        comp.hudState.feedback = "已切换棋子：${preset.displayName}"
    }

    /**
     * Replace the player's visual model with a user-imported GLB/GLTF/USDZ entity.
     * Automatically normalizes scale to ~13.5cm and grounds the bottom at y = 0.
     * Must be called on the main thread.
     */
    fun applyCustomPawnModel(comp: JumpGameComponent, loadedRoot: Entity, displayName: String) {
        clearPlayerVisualSlot(comp)

        // Normalize bounding box so any imported GLB sits flush on the platform at ideal pawn size
        val bounds = loadedRoot.getVisualBounds(relativeTo = loadedRoot, recursive = true)
        val sizeX = bounds.halfExtent.x * 2f
        val sizeY = bounds.halfExtent.y * 2f
        val sizeZ = bounds.halfExtent.z * 2f
        val maxDim = maxOf(sizeX, sizeY, sizeZ)
        if (maxDim > 0.0001f) {
            val uniformScale = CUSTOM_PAWN_TARGET_SIZE / maxDim
            val minY = bounds.center.y - bounds.halfExtent.y
            loadedRoot.components[TransformComponent::class.java]?.apply {
                scaleVector = Vector3(uniformScale, uniformScale, uniformScale)
                position = Vector3(
                    -bounds.center.x * uniformScale,
                    -minY * uniformScale,
                    -bounds.center.z * uniformScale,
                )
            }
        }

        comp.playerVisualSlot.addChild(loadedRoot)
        comp.hudState.customModelName = displayName
        comp.hudState.feedback = "已切换自定义棋子：$displayName"
    }

    /** Restore the built-in procedural Jump Jump pawn. Must be called on the main thread. */
    fun restoreDefaultPawnModel(comp: JumpGameComponent) {
        clearPlayerVisualSlot(comp)
        comp.playerVisualSlot.addChild(createDefaultPawnVisual())
        comp.hudState.customModelName = null
        comp.hudState.feedback = "已恢复默认跳一跳棋子"
    }

    private fun clearPlayerVisualSlot(comp: JumpGameComponent) {
        val existingChildren = comp.playerVisualSlot.getChildren().toList()
        existingChildren.forEach { child ->
            child.destroy()
        }
    }

    /** Apply tabletop transform and center the world midpoint between current and next platform. */
    fun applyTabletopLayout(comp: JumpGameComponent) {
        val hOffset = comp.heightOffsetMeters
        comp.arenaRoot.components[TransformComponent::class.java]?.apply {
            position = Vector3(
                JumpGameMath.ARENA_ANCHOR.x,
                JumpGameMath.ARENA_ANCHOR.y + hOffset,
                JumpGameMath.ARENA_ANCHOR.z,
            )
            scaleVector = Vector3(
                TABLETOP_WORLD_SCALE,
                TABLETOP_WORLD_SCALE,
                TABLETOP_WORLD_SCALE,
            )
        }
        applyPanelHeight(comp)

        val current = comp.platforms.getOrNull(comp.currentIndex)?.spec
        val next = comp.platforms.getOrNull(comp.currentIndex + 1)?.spec
        if (current != null && next != null) {
            comp.targetWorldOffsetX = -(current.centerX + next.centerX) * 0.5f
            comp.targetWorldOffsetY = 0f
            comp.targetWorldOffsetZ = -(current.centerZ + next.centerZ) * 0.5f
            comp.worldOffsetX = comp.targetWorldOffsetX
            comp.worldOffsetY = comp.targetWorldOffsetY
            comp.worldOffsetZ = comp.targetWorldOffsetZ
            comp.worldRoot.components[TransformComponent::class.java]?.position =
                Vector3(comp.worldOffsetX, comp.worldOffsetY, comp.worldOffsetZ)
        }

        comp.playerEntity.components[TransformComponent::class.java]?.scaleVector =
            Vector3(1f, 1f, 1f)
    }

    /** Synchronize 3D arena and unified panel to [JumpGameComponent.heightOffsetMeters]. */
    fun applyPanelHeight(comp: JumpGameComponent) {
        val h = comp.heightOffsetMeters
        comp.arenaRoot.components[TransformComponent::class.java]?.position = Vector3(
            JumpGameMath.ARENA_ANCHOR.x,
            JumpGameMath.ARENA_ANCHOR.y + h,
            JumpGameMath.ARENA_ANCHOR.z,
        )
        comp.unifiedPanelEntity?.components?.get(TransformComponent::class.java)?.apply {
            position = Vector3(
                UNIFIED_PANEL_BASE_X,
                UNIFIED_PANEL_BASE_Y + h,
                UNIFIED_PANEL_BASE_Z,
            )
        }
    }

    /** Destroy old platforms and reset the game to a fresh round. */
    fun resetGameEntities(comp: JumpGameComponent) {
        comp.platforms.forEach { it.entity.destroy() }
        comp.platforms.clear()

        val firstSpec = JumpGameMath.PlatformSpec(
            id = 0,
            centerX = 0f,
            centerZ = 0f,
            halfExtent = 0.125f,
            shape = JumpGameMath.PlatformShape.BOX,
            paletteIndex = 0,
            type = JumpGameMath.PlatformType.NORMAL,
        )
        val firstEntity = createPlatformEntity(firstSpec, comp.themeSkin)
        comp.worldRoot.addChild(firstEntity)
        comp.platforms.add(JumpGameComponent.LivePlatform(firstSpec, firstEntity))

        val secondSpec = JumpGameMath.generateNextPlatform(firstSpec, nextId = 1, score = 0)
        val secondEntity = createPlatformEntity(secondSpec, comp.themeSkin)
        comp.worldRoot.addChild(secondEntity)
        comp.platforms.add(JumpGameComponent.LivePlatform(secondSpec, secondEntity))

        comp.currentIndex = 0
        comp.nextPlatformId = 2
        comp.phase = GamePhase.READY
        comp.chargeSeconds = 0f
        comp.chargeSoundTimer = 0f
        comp.jumpElapsed = 0f
        comp.jumpDuration = JumpGameMath.JUMP_DURATION_SEC
        comp.jumpExtraApex = 0f
        comp.isSpringAutoJump = false
        comp.fallElapsed = 0f
        comp.rippleElapsed = -1f
        comp.burstElapsed = -1f
        comp.starActive = false
        comp.fragileTimer = -1f
        comp.fragileTickAccumulator = 0f
        comp.collapsingPlatformIndex = -1
        comp.feverRemaining = 0

        val (dirX, dirZ) = JumpGameMath.directionToNext(firstSpec, secondSpec)
        comp.playerEntity.components[TransformComponent::class.java]?.apply {
            position = Vector3(firstSpec.centerX, 0f, firstSpec.centerZ)
            eulerAngles = EulerAngles(0f, JumpGameMath.yawDegrees(dirX, dirZ), 0f)
        }

        // Hide dynamic effect entities
        comp.chargeRingEntity.components[TransformComponent::class.java]?.scaleVector =
            Vector3(0.001f, 0.001f, 0.001f)
        comp.landingRippleEntity.components[TransformComponent::class.java]?.scaleVector =
            Vector3(0.001f, 0.001f, 0.001f)
        comp.airStarEntity.components[TransformComponent::class.java]?.scaleVector =
            Vector3(0.001f, 0.001f, 0.001f)
        comp.aimingDots.forEach {
            it.components[TransformComponent::class.java]?.scaleVector = Vector3(0.001f, 0.001f, 0.001f)
        }
        comp.burstParticles.forEach {
            it.entity.components[TransformComponent::class.java]?.scaleVector =
                Vector3(0.001f, 0.001f, 0.001f)
        }
        comp.trailSpawnAccum = 0f
        comp.trailCursor = 0
        comp.lastTrailColorMode = -1
        comp.lastChargeColorMode = -1
        comp.chargeRatio = 0f
        comp.trailNodes.forEach {
            it.age = -1f
            it.entity.components[TransformComponent::class.java]?.scaleVector =
                Vector3(0.001f, 0.001f, 0.001f)
        }

        applyTabletopLayout(comp)

        comp.hudState.score = 0
        comp.hudState.combo = 0
        comp.hudState.feverRemaining = 0
        comp.hudState.starsCollected = 0
        comp.hudState.fragileCountdownSec = -1f
        comp.hudState.activePlatformBadge = null
        comp.hudState.chargeRatio = 0f
        comp.hudState.phase = GamePhase.READY
        comp.hudState.jumpsCount = 0
        comp.hudState.feedback = "按住蓄力区或手柄握持键(Grip)/A键蓄力，松开起跳！"
    }
}
