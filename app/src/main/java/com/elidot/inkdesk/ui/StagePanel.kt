package com.elidot.inkdesk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.elidot.inkdesk.domain.CalloutPinTone
import com.elidot.inkdesk.domain.CutawayAxis
import com.elidot.inkdesk.domain.MortiseAssemblyEngine
import com.elidot.inkdesk.domain.StudioLightingPreset
import com.elidot.inkdesk.model.ArtifactCatalog
import com.elidot.inkdesk.model.LayoutPreset
import com.elidot.inkdesk.model.PanelId
import com.elidot.inkdesk.model.Vec3
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.PolygonFillMode
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TitleBar
import com.pico.spatial.ui.design.ToggleableChip
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator

/**
 * Window A (Primary Center Stage):
 * Hosts the interactive PICO SpatialView 3D ECS stage asynchronously loading real GLB models via
 * `Entity.loadSuspend`, syncing exploded transforms, mortise snap tolerances (0.18m / 15°),
 * multi-axis Y/X/Z cutaway plane, 16+ 3D callout pin entities, 3 warm studio lighting rigs,
 * full component picking (7 Dougong parts / 6 parts on other exhibits), and spatial audio anchors.
 */
@Composable
fun StagePanel(
    viewModel: InkDeskViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val assemblyMode by viewModel.assemblyMode.collectAsStateWithLifecycle()
    val assemblyState by viewModel.assemblyState.collectAsStateWithLifecycle()
    val anchorState by viewModel.anchorState.collectAsStateWithLifecycle()
    val assemblyProgress = viewModel.assemblyProgress(assemblyState)
    val palette = InkDeskThemeTokens.paletteFor(state.ambientTheme)
    val artifact = viewModel.activeArtifact(state)
    val selectedPart = viewModel.selectedPart(state)
    val transforms = viewModel.partTransforms(state, assemblyState.cutaway.axis)
    val glbBinding = viewModel.glbSceneBinding(state, assemblyState.cutaway.axis)
    val calloutAnchors = viewModel.calloutAnchors(anchorState)
    val panelPoses = viewModel.panelPoses(state)
    val stagePose = panelPoses[PanelId.STAGE_CENTER]
    val caliperMm = viewModel.caliperDistanceMm(state)
    val spatialNavigator = LocalSpatialNavigator.current

    // Persistent ECS scene hierarchy owned across SpatialView updates (primitive reuse per SDK guide)
    val stageRootEntity = remember { Entity().apply { setName("inkdesk_stage_root") } }
    val modelStageHolder = remember { Entity().apply { setName("inkdesk_model_stage_holder") } }
    val anchorPinsRoot = remember { Entity().apply { setName("inkdesk_callout_pins_root") } }
    val keyLightEntity = remember { Entity().apply { setName("inkdesk_key_light") } }
    val rimLightEntity = remember { Entity().apply { setName("inkdesk_rim_light") } }
    val emberLightEntity = remember { Entity().apply { setName("inkdesk_ember_light") } }

    val pinSphereMesh = remember { MeshResource.createSphere(0.018f) }
    val pinCollisionShape = remember { ShapeResource.createSphere(radius = 0.036f) }
    val interactionPhysicsMaterial = remember { PhysicsMaterialResource() }
    val cutawayBoxMesh = remember { MeshResource.createBox(Vector3(0.92f, 0.008f, 0.92f), 0.004f) }
    val cinnabarPinMaterial = remember {
        UnlitMaterial.create().apply { setBaseColor(color4FromHex(0xFFD64527L)) }
    }
    val bronzePinMaterial = remember {
        UnlitMaterial.create().apply { setBaseColor(color4FromHex(0xFFC98A3AL)) }
    }
    val cutawayWireMaterial = remember {
        UnlitMaterial.create().apply {
            setBaseColor(color4FromHex(0xFF4F6253L))
            setPolygonFillMode(PolygonFillMode.LINE)
        }
    }
    val cutawayPlaneEntity = remember {
        Entity().apply {
            setName("inkdesk_cutaway_plane")
            components.set(ModelComponent(cutawayBoxMesh, cutawayWireMaterial))
            enabled = false
        }
    }

    val pinEntitiesMap = remember { mutableMapOf<String, Entity>() }
    val partEntitiesMap = remember { mutableMapOf<String, Entity>() }
    val partCollisionShapes = remember { mutableMapOf<String, ShapeResource>() }
    var loadedModelEntity by remember { mutableStateOf<Entity?>(null) }
    var modelLoadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        viewModel.bindStorageDirectory(context.filesDir)
    }

    LaunchedEffect(state.layoutPreset) {
        when (state.layoutPreset) {
            LayoutPreset.SURROUND_ARC, LayoutPreset.SIDE_BY_SIDE_COMPARE -> {
                spatialNavigator.openWindowContainer(
                    id = PanelId.AUDIO_FOCUS_LEFT.windowId,
                    tag = PanelId.AUDIO_FOCUS_LEFT.tag
                )
                spatialNavigator.openWindowContainer(
                    id = PanelId.NOTES_INSPECTOR_RIGHT.windowId,
                    tag = PanelId.NOTES_INSPECTOR_RIGHT.tag
                )
            }
            LayoutPreset.FOCUS_SINGLE -> {
                spatialNavigator.closeWindowContainer(
                    id = PanelId.AUDIO_FOCUS_LEFT.windowId,
                    tag = PanelId.AUDIO_FOCUS_LEFT.tag
                )
                spatialNavigator.closeWindowContainer(
                    id = PanelId.NOTES_INSPECTOR_RIGHT.windowId,
                    tag = PanelId.NOTES_INSPECTOR_RIGHT.tag
                )
            }
        }
    }

    // Asynchronous GLB exhibit loading via PICO Spatial SDK recommended Entity.loadSuspend path
    LaunchedEffect(artifact.id, glbBinding.glbAssetPath) {
        modelLoadError = null
        loadedModelEntity?.let { prev ->
            runCatching { prev.destroy() }
        }
        partEntitiesMap.clear()
        loadedModelEntity = null

        val loadResult = runCatching {
            Entity.loadSuspend("asset://${glbBinding.glbAssetPath}")
        }
        loadResult.onSuccess { modelRoot ->
            modelRoot.setName("exhibit_${artifact.id}")
            modelStageHolder.addChild(modelRoot)
            artifact.parts.forEach { part ->
                val found = findChildEntityBySafeName(modelRoot, part.glbNodeName)
                    ?: findChildEntityBySafeName(modelRoot, part.id)
                if (found != null) {
                    if (!found.components.has(CollisionComponent::class.java)) {
                        val partShape = partCollisionShapes.getOrPut("${artifact.id}:${part.id}") {
                            ShapeResource.createBox(
                                Vector3(
                                    (part.dimensionsMm.x / 1000f).coerceIn(0.12f, 0.90f),
                                    (part.dimensionsMm.y / 1000f).coerceIn(0.10f, 0.90f),
                                    (part.dimensionsMm.z / 1000f).coerceIn(0.12f, 0.90f)
                                )
                            )
                        }
                        found.components.set(
                            CollisionComponent(
                                collisionShape = listOf(partShape),
                                physicsMaterial = interactionPhysicsMaterial
                            )
                        )
                    }
                    found.components.set(InteractableComponent())
                    found.components.set(HoverEffectComponent())
                    partEntitiesMap[part.id] = found
                }
            }
            loadedModelEntity = modelRoot
        }.onFailure { err ->
            modelLoadError = err.message ?: "GLB 模型异步加载失败"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            loadedModelEntity?.let { runCatching { it.destroy() } }
            pinEntitiesMap.values.forEach { runCatching { it.destroy() } }
            pinEntitiesMap.clear()
            partEntitiesMap.clear()
            partCollisionShapes.clear()
            runCatching { stageRootEntity.destroy() }
            runCatching { pinSphereMesh.close() }
            runCatching { cutawayBoxMesh.close() }
            runCatching { cinnabarPinMaterial.close() }
            runCatching { bronzePinMaterial.close() }
            runCatching { cutawayWireMaterial.close() }
            viewModel.cleanUp()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header & View Telemetry
        TitleBar(
            modifier = Modifier.fillMaxWidth(),
            title = {
                Text(text = "砚境空间 · 3D 器物拆解主台")
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${artifact.titleZh}（${artifact.parts.size} 构件） · ${artifact.eraZh} · ${glbBinding.glbAssetPath}",
                style = PicoTheme.typography.bodySmall,
                color = palette.secondaryText
            )
            Text(
                text = "视点 ${state.orbitYawDegrees.toInt()}° | 舞台深 ${"%.2f".format(stagePose?.positionMeters?.z ?: -1.45f)}m | 间距 ${"%.0f".format(caliperMm)}mm",
                style = PicoTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.secondaryAccent
            )
        }

        // 4 Museum Exhibit Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ArtifactCatalog.exhibits.forEach { exhibit ->
                ToggleableChip(
                    isToggleOn = exhibit.id == artifact.id,
                    onClick = { viewModel.selectArtifact(exhibit.id) },
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(text = exhibit.titleZh)
                    }
                )
            }
        }

        // Architectural Museum Studio Lighting 3-Preset Bar + 3D Callout Pin Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioLightingPreset.entries.forEach { preset ->
                ToggleableChip(
                    isToggleOn = anchorState.lightingPreset == preset,
                    onClick = { viewModel.setStudioLightingPreset(preset) },
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(text = "${preset.labelZh} ${preset.kelvin}K")
                    }
                )
            }
            ToggleableChip(
                isToggleOn = anchorState.showPinsIn3D,
                onClick = { viewModel.toggleShowPinsIn3D() },
                label = {
                    Text(text = if (anchorState.showPinsIn3D) "3D 锚点开 (${calloutAnchors.size})" else "3D 锚点关")
                }
            )
        }

        // 3D SpatialView Volumetric Stage + Direct Pinch/Ray Orbit Drag
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.cardSurface)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        viewModel.orbitBy(dragAmount.x * 0.35f, dragAmount.y * 0.25f)
                    }
                }
        ) {
            SpatialView(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectSpatialTapGesture(context, targetedToEntity = TargetEntity.any()) { tapValue ->
                            val hit = tapValue.targetEntity ?: return@detectSpatialTapGesture
                            val matchedPinId = pinEntitiesMap.entries
                                .firstOrNull { (_, pinEntity) -> pinEntity == hit }
                                ?.key
                            if (matchedPinId != null) {
                                viewModel.selectCalloutAnchor(matchedPinId)
                                return@detectSpatialTapGesture
                            }
                            val matchedPartId = partEntitiesMap.entries
                                .firstOrNull { (_, partEntity) -> containsEntity(partEntity, hit) }
                                ?.key
                            if (matchedPartId != null) {
                                viewModel.selectPart(matchedPartId)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectSpatialDragGesture(context, targetedToEntity = TargetEntity.hit(modelStageHolder)) { dragValue ->
                            viewModel.orbitBy(dragValue.dragAmount.x * 0.28f, dragValue.dragAmount.y * 0.20f)
                        }
                    },
                update = { _, _ ->
                    // 1. Apply PanelPose & orbit angles to volumetric model stage holder
                    val poseOffset = stagePose?.positionMeters ?: Vec3(0f, 0.04f, -1.45f)
                    modelStageHolder.components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(poseOffset.x * 0.15f, -0.05f, 0f))
                        setQuaternion(
                            EulerAngles(state.orbitPitchDegrees, state.orbitYawDegrees, 0f).toQuat()
                        )
                    }

                    // 2. Apply Studio Lighting Preset to ECS Directional & Point Lights
                    val preset = anchorState.lightingPreset
                    keyLightEntity.components[TransformComponent::class.java]?.setQuaternion(
                        EulerAngles(-preset.elevationDeg, preset.azimuthDeg, 0f).toQuat()
                    )
                    keyLightEntity.components.set(
                        DirectionalLightComponent(
                            color = color4FromHex(preset.keyColorHex or 0xFF000000L),
                            intensity = preset.keyIntensity * 720f,
                            castsShadowEnabled = true
                        )
                    )
                    rimLightEntity.components.set(
                        PointLightComponent(
                            color = color4FromHex(preset.rimColorHex or 0xFF000000L),
                            intensity = preset.rimIntensity * 420f,
                            attenuationRadius = 3.2f
                        )
                    )
                    emberLightEntity.components.set(
                        PointLightComponent(
                            color = color4FromHex(preset.emberColorHex or 0xFF000000L),
                            intensity = preset.emberIntensity * 380f,
                            attenuationRadius = 2.4f
                        )
                    )

                    // 3. Apply Exploded or Mortise Assembly Part Transforms + Multi-Axis Cutaway
                    val cutaway = assemblyState.cutaway
                    cutawayPlaneEntity.enabled = cutaway.enabled
                    cutawayPlaneEntity.components[TransformComponent::class.java]?.apply {
                        when (cutaway.axis) {
                            CutawayAxis.Y -> {
                                setPosition(Vector3(0f, cutaway.offsetMeters, 0f))
                                setQuaternion(EulerAngles(0f, 0f, 0f).toQuat())
                            }
                            CutawayAxis.X -> {
                                setPosition(Vector3(cutaway.offsetMeters, 0f, 0f))
                                setQuaternion(EulerAngles(0f, 0f, 90f).toQuat())
                            }
                            CutawayAxis.Z -> {
                                setPosition(Vector3(0f, 0f, cutaway.offsetMeters))
                                setQuaternion(EulerAngles(90f, 0f, 0f).toQuat())
                            }
                        }
                    }

                    val transformMap = transforms.associateBy { it.partId }
                    artifact.parts.forEach { part ->
                        val partEntity = partEntitiesMap[part.id] ?: return@forEach
                        if (assemblyMode) {
                            val livePart = assemblyState.parts[part.id] ?: return@forEach
                            partEntity.enabled = !cutaway.enabled ||
                                !viewModel.assemblyEngine.isPointClipped(livePart.position, cutaway)
                            partEntity.components[TransformComponent::class.java]?.apply {
                                setPosition(Vector3(livePart.position.x, livePart.position.y, livePart.position.z))
                                setQuaternion(EulerAngles(0f, livePart.yawDeg, 0f).toQuat())
                                val scale = if (part.id == selectedPart.id || part.id == assemblyProgress.activePartId) 1.04f else 1.0f
                                setScale(Vector3(scale, scale, scale))
                            }
                        } else {
                            val xf = transformMap[part.id] ?: return@forEach
                            partEntity.enabled = !xf.clippedBySection &&
                                (!cutaway.enabled || !viewModel.assemblyEngine.isPointClipped(xf.localPosition, cutaway))
                            partEntity.components[TransformComponent::class.java]?.apply {
                                setPosition(Vector3(xf.localPosition.x, xf.localPosition.y, xf.localPosition.z))
                                setQuaternion(EulerAngles(0f, 0f, 0f).toQuat())
                                val scale = 1.0f + xf.highlightWeight * 0.06f
                                setScale(Vector3(scale, scale, scale))
                            }
                        }
                    }

                    // 4. Sync 16+ 3D Spatial Callout Pin Entities (cinnabar/bronze shared materials)
                    anchorPinsRoot.enabled = anchorState.showPinsIn3D
                    val validIds = calloutAnchors.map { it.id }.toSet()
                    val staleIds = pinEntitiesMap.keys.filter { it !in validIds }
                    staleIds.forEach { staleId ->
                        pinEntitiesMap.remove(staleId)?.let { runCatching { it.destroy() } }
                    }
                    calloutAnchors.forEach { pin ->
                        val entity = pinEntitiesMap.getOrPut(pin.id) {
                            val mat = if (pin.tone == CalloutPinTone.CINNABAR) {
                                cinnabarPinMaterial
                            } else {
                                bronzePinMaterial
                            }
                            Entity().apply {
                                setName(sanitizeSdkEntityName("pin_${pin.id}"))
                                components.set(ModelComponent(pinSphereMesh, mat))
                                components.set(
                                    CollisionComponent(
                                        collisionShape = listOf(pinCollisionShape),
                                        physicsMaterial = interactionPhysicsMaterial
                                    )
                                )
                                components.set(InteractableComponent())
                                components.set(HoverEffectComponent())
                            }.also { anchorPinsRoot.addChild(it) }
                        }
                        val partPos = if (assemblyMode) {
                            assemblyState.parts[pin.partId]?.position
                        } else {
                            transformMap[pin.partId]?.localPosition
                        } ?: Vec3.ZERO
                        val worldPinPos = partPos + pin.localOffset
                        val scale = if (pin.id == anchorState.selectedAnchorId) 1.45f else 1.0f
                        entity.components[TransformComponent::class.java]?.apply {
                            setPosition(Vector3(worldPinPos.x, worldPinPos.y, worldPinPos.z))
                            setScale(Vector3(scale, scale, scale))
                        }
                    }
                },
                initial = { content, _ ->
                    stageRootEntity.addChild(lightingRootSetup(keyLightEntity, rimLightEntity, emberLightEntity))
                    modelStageHolder.addChild(cutawayPlaneEntity)
                    modelStageHolder.addChild(anchorPinsRoot)
                    stageRootEntity.addChild(modelStageHolder)
                    content.addEntity(stageRootEntity)
                    // Register 4 PICO ECS Spatial Audio Anchor Entities + Hinoki Snap SFX
                    viewModel.audioBridge.loadAndRegisterDefaultAnchors(
                        stageRoot = stageRootEntity,
                        anchors = state.soundAnchors,
                        context = context
                    )
                    viewModel.audioBridge.applySpatialStates(
                        anchors = state.soundAnchors,
                        renderStates = viewModel.evaluateAudio(state),
                        masterEnabled = state.spatialAudioMasterEnabled
                    )
                }
            )

            // Subtle GLB telemetry / error badge top-left inside stage
            Text(
                text = modelLoadError ?: "PICO Spatial GLB · ${artifact.parts.size} 件可拾取构件 · 阈值 ${MortiseAssemblyEngine.DEFAULT_SNAP_DISTANCE_METERS}m / ${MortiseAssemblyEngine.DEFAULT_SNAP_ANGLE_DEG.toInt()}°",
                style = PicoTheme.typography.bodySmall,
                color = if (modelLoadError != null) PicoTheme.colorScheme.error else palette.subtleText,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            )

            // Interactive Part Pills overlaid at bottom without .take(5) truncation (shows all 7 or 6 parts!)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                artifact.parts.chunked(4).forEach { rowParts ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowParts.forEach { part ->
                            val isSelected = part.id == selectedPart.id
                            val partTransform = transforms.firstOrNull { it.partId == part.id }
                            val clipped = partTransform?.clippedBySection == true
                            val lockedInAssembly = assemblyMode && assemblyState.parts[part.id]?.locked == true
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .then(if (clipped) Modifier.alpha(LocalDisableAlpha.current) else Modifier)
                                    .clip(RoundedCornerShape(12.dp))
                                    .spatialHoverEffect()
                                    .clickable { viewModel.selectPart(part.id) }
                                    .background(
                                        when {
                                            isSelected -> palette.primaryAccent
                                            lockedInAssembly -> palette.secondaryAccent
                                            else -> palette.elevatedSurface
                                        }
                                    )
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (if (lockedInAssembly) "✓ " else "") + part.nameZh.substringBefore("（"),
                                    style = PicoTheme.typography.labelMedium,
                                    color = if (isSelected || lockedInAssembly) palette.accentForeground else palette.primaryText
                                )
                            }
                        }
                        repeat(4 - rowParts.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Exploded View / Interactive Mortise Snap Assembly + Direct Move/Nudge/AttemptSnap + Cutaway Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.setAssemblyMode(!assemblyMode) },
                colors = if (assemblyMode) {
                    ButtonDefaults.buttonColors(
                        containerColor = palette.primaryAccent,
                        contentColor = palette.accentForeground
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(if (assemblyMode) "榫卯拼装中" else "切换榫卯拼装")
            }

            if (assemblyMode) {
                val activeStepId = assemblyProgress.activePartId
                val activeLivePart = activeStepId?.let { assemblyState.parts[it] }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "榫卯磁吸进度：${assemblyProgress.lockedCount}/${assemblyProgress.totalSteps} · ${assemblyState.lastEventMessageZh}",
                        style = PicoTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.primaryText
                    )
                    if (activeStepId != null && activeLivePart != null) {
                        val approachRatio = viewModel.assemblyEngine.computePartApproachRatio(assemblyState, activeStepId)
                        Slider(
                            value = approachRatio,
                            onValueChange = { nextRatio ->
                                val step = assemblyState.steps.firstOrNull { it.partId == activeStepId }
                                if (step != null) {
                                    val updated = viewModel.assemblyEngine.setPartApproachRatio(
                                        assemblyState,
                                        activeStepId,
                                        nextRatio,
                                        activeLivePart.yawDeg * (1f - nextRatio)
                                    ).parts[activeStepId]
                                    if (updated != null) {
                                        viewModel.moveAssemblyPart(activeStepId, updated.position, updated.yawDeg)
                                    }
                                }
                            }
                        )
                    }
                }
                Button(
                    onClick = {
                        viewModel.nudgeActiveAssemblyPart(Vec3(0f, -0.04f, 0f), deltaYawDeg = -4f)
                    }
                ) {
                    Text("微调落位")
                }
                Button(
                    onClick = {
                        val activeId = assemblyProgress.activePartId
                        if (activeId != null) {
                            viewModel.attemptSnapAssemblyPart(activeId)
                        }
                    }
                ) {
                    Text("磁吸检定")
                }
                Button(
                    onClick = { viewModel.assistSnapActivePart() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryAccent,
                        contentColor = palette.accentForeground
                    )
                ) {
                    Text(if (assemblyProgress.isComplete) "全器已合" else "一键对位")
                }
                Button(
                    onClick = { viewModel.resetAssembly() }
                ) {
                    Text("复位")
                }
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "爆炸视图拆解进度：${(state.explodeProgress * 100).toInt()}%",
                        style = PicoTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.primaryText
                    )
                    Slider(
                        value = state.explodeProgress,
                        onValueChange = { viewModel.setExplodeProgress(it) }
                    )
                }

                Button(
                    onClick = {
                        viewModel.setExplodeProgress(if (state.explodeProgress > 0.5f) 0f else 0.85f)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryAccent,
                        contentColor = palette.accentForeground
                    )
                ) {
                    Text(if (state.explodeProgress > 0.5f) "一键合榫" else "一键全拆")
                }
            }

            Button(
                onClick = {
                    viewModel.updateCutawayPlane(enabled = !assemblyState.cutaway.enabled)
                }
            ) {
                Text(if (assemblyState.cutaway.enabled) "关闭剖面" else "剖面切片")
            }
        }

        if (assemblyState.cutaway.enabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CutawayAxis.entries.forEach { axis ->
                    ToggleableChip(
                        isToggleOn = assemblyState.cutaway.axis == axis,
                        onClick = { viewModel.updateCutawayPlane(enabled = true, axis = axis) },
                        label = { Text(axis.name) }
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${assemblyState.cutaway.axis.labelZh}：${"%.2f".format(assemblyState.cutaway.offsetMeters)}m",
                        style = PicoTheme.typography.bodySmall,
                        color = palette.secondaryText
                    )
                    Slider(
                        value = assemblyState.cutaway.offsetMeters,
                        valueRange = -0.85f..0.95f,
                        onValueChange = { nextOffset ->
                            viewModel.updateCutawayPlane(enabled = true, offsetMeters = nextOffset)
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

private fun lightingRootSetup(
    keyLight: Entity,
    rimLight: Entity,
    emberLight: Entity
): Entity = Entity().apply {
    setName("inkdesk_studio_lighting")
    rimLight.components[TransformComponent::class.java]?.setPosition(Vector3(-1.1f, 0.9f, 0.9f))
    emberLight.components[TransformComponent::class.java]?.setPosition(Vector3(0.9f, -0.35f, 0.65f))
    addChild(keyLight)
    addChild(rimLight)
    addChild(emberLight)
}

private fun color4FromHex(argb: Long): Color4 {
    val a = ((argb ushr 24) and 0xFFL).toFloat() / 255f
    val r = ((argb ushr 16) and 0xFFL).toFloat() / 255f
    val g = ((argb ushr 8) and 0xFFL).toFloat() / 255f
    val b = (argb and 0xFFL).toFloat() / 255f
    return Color4(r, g, b, if (a > 0f) a else 1f)
}

private fun sanitizeSdkEntityName(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9_]"), "_")

private fun findChildEntityBySafeName(root: Entity, targetName: String): Entity? {
    val normalizedTarget = targetName.lowercase()
    val queue = ArrayDeque<Entity>()
    queue.add(root)
    while (queue.isNotEmpty()) {
        val node = queue.removeFirst()
        val nodeName = runCatching { node.getName() }.getOrNull().orEmpty().lowercase()
        if (nodeName == normalizedTarget || nodeName.contains(normalizedTarget)) {
            return node
        }
        runCatching { node.getChildren() }.getOrNull()?.forEach { child ->
            queue.add(child)
        }
    }
    return null
}

private fun containsEntity(root: Entity, target: Entity): Boolean {
    val queue = ArrayDeque<Entity>()
    queue.add(root)
    while (queue.isNotEmpty()) {
        val node = queue.removeFirst()
        if (node == target) return true
        runCatching { node.getChildren() }.getOrNull()?.forEach { child ->
            queue.add(child)
        }
    }
    return false
}
