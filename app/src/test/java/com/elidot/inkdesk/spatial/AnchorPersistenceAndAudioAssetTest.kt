package com.elidot.inkdesk.spatial

import com.elidot.inkdesk.domain.CalloutPinTone
import com.elidot.inkdesk.domain.CameraFocusTarget
import com.elidot.inkdesk.domain.SpatialAnchorEngine
import com.elidot.inkdesk.domain.SpatialCalloutAnchor
import com.elidot.inkdesk.domain.StudioLightingPreset
import com.elidot.inkdesk.model.SoundAnchorId
import com.elidot.inkdesk.model.Vec3
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnchorPersistenceAndAudioAssetTest {

    @Test
    fun persistenceCodecAndFileStoreRoundTripCustomAnchorsAndAudioMaster() {
        val anchorEngine = SpatialAnchorEngine()
        val initial = anchorEngine.createState("dougong_bell")
        val added = anchorEngine.addCustomAnchor(
            state = initial,
            artifactId = "dougong_bell",
            partId = "ang_lever",
            titleZh = "现场批注\"下昂\"",
            craftDetailZh = "实测杠杆悬挑刚度\n零铁钉纯榫锁",
            tone = CalloutPinTone.CINNABAR
        )
        assertTrue(added.ok)
        val customList = added.state.anchorsByArtifact.values.flatten().filter { it.isCustom }
        assertEquals(1, customList.size)

        val tmpDir = Files.createTempDirectory("inkdesk_persist_test").toFile()
        try {
            val storeFile = File(tmpDir, "inkdesk_workspace_state.json")
            val fileStore = FileAnchorPersistenceStore(storeFile)
            val snapshot = PersistedWorkspaceState(
                customAnchors = customList,
                lightingPreset = StudioLightingPreset.WARM_LANTERN,
                spatialAudioMasterEnabled = false
            )
            val saveRes = fileStore.save(snapshot)
            assertTrue(saveRes.isSuccess)
            assertTrue(storeFile.exists())

            val loaded = fileStore.load()
            assertEquals(StudioLightingPreset.WARM_LANTERN, loaded.lightingPreset)
            assertFalse(loaded.spatialAudioMasterEnabled)
            assertEquals(1, loaded.customAnchors.size)
            assertEquals("现场批注\"下昂\"", loaded.customAnchors.first().titleZh)
            assertTrue(loaded.customAnchors.first().craftDetailZh.contains("\n"))

            val restoredState = anchorEngine.createState(
                activeArtifactId = "dougong_bell",
                customAnchors = loaded.customAnchors,
                lightingPreset = loaded.lightingPreset
            )
            val pins = anchorEngine.anchorsFor(restoredState, "dougong_bell")
            assertTrue(pins.any { it.isCustom && it.titleZh == "现场批注\"下昂\"" })
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun malformedPersistenceJsonFallsBackSafelyToDefaults() {
        val tmpDir = Files.createTempDirectory("inkdesk_corrupt_test").toFile()
        try {
            val file = File(tmpDir, "broken.json")
            file.writeText("{not-valid-json", Charsets.UTF_8)
            val loaded = FileAnchorPersistenceStore(file).load()
            assertEquals(StudioLightingPreset.KYOTO_MORNING, loaded.lightingPreset)
            assertTrue(loaded.spatialAudioMasterEnabled)
            assertTrue(loaded.customAnchors.isEmpty())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun reportExporterAndStoreMasterAudioMuteStateWorkEndToEnd() {
        val tmpDir = Files.createTempDirectory("inkdesk_report_test").toFile()
        try {
            val store = SpatialSessionStore()
            store.setComparePart("huagong")
            assertEquals("huagong", store.state.comparePartId)

            store.setSpatialAudioMasterEnabled(false)
            assertFalse(store.state.spatialAudioMasterEnabled)

            val markdown = store.exportMarkdownReport(
                lightingPreset = StudioLightingPreset.GALLERY_ZENITH,
                calloutAnchors = emptyList()
            )
            assertTrue(markdown.contains("主控：静音"))
            assertTrue(markdown.contains("华拱"))

            val outFile = MarkdownReportExporter.exportToFile(
                exportDir = tmpDir,
                artifactId = store.state.activeArtifactId,
                markdown = markdown
            )
            assertTrue(outFile.exists())
            assertTrue(outFile.readText(Charsets.UTF_8).contains("华拱"))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun spatialAudioWavAssetsExistInRawAndAssetsAsValidMonoPcm() {
        val requiredFiles = SoundAnchorId.entries.map { "${it.rawAudioName}.wav" } + "hinoki_snap.wav"
        val moduleRoots = listOf(
            File("app"),
            File("code/inkdesk-spatial/app"),
            File(".")
        ).firstOrNull { File(it, "src/main/res/raw").isDirectory }
            ?: error("Cannot locate app/src/main/res/raw from ${File(".").absolutePath}")

        val rawDir = File(moduleRoots, "src/main/res/raw")
        val assetAudioDir = File(moduleRoots, "src/main/assets/audio")
        assertTrue("res/raw directory must exist", rawDir.isDirectory)
        assertTrue("assets/audio directory must exist", assetAudioDir.isDirectory)

        for (fileName in requiredFiles) {
            listOf(File(rawDir, fileName), File(assetAudioDir, fileName)).forEach { wav ->
                assertTrue("Missing WAV file: ${wav.path}", wav.isFile && wav.length() > 15_000L)
                val header = ByteBuffer.wrap(wav.readBytes().copyOfRange(0, 44)).order(ByteOrder.LITTLE_ENDIAN)
                val riff = ByteArray(4).also { header.get(it) }.toString(Charsets.US_ASCII)
                header.int // file size
                val wave = ByteArray(4).also { header.get(it) }.toString(Charsets.US_ASCII)
                val fmt = ByteArray(4).also { header.get(it) }.toString(Charsets.US_ASCII)
                header.int // subchunk1 size
                val audioFormat = header.short.toInt()
                val channels = header.short.toInt()
                val sampleRate = header.int

                assertEquals("RIFF", riff)
                assertEquals("WAVE", wave)
                assertEquals("fmt ", fmt)
                assertEquals("PCM format required", 1, audioFormat)
                assertEquals("Mono audio required for PICO ObjectAudioComponent", 1, channels)
                assertEquals(22050, sampleRate)
            }
        }
    }
}
