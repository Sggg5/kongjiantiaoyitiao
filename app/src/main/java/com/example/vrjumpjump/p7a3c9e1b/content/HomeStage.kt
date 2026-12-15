package com.example.vrjumpjump.p7a3c9e1b.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vrjumpjump.p7a3c9e1b.game.ArenaThemeSkin
import com.example.vrjumpjump.p7a3c9e1b.game.GamePhase
import com.example.vrjumpjump.p7a3c9e1b.game.JumpGameComponent
import com.example.vrjumpjump.p7a3c9e1b.game.JumpGameSystem
import com.example.vrjumpjump.p7a3c9e1b.game.JumpHudState
import com.example.vrjumpjump.p7a3c9e1b.game.JumpSceneBuilder
import com.example.vrjumpjump.p7a3c9e1b.game.JumpSoundEngine
import com.example.vrjumpjump.p7a3c9e1b.game.LeaderboardStore
import com.example.vrjumpjump.p7a3c9e1b.game.ModelFileScanner
import com.example.vrjumpjump.p7a3c9e1b.game.ModelSource
import com.example.vrjumpjump.p7a3c9e1b.game.PanelTab
import com.example.vrjumpjump.p7a3c9e1b.game.PawnPreset
import com.example.vrjumpjump.p7a3c9e1b.game.ShopCatalog
import com.example.vrjumpjump.p7a3c9e1b.game.ShopStore
import com.example.vrjumpjump.p7a3c9e1b.game.TrailStyle
import com.example.vrjumpjump.p7a3c9e1b.platform.ModelImportBus
import com.example.vrjumpjump.p7a3c9e1b.platform.ModelPickerActivity
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.controller.ControllerActionData
import com.pico.spatial.tracking.controller.ControllerTrackingProvider
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.foundation.gesture.SpatialPointerInfo
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

private const val UNIFIED_PANEL_ID = "jump_unified_panel"
private val LOCAL_PROFILES = listOf("PICO 玩家", "空间探索者", "跃迁达人", "访客")

@Composable
fun HomeStage() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val leaderboardStore = remember(context) { LeaderboardStore(context.applicationContext) }
    val shopStore = remember(context) { ShopStore(context.applicationContext) }
    val hudState = remember {
        val shop = shopStore.load()
        JumpHudState().apply {
            leaderboard = leaderboardStore.loadEntries()
            bestScore = leaderboardStore.loadBestScore()
            coins = shop.coins
            unlockedSkins = shop.unlockedSkins
            unlockedPawns = shop.unlockedPawns
            unlockedTrails = shop.unlockedTrails
            themeSkin = shop.equippedSkin
            pawnPreset = shop.equippedPawn
            trailStyle = shop.equippedTrail
            ModelFileScanner.ensureAppModelsDir(context.applicationContext)
            scannedModels = ModelFileScanner.scanAvailableModels(context.applicationContext)
        }
    }
    val soundEngine = remember { JumpSoundEngine() }
    val arenaRootRef = remember { AtomicReference<Entity?>(null) }
    val gameCompRef = remember { AtomicReference<JumpGameComponent?>(null) }
    val controllerProvider = remember { ControllerTrackingProvider() }

    fun withGameComponent(block: (JumpGameComponent) -> Unit) {
        gameCompRef.get()?.let(block)
    }

    fun refreshModelList() {
        hudState.scannedModels = ModelFileScanner.scanAvailableModels(context.applicationContext)
    }

    fun loadSelectedModel(source: ModelSource) {
        val displayName = when (source) {
            is ModelSource.AssetModel -> source.displayName
            is ModelSource.LocalFileModel -> source.displayName
        }
        hudState.isLoadingModel = true
        coroutineScope.launch {
            runCatching {
                when (source) {
                    is ModelSource.AssetModel -> Entity.loadSuspend(source.assetUri)
                    is ModelSource.LocalFileModel -> Entity.loadSuspend(source.file)
                }
            }.onSuccess { loadedRoot ->
                val currentComp = gameCompRef.get()
                if (currentComp != null) {
                    JumpSceneBuilder.applyCustomPawnModel(currentComp, loadedRoot, displayName)
                    hudState.isMenuExpanded = false
                } else {
                    loadedRoot.destroy()
                }
            }
            hudState.isLoadingModel = false
        }
    }

    DisposableEffect(Unit) {
        registerSystem<JumpGameSystem>()

        ModelImportBus.register { savedFile, _ ->
            if (savedFile != null) {
                coroutineScope.launch {
                    refreshModelList()
                    loadSelectedModel(
                        ModelSource.LocalFileModel(
                            file = savedFile,
                            displayName = savedFile.name,
                            folderHint = "已导入",
                        )
                    )
                }
            }
        }

        var wasChargeHeld = false
        var wasBHeld = false

        val actionListener = object : ControllerTrackingProvider.ControllerActionListener {
            override fun onControllerAction(action: ControllerActionData) {
                val chargeHeld = action.left.gripPressed ||
                    action.right.gripPressed ||
                    action.right.aButtonPressed ||
                    action.left.xButtonPressed

                if (chargeHeld && !wasChargeHeld) {
                    withGameComponent { it.pendingStartCharge = true }
                } else if (!chargeHeld && wasChargeHeld) {
                    withGameComponent { it.pendingReleaseCharge = true }
                }
                wasChargeHeld = chargeHeld

                val bHeld = action.right.bButtonPressed
                if (bHeld && !wasBHeld) {
                    withGameComponent { it.pendingRestart = true }
                }
                wasBHeld = bHeld

                val stickY = if (kotlin.math.abs(action.right.thumbstickValue.y) >= kotlin.math.abs(action.left.thumbstickValue.y)) {
                    action.right.thumbstickValue.y
                } else {
                    action.left.thumbstickValue.y
                }
                withGameComponent { it.thumbstickHeightInput = stickY }
            }
        }

        runCatching {
            controllerProvider.addControllerActionListener(actionListener)
            controllerProvider.start()
        }

        onDispose {
            runCatching {
                controllerProvider.removeControllerActionListener(actionListener)
                controllerProvider.stop()
            }
            unregisterSystem<JumpGameSystem>()
            ModelImportBus.unregister()
            gameCompRef.set(null)
            arenaRootRef.getAndSet(null)?.destroy()
            soundEngine.release()
        }
    }

    SpatialView(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // Native PICO 3D spatial pointer gesture on both the 3D pawn and the floating 3D golden orb
                detectSpatialPointerEvent(
                    context = context,
                    targetedToEntity = TargetEntity.any(),
                    onEvent = object : (List<SpatialPointerInfo>) -> Boolean {
                        override fun invoke(events: List<SpatialPointerInfo>): Boolean {
                            val ev = events.firstOrNull() ?: return false
                            when {
                                ev.isDownEvent() -> withGameComponent { it.pendingStartCharge = true }
                                ev.isUpEvent() -> withGameComponent { it.pendingReleaseCharge = true }
                            }
                            return true
                        }
                    },
                )
            },
        attachments = {
            AttachmentPanel(UNIFIED_PANEL_ID) {
                PicoTheme {
                    MinimalHudBar(
                        hudState = hudState,
                        onToggleMenu = {
                            val next = !hudState.isMenuExpanded
                            hudState.isMenuExpanded = next
                            if (next && hudState.activeTab == PanelTab.PAWN) refreshModelList()
                        },
                        onSelectTab = { tab ->
                            hudState.activeTab = tab
                            if (tab == PanelTab.PAWN) refreshModelList()
                        },
                        onToggleSound = {
                            val nextEnabled = !hudState.soundEnabled
                            hudState.soundEnabled = nextEnabled
                            soundEngine.isMuted = !nextEnabled
                        },
                        onAdjustHeight = { deltaMeters ->
                            withGameComponent { it.pendingHeightStepDelta += deltaMeters }
                        },
                        onSelectThemeSkin = { skin ->
                            val unlocked = skin.name in hudState.unlockedSkins
                            if (unlocked) {
                                withGameComponent { it.pendingThemeSkin = skin }
                                shopStore.saveEquipped(skin, hudState.pawnPreset, hudState.trailStyle)
                            } else {
                                val price = ShopCatalog.skinPrice(skin)
                                if (hudState.coins >= price) {
                                    hudState.coins -= price
                                    val nextSet = hudState.unlockedSkins + skin.name
                                    hudState.unlockedSkins = nextSet
                                    shopStore.saveCoins(hudState.coins)
                                    shopStore.saveUnlockedSkins(nextSet)
                                    shopStore.saveEquipped(skin, hudState.pawnPreset, hudState.trailStyle)
                                    soundEngine.playStarCollect()
                                    withGameComponent { it.pendingThemeSkin = skin }
                                }
                            }
                        },
                        onSelectPawnPreset = { preset ->
                            val unlocked = preset.name in hudState.unlockedPawns
                            if (unlocked) {
                                gameCompRef.get()?.let { comp ->
                                    JumpSceneBuilder.applyPawnPreset(comp, preset)
                                }
                                shopStore.saveEquipped(hudState.themeSkin, preset, hudState.trailStyle)
                            } else {
                                val price = ShopCatalog.pawnPrice(preset)
                                if (hudState.coins >= price) {
                                    hudState.coins -= price
                                    val nextSet = hudState.unlockedPawns + preset.name
                                    hudState.unlockedPawns = nextSet
                                    shopStore.saveCoins(hudState.coins)
                                    shopStore.saveUnlockedPawns(nextSet)
                                    shopStore.saveEquipped(hudState.themeSkin, preset, hudState.trailStyle)
                                    soundEngine.playStarCollect()
                                    gameCompRef.get()?.let { comp ->
                                        JumpSceneBuilder.applyPawnPreset(comp, preset)
                                    }
                                }
                            }
                        },
                        onSelectTrailStyle = { trail ->
                            val unlocked = trail.name in hudState.unlockedTrails
                            if (unlocked) {
                                hudState.trailStyle = trail
                                withGameComponent {
                                    it.trailStyle = trail
                                    it.lastTrailColorMode = -1
                                }
                                shopStore.saveEquipped(hudState.themeSkin, hudState.pawnPreset, trail)
                            } else {
                                val price = ShopCatalog.trailPrice(trail)
                                if (hudState.coins >= price) {
                                    hudState.coins -= price
                                    val nextSet = hudState.unlockedTrails + trail.name
                                    hudState.unlockedTrails = nextSet
                                    hudState.trailStyle = trail
                                    shopStore.saveCoins(hudState.coins)
                                    shopStore.saveUnlockedTrails(nextSet)
                                    shopStore.saveEquipped(hudState.themeSkin, hudState.pawnPreset, trail)
                                    soundEngine.playStarCollect()
                                    withGameComponent {
                                        it.trailStyle = trail
                                        it.lastTrailColorMode = -1
                                    }
                                }
                            }
                        },
                        onLaunchSystemFilePicker = {
                            runCatching { ModelPickerActivity.launch(context.applicationContext) }
                        },
                        onSelectModel = { source -> loadSelectedModel(source) },
                        onSwitchProfile = {
                            val idx = LOCAL_PROFILES.indexOf(hudState.playerName)
                            hudState.playerName = LOCAL_PROFILES[(idx + 1) % LOCAL_PROFILES.size]
                        },
                        onClearRecords = {
                            hudState.leaderboard = leaderboardStore.clearPlayerScores()
                            hudState.bestScore = 0
                            hudState.lastRecordedEntryId = null
                        },
                        onToggleImmersiveVr = {
                            gameCompRef.get()?.let { comp ->
                                JumpSceneBuilder.setImmersiveVrMode(comp, !hudState.isImmersiveVr)
                            }
                        },
                        onRestart = { withGameComponent { it.pendingRestart = true } },
                    )
                }
            }
        },
        initial = { content, attachment ->
            val arenaRoot = JumpSceneBuilder.createArenaRoot(hudState, soundEngine)
            arenaRootRef.set(arenaRoot)
            val comp = arenaRoot.components[JumpGameComponent::class.java]
            gameCompRef.set(comp)

            // Apply saved shop loadout (board skin, pawn, trail) on launch
            if (comp != null) {
                comp.trailStyle = hudState.trailStyle
                if (hudState.themeSkin != ArenaThemeSkin.ARCHITECTURAL) {
                    JumpSceneBuilder.applyThemeSkin(comp, hudState.themeSkin)
                }
                if (hudState.pawnPreset != PawnPreset.CLASSIC) {
                    JumpSceneBuilder.applyPawnPreset(comp, hudState.pawnPreset)
                }
            }

            comp?.onCoinsEarned = { deltaCoins ->
                if (deltaCoins > 0) {
                    hudState.coins += deltaCoins
                    shopStore.saveCoins(hudState.coins)
                }
            }

            comp?.onRoundFinished = { finalScore, finalMaxCombo ->
                if (finalScore > 0) {
                    val pawnName = hudState.customModelName ?: hudState.pawnPreset.displayName
                    val updated = leaderboardStore.recordScore(
                        playerName = hudState.playerName,
                        score = finalScore,
                        maxCombo = finalMaxCombo,
                        pawnLabel = pawnName,
                    )
                    hudState.leaderboard = updated
                    hudState.bestScore = maxOf(hudState.bestScore, finalScore)
                    hudState.lastRecordedEntryId = updated
                        .filterNot { it.isPresetTarget }
                        .maxByOrNull { it.id }?.id
                }
            }
            content.addEntity(arenaRoot)

            attachment.entity(UNIFIED_PANEL_ID)?.let { panelEntity ->
                panelEntity.components[TransformComponent::class.java]?.apply {
                    position = Vector3(
                        JumpSceneBuilder.UNIFIED_PANEL_BASE_X,
                        JumpSceneBuilder.UNIFIED_PANEL_BASE_Y,
                        JumpSceneBuilder.UNIFIED_PANEL_BASE_Z,
                    )
                    eulerAngles = EulerAngles(12f, 0f, 0f)
                }
                comp?.unifiedPanelEntity = panelEntity
                content.addEntity(panelEntity)
            }
        },
    )
}

@Composable
private fun MinimalHudBar(
    hudState: JumpHudState,
    onToggleMenu: () -> Unit,
    onSelectTab: (PanelTab) -> Unit,
    onToggleSound: () -> Unit,
    onAdjustHeight: (Float) -> Unit,
    onSelectThemeSkin: (ArenaThemeSkin) -> Unit,
    onSelectPawnPreset: (PawnPreset) -> Unit,
    onSelectTrailStyle: (TrailStyle) -> Unit,
    onLaunchSystemFilePicker: () -> Unit,
    onSelectModel: (ModelSource) -> Unit,
    onSwitchProfile: () -> Unit,
    onClearRecords: () -> Unit,
    onToggleImmersiveVr: () -> Unit,
    onRestart: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(440.dp)
            .clip(RoundedCornerShape(24.dp))
            .backgroundMaterial(true)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Ultra-clean top bar: Score + Coins + Status Badge + Restart / Shop
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = "${hudState.score}",
                    style = PicoTheme.typography.displaySmall,
                    color = PicoTheme.colorScheme.labelPrimary,
                )
                Column {
                    Text(
                        text = "最高 ${hudState.bestScore}  ·  🪙 ${hudState.coins}",
                        style = PicoTheme.typography.bodySmall,
                        color = PicoTheme.colorScheme.labelSecondary,
                    )
                    when {
                        hudState.fragileCountdownSec >= 0f -> Text(
                            text = "⚠️ ${String.format("%.1f", hudState.fragileCountdownSec)}s",
                            style = PicoTheme.typography.titleSmall,
                            color = PicoTheme.colorScheme.error,
                        )
                        hudState.activePlatformBadge != null -> Text(
                            text = hudState.activePlatformBadge!!,
                            style = PicoTheme.typography.bodySmall,
                            color = PicoTheme.colorScheme.interaction,
                        )
                        hudState.feverRemaining > 0 -> Text(
                            text = "🔥 x2 (${hudState.feverRemaining})",
                            style = PicoTheme.typography.titleSmall,
                            color = PicoTheme.colorScheme.interaction,
                        )
                        hudState.combo > 0 -> Text(
                            text = "连击 x${hudState.combo}",
                            style = PicoTheme.typography.bodySmall,
                            color = PicoTheme.colorScheme.interaction,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onToggleImmersiveVr) {
                    Text(
                        text = if (hudState.isImmersiveVr) "透视" else "沉浸",
                        style = PicoTheme.typography.bodySmall,
                    )
                }
                Button(onClick = onRestart) {
                    Text(text = "重开", style = PicoTheme.typography.bodySmall)
                }
                Button(onClick = onToggleMenu) {
                    Text(
                        text = if (hudState.isMenuExpanded) "收起" else "商店",
                        style = PicoTheme.typography.bodySmall,
                    )
                }
            }
        }

        // Game Over banner (only visible when fallen)
        if (hudState.phase == GamePhase.GAME_OVER) {
            Button(
                onClick = onRestart,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "本局结束 · 得分 ${hudState.score} · 点击再来一局",
                    style = PicoTheme.typography.titleSmall,
                )
            }
        }

        // Collapsible Settings Drawer (hidden by default so VR space stays spotless)
        if (hudState.isMenuExpanded) {
            // 3 clean tabs: 皮肤 / 棋子 / 排行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PanelTab.entries.forEach { tab ->
                    val selected = hudState.activeTab == tab
                    Button(
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = if (selected) "● ${tab.label}" else tab.label,
                            style = PicoTheme.typography.bodySmall,
                        )
                    }
                }
            }

            when (hudState.activeTab) {
                PanelTab.SKIN -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 185.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ArenaThemeSkin.entries.chunked(2).forEach { rowSkins ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowSkins.forEach { skin ->
                                    val unlocked = skin.name in hudState.unlockedSkins
                                    val price = ShopCatalog.skinPrice(skin)
                                    val active = unlocked && hudState.themeSkin == skin
                                    val label = when {
                                        active -> "✓ ${skin.displayName}"
                                        unlocked -> skin.displayName
                                        else -> "🔒 ${skin.displayName} 🪙$price"
                                    }
                                    Button(
                                        onClick = { onSelectThemeSkin(skin) },
                                        enabled = unlocked || hudState.coins >= price,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = label,
                                            style = PicoTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                PanelTab.PAWN -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 185.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PawnPreset.entries.chunked(2).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowPresets.forEach { preset ->
                                    val unlocked = preset.name in hudState.unlockedPawns
                                    val price = ShopCatalog.pawnPrice(preset)
                                    val active = unlocked && hudState.customModelName == null && hudState.pawnPreset == preset
                                    val label = when {
                                        active -> "✓ ${preset.displayName}"
                                        unlocked -> preset.displayName
                                        else -> "🔒 ${preset.displayName} 🪙$price"
                                    }
                                    Button(
                                        onClick = { onSelectPawnPreset(preset) },
                                        enabled = unlocked || hudState.coins >= price,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = label,
                                            style = PicoTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = onLaunchSystemFilePicker,
                            enabled = !hudState.isLoadingModel,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (hudState.isLoadingModel) "加载中…" else "导入自定义 GLB / USDZ",
                                style = PicoTheme.typography.bodySmall,
                            )
                        }
                        hudState.scannedModels.forEach { source ->
                            val title = when (source) {
                                is ModelSource.AssetModel -> source.displayName
                                is ModelSource.LocalFileModel -> source.displayName
                            }
                            val active = hudState.customModelName == title
                            Button(
                                onClick = { onSelectModel(source) },
                                enabled = !hudState.isLoadingModel,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (active) "✓ $title" else title,
                                    style = PicoTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }

                PanelTab.TRAIL -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 185.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TrailStyle.entries.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowItems.forEach { trail ->
                                    val unlocked = trail.name in hudState.unlockedTrails
                                    val price = ShopCatalog.trailPrice(trail)
                                    val active = unlocked && hudState.trailStyle == trail
                                    val label = when {
                                        active -> "✓ ${trail.displayName}"
                                        unlocked -> trail.displayName
                                        else -> "🔒 ${trail.displayName} 🪙$price"
                                    }
                                    Button(
                                        onClick = { onSelectTrailStyle(trail) },
                                        enabled = unlocked || hudState.coins >= price,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = label,
                                            style = PicoTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                PanelTab.RANK -> {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        hudState.leaderboard.take(5).forEachIndexed { index, entry ->
                            val isRecent = entry.id == hudState.lastRecordedEntryId && !entry.isPresetTarget
                            val rowBg = if (isRecent) {
                                PicoTheme.colorScheme.interaction.copy(alpha = 0.25f)
                            } else {
                                PicoTheme.colorScheme.fillTertiary
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(rowBg)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "#${index + 1} ${entry.playerName}",
                                    style = PicoTheme.typography.bodySmall,
                                    color = PicoTheme.colorScheme.labelPrimary,
                                )
                                Text(
                                    text = "${entry.score} 分",
                                    style = PicoTheme.typography.titleSmall,
                                    color = if (index < 3) PicoTheme.colorScheme.interaction else PicoTheme.colorScheme.labelPrimary,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Button(onClick = onSwitchProfile, modifier = Modifier.weight(1.3f)) {
                                Text(text = "昵称: ${hudState.playerName}", style = PicoTheme.typography.bodySmall)
                            }
                            Button(onClick = onClearRecords, modifier = Modifier.weight(0.7f)) {
                                Text(text = "清空", style = PicoTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // Compact bottom utility row: Height - / + and Sound
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(onClick = { onAdjustHeight(-0.08f) }, modifier = Modifier.weight(1f)) {
                    Text(text = "高度 -", style = PicoTheme.typography.bodySmall)
                }
                Button(onClick = { onAdjustHeight(0.08f) }, modifier = Modifier.weight(1f)) {
                    Text(text = "高度 +", style = PicoTheme.typography.bodySmall)
                }
                Button(onClick = onToggleSound, modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hudState.soundEnabled) "音效: 开" else "音效: 关",
                        style = PicoTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
