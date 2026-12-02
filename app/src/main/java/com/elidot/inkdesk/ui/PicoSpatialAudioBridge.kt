package com.elidot.inkdesk.ui

import android.content.Context
import com.elidot.inkdesk.model.SoundAnchorId
import com.elidot.inkdesk.model.SpatialAudioAnchor
import com.elidot.inkdesk.model.SpatialAudioRenderState
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.math.Vector3
import java.io.File

/**
 * Bridges InkDesk's pure Kotlin SpatialAudioEngine outputs to PICO Spatial SDK ECS
 * audio entities (mono AudioResource + ObjectAudioComponent via Entity.prepareAudio)
 * so each soundscape anchor emits positioned 3D audio in PICO OS 6.
 */
class PicoSpatialAudioBridge {
    private val anchorEntities = mutableMapOf<SoundAnchorId, Entity>()
    private val ownedAnchorEntities = mutableListOf<Entity>()
    private val controllers = mutableMapOf<SoundAnchorId, AudioPlayerController>()
    private val playingFlags = mutableMapOf<SoundAnchorId, Boolean>()
    private val ownedResources = mutableListOf<AudioResource>()
    private var snapFeedbackEntity: Entity? = null
    private var snapFeedbackController: AudioPlayerController? = null

    fun registerAnchorEntity(
        id: SoundAnchorId,
        entity: Entity,
        controller: AudioPlayerController? = null
    ) {
        anchorEntities[id] = entity
        if (controller != null) {
            controllers[id] = controller
            playingFlags[id] = false
        }
    }

    /**
     * Loads the 4 mono environmental anchor stems plus tactile Hinoki mortise snap cue
     * from packaged WAV assets under assets/audio (with res/raw storage extraction fallback) and
     * registers each child Entity under [stageRoot].
     */
    fun loadAndRegisterDefaultAnchors(
        stageRoot: Entity,
        anchors: List<SpatialAudioAnchor>,
        context: Context? = null
    ) {
        anchors.forEach { anchor ->
            if (controllers.containsKey(anchor.id)) return@forEach
            val audioEntity = Entity().apply {
                setName("audio_${anchor.id.rawAudioName}")
                components[TransformComponent::class.java]?.setPosition(
                    Vector3(
                        anchor.positionMeters.x,
                        anchor.positionMeters.y,
                        anchor.positionMeters.z
                    )
                )
            }
            stageRoot.addChild(audioEntity)
            ownedAnchorEntities.add(audioEntity)

            val resource = loadMonoAudioResource(
                name = "inkdesk_${anchor.id.rawAudioName}",
                assetRelPath = "audio/${anchor.id.rawAudioName}.wav",
                rawName = anchor.id.rawAudioName,
                context = context
            )
            if (resource != null) {
                ownedResources.add(resource)
                val controller = runCatching { audioEntity.prepareAudio(resource) }.getOrNull()
                registerAnchorEntity(anchor.id, audioEntity, controller)
            } else {
                registerAnchorEntity(anchor.id, audioEntity, null)
            }
        }

        if (snapFeedbackController == null) {
            val sfxEntity = Entity().apply {
                setName("audio_hinoki_snap_sfx")
                components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0.1f, -0.8f))
            }
            stageRoot.addChild(sfxEntity)
            snapFeedbackEntity = sfxEntity
            val snapRes = loadMonoAudioResource(
                name = "inkdesk_hinoki_snap",
                assetRelPath = "audio/hinoki_snap.wav",
                rawName = "hinoki_snap",
                context = context
            )
            if (snapRes != null) {
                ownedResources.add(snapRes)
                snapFeedbackController = runCatching { sfxEntity.prepareAudio(snapRes) }.getOrNull()
            }
        }
    }

    private fun loadMonoAudioResource(
        name: String,
        assetRelPath: String,
        rawName: String,
        context: Context?
    ): AudioResource? {
        runCatching {
            return AudioResource.load(name, assetRelPath, LoadType.FROM_ASSETS)
        }
        if (context == null) return null
        return runCatching {
            val rawId = context.resources.getIdentifier(rawName, "raw", context.packageName)
            if (rawId == 0) return null
            val outFile = File(context.cacheDir, "$rawName.wav")
            if (!outFile.exists()) {
                context.resources.openRawResource(rawId).use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            AudioResource.load(name, outFile.absolutePath, LoadType.FROM_STORAGE)
        }.getOrNull()
    }

    fun playMortiseSnapCue(masterEnabled: Boolean = true) {
        if (!masterEnabled) return
        snapFeedbackController?.let { controller ->
            runCatching {
                controller.stop()
                controller.setVolume(0.85f)
                controller.setLoop(false)
                controller.play()
            }
        }
    }

    fun applySpatialStates(
        anchors: List<SpatialAudioAnchor>,
        renderStates: List<SpatialAudioRenderState>,
        masterEnabled: Boolean = true
    ) {
        val stateMap = renderStates.associateBy { it.anchorId }
        anchors.forEach { anchor ->
            anchorEntities[anchor.id]?.components?.get(TransformComponent::class.java)?.setPosition(
                Vector3(anchor.positionMeters.x, anchor.positionMeters.y, anchor.positionMeters.z)
            )
            val render = stateMap[anchor.id] ?: return@forEach
            val controller = controllers[anchor.id] ?: return@forEach
            val shouldPlay = masterEnabled && render.active
            val combinedVolume = ((render.leftGain + render.rightGain) * 0.7071f).coerceIn(0f, 1f)
            if (shouldPlay) {
                controller.setVolume(combinedVolume)
                controller.setLoop(true)
                if (playingFlags[anchor.id] != true) {
                    controller.play()
                    playingFlags[anchor.id] = true
                }
            } else if (playingFlags[anchor.id] == true) {
                controller.stop()
                playingFlags[anchor.id] = false
            }
        }
    }

    fun release() {
        controllers.values.forEach { controller ->
            runCatching {
                controller.stop()
                controller.close()
            }
        }
        controllers.clear()
        playingFlags.clear()

        snapFeedbackController?.let { controller ->
            runCatching {
                controller.stop()
                controller.close()
            }
        }
        snapFeedbackController = null
        snapFeedbackEntity?.let { entity -> runCatching { entity.destroy() } }
        snapFeedbackEntity = null

        ownedAnchorEntities.forEach { entity -> runCatching { entity.destroy() } }
        ownedAnchorEntities.clear()
        anchorEntities.clear()

        ownedResources.forEach { resource -> runCatching { resource.close() } }
        ownedResources.clear()
    }
}
