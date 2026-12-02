package com.elidot.inkdesk.spatial

import com.elidot.inkdesk.domain.CalloutPinTone
import com.elidot.inkdesk.domain.CameraFocusTarget
import com.elidot.inkdesk.domain.SpatialCalloutAnchor
import com.elidot.inkdesk.domain.StudioLightingPreset
import com.elidot.inkdesk.model.Vec3
import java.io.File

data class PersistedWorkspaceState(
    val customAnchors: List<SpatialCalloutAnchor> = emptyList(),
    val lightingPreset: StudioLightingPreset = StudioLightingPreset.KYOTO_MORNING,
    val spatialAudioMasterEnabled: Boolean = true
)

/**
 * Zero-dependency RFC-8259 JSON codec for custom 3D spatial anchors and workspace preferences.
 * Compiles under pure JDK 17 (no Android org.json dependency required for domain testing).
 */
object AnchorPersistenceCodec {

    fun encode(snapshot: PersistedWorkspaceState): String {
        val sb = StringBuilder(512)
        sb.append("{\n")
        sb.append("  \"schemaVersion\": 1,\n")
        sb.append("  \"lightingPreset\": \"").append(escape(snapshot.lightingPreset.name)).append("\",\n")
        sb.append("  \"spatialAudioMasterEnabled\": ").append(snapshot.spatialAudioMasterEnabled).append(",\n")
        sb.append("  \"customAnchors\": [")
        if (snapshot.customAnchors.isNotEmpty()) {
            sb.append('\n')
            snapshot.customAnchors.forEachIndexed { idx, anchor ->
                sb.append("    {\n")
                sb.append("      \"id\": \"").append(escape(anchor.id)).append("\",\n")
                sb.append("      \"artifactId\": \"").append(escape(anchor.artifactId)).append("\",\n")
                sb.append("      \"partId\": \"").append(escape(anchor.partId)).append("\",\n")
                sb.append("      \"titleZh\": \"").append(escape(anchor.titleZh)).append("\",\n")
                sb.append("      \"craftCategoryZh\": \"").append(escape(anchor.craftCategoryZh)).append("\",\n")
                sb.append("      \"eraOrPeriodZh\": \"").append(escape(anchor.eraOrPeriodZh)).append("\",\n")
                sb.append("      \"mechanicsSummaryZh\": \"").append(escape(anchor.mechanicsSummaryZh)).append("\",\n")
                sb.append("      \"craftDetailZh\": \"").append(escape(anchor.craftDetailZh)).append("\",\n")
                sb.append("      \"tone\": \"").append(anchor.tone.name).append("\",\n")
                sb.append("      \"createdAtIso\": \"").append(escape(anchor.createdAtIso)).append("\",\n")
                sb.append("      \"localOffset\": [${anchor.localOffset.x}, ${anchor.localOffset.y}, ${anchor.localOffset.z}],\n")
                sb.append("      \"cameraFocus\": [${anchor.cameraFocus.yawRad}, ${anchor.cameraFocus.pitchRad}, ${anchor.cameraFocus.zoom}]\n")
                sb.append("    }")
                if (idx < snapshot.customAnchors.lastIndex) sb.append(',')
                sb.append('\n')
            }
            sb.append("  ")
        }
        sb.append("]\n")
        sb.append('}')
        return sb.toString()
    }

    fun decode(json: String): PersistedWorkspaceState {
        if (json.isBlank()) return PersistedWorkspaceState()
        val parsed = runCatching { JsonReader(json).readObject() }.getOrNull()
            ?: return PersistedWorkspaceState()

        val presetName = parsed["lightingPreset"] as? String
        val preset = StudioLightingPreset.entries.firstOrNull { it.name == presetName }
            ?: StudioLightingPreset.KYOTO_MORNING
        val audioMaster = (parsed["spatialAudioMasterEnabled"] as? Boolean) ?: true
        val rawAnchors = (parsed["customAnchors"] as? List<*>) ?: emptyList<Any?>()
        val anchors = rawAnchors.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            decodeAnchor(map)
        }
        return PersistedWorkspaceState(
            customAnchors = anchors,
            lightingPreset = preset,
            spatialAudioMasterEnabled = audioMaster
        )
    }

    private fun decodeAnchor(map: Map<*, *>): SpatialCalloutAnchor? {
        val id = (map["id"] as? String)?.trim().orEmpty()
        val artifactId = (map["artifactId"] as? String)?.trim().orEmpty()
        val partId = (map["partId"] as? String)?.trim().orEmpty()
        val titleZh = (map["titleZh"] as? String)?.trim().orEmpty()
        val detailZh = (map["craftDetailZh"] as? String)?.trim().orEmpty()
        if (id.isEmpty() || artifactId.isEmpty() || partId.isEmpty() || titleZh.isEmpty() || detailZh.isEmpty()) {
            return null
        }
        val offsetNums = (map["localOffset"] as? List<*>)?.mapNotNull { (it as? Number)?.toFloat() }.orEmpty()
        val focusNums = (map["cameraFocus"] as? List<*>)?.mapNotNull { (it as? Number)?.toFloat() }.orEmpty()
        val toneName = map["tone"] as? String
        val tone = CalloutPinTone.entries.firstOrNull { it.name == toneName } ?: CalloutPinTone.CINNABAR
        return SpatialCalloutAnchor(
            id = id,
            artifactId = artifactId,
            partId = partId,
            localOffset = if (offsetNums.size >= 3) Vec3(offsetNums[0], offsetNums[1], offsetNums[2]) else Vec3.ZERO,
            titleZh = titleZh,
            craftCategoryZh = (map["craftCategoryZh"] as? String)?.takeIf { it.isNotBlank() } ?: "自定义空间钉",
            eraOrPeriodZh = (map["eraOrPeriodZh"] as? String)?.takeIf { it.isNotBlank() } ?: "现场研学批注",
            mechanicsSummaryZh = (map["mechanicsSummaryZh"] as? String)?.takeIf { it.isNotBlank() } ?: detailZh.take(48),
            craftDetailZh = detailZh,
            tone = tone,
            cameraFocus = if (focusNums.size >= 3) {
                CameraFocusTarget(focusNums[0], focusNums[1], focusNums[2])
            } else {
                CameraFocusTarget(0.55f, 0.22f, 3.4f)
            },
            isCustom = true,
            createdAtIso = (map["createdAtIso"] as? String)?.takeIf { it.isNotBlank() } ?: "2026-12-01T12:00:00+08:00"
        )
    }

    private fun escape(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private class JsonReader(private val src: String) {
        private var pos = 0

        fun readObject(): Map<String, Any?> {
            skipWs()
            expect('{')
            val out = linkedMapOf<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return out
            }
            while (pos < src.length) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                val value = readValue()
                out[key] = value
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return out
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON object")
        }

        private fun readArray(): List<Any?> {
            expect('[')
            val list = mutableListOf<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(readValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON array")
        }

        private fun readValue(): Any? {
            skipWs()
            return when (val ch = peek()) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> {
                    if (!src.startsWith("true", pos)) throw IllegalArgumentException("Bad literal at $pos")
                    pos += 4
                    true
                }
                'f' -> {
                    if (!src.startsWith("false", pos)) throw IllegalArgumentException("Bad literal at $pos")
                    pos += 5
                    false
                }
                'n' -> {
                    if (!src.startsWith("null", pos)) throw IllegalArgumentException("Bad literal at $pos")
                    pos += 4
                    null
                }
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected char '$ch' at $pos")
            }
        }

        private fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Dangling escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun readNumber(): Double {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')) {
                if ((src[pos] == '+' || src[pos] == '-') && src[pos - 1] != 'e' && src[pos - 1] != 'E') break
                pos++
            }
            return src.substring(start, pos).toDouble()
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun expect(expected: Char) {
            if (pos >= src.length || src[pos] != expected) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos++
        }
    }
}

class FileAnchorPersistenceStore(private val file: File) {

    fun load(): PersistedWorkspaceState {
        if (!file.exists() || !file.isFile) return PersistedWorkspaceState()
        return runCatching {
            AnchorPersistenceCodec.decode(file.readText(Charsets.UTF_8))
        }.getOrElse { PersistedWorkspaceState() }
    }

    fun save(snapshot: PersistedWorkspaceState): Result<File> = runCatching {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File(parent ?: file.absoluteFile.parentFile, "${file.name}.tmp")
        tmp.writeText(AnchorPersistenceCodec.encode(snapshot), Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        file
    }
}

object MarkdownReportExporter {

    fun exportToFile(
        exportDir: File,
        artifactId: String,
        markdown: String,
        fileName: String = "inkdesk_report_${artifactId.replace(Regex("[^a-zA-Z0-9_]"), "_")}.md"
    ): File {
        if (!exportDir.exists()) exportDir.mkdirs()
        val target = File(exportDir, fileName)
        target.writeText(markdown, Charsets.UTF_8)
        return target
    }
}
