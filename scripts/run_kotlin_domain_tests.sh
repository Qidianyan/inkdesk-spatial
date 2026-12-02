#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
JAVA_BIN="$JAVA_HOME/bin/java"
KOTLIN_CLI_DIR="${PICO_HOME:-/Volumes/Extra/pico-sdk}/kotlin-cli"

if [ ! -d "$KOTLIN_CLI_DIR" ]; then
  echo "ERROR: Kotlin CLI jars not found at $KOTLIN_CLI_DIR" >&2
  exit 1
fi

BUILD_DIR="${TMPDIR:-/tmp}/inkdesk-kotlin-domain-test-build-$$"
trap 'rm -rf "$BUILD_DIR"' EXIT
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/main" "$BUILD_DIR/test" "$BUILD_DIR/stubs" "$BUILD_DIR/ui"

echo "[1/4] Compiling Kotlin domain model & spatial engines..."
"$JAVA_BIN" -cp "$KOTLIN_CLI_DIR/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib \
  -jvm-target 17 \
  -classpath "$KOTLIN_CLI_DIR/kotlin-stdlib-2.1.20.jar:$KOTLIN_CLI_DIR/kotlinx-coroutines-core-jvm-1.9.0.jar" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/model/InkDeskModels.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/domain/MortiseAssemblyEngine.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/domain/SpatialAnchorEngine.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/spatial/SpatialPanelLayoutEngine.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/spatial/ExplodedModelController.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/spatial/SpatialAudioEngine.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/spatial/SpatialSessionStore.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/spatial/AnchorPersistenceCodec.kt" \
  -d "$BUILD_DIR/main"

echo "[2/4] Compiling JUnit 4 spatial test suite..."
"$JAVA_BIN" -cp "$KOTLIN_CLI_DIR/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib \
  -jvm-target 17 \
  -classpath "$BUILD_DIR/main:$KOTLIN_CLI_DIR/kotlin-stdlib-2.1.20.jar:$KOTLIN_CLI_DIR/junit-4.13.2.jar:$KOTLIN_CLI_DIR/hamcrest-core-1.3.jar" \
  "$ROOT_DIR/app/src/test/java/com/elidot/inkdesk/domain/MortiseAssemblyEngineTest.kt" \
  "$ROOT_DIR/app/src/test/java/com/elidot/inkdesk/domain/SpatialAnchorEngineTest.kt" \
  "$ROOT_DIR/app/src/test/java/com/elidot/inkdesk/spatial/SpatialPanelLayoutEngineTest.kt" \
  "$ROOT_DIR/app/src/test/java/com/elidot/inkdesk/spatial/ExplodedModelControllerTest.kt" \
  "$ROOT_DIR/app/src/test/java/com/elidot/inkdesk/spatial/SpatialAudioEngineTest.kt" \
  "$ROOT_DIR/app/src/test/java/com/elidot/inkdesk/spatial/SpatialSessionStoreTest.kt" \
  "$ROOT_DIR/app/src/test/java/com/elidot/inkdesk/spatial/AnchorPersistenceAndAudioAssetTest.kt" \
  -d "$BUILD_DIR/test"

echo "[3/4] Executing JUnit 4 tests on JDK 17..."
"$JAVA_BIN" -cp "$BUILD_DIR/main:$BUILD_DIR/test:$KOTLIN_CLI_DIR/kotlin-stdlib-2.1.20.jar:$KOTLIN_CLI_DIR/junit-4.13.2.jar:$KOTLIN_CLI_DIR/hamcrest-core-1.3.jar" \
  org.junit.runner.JUnitCore \
  com.elidot.inkdesk.domain.MortiseAssemblyEngineTest \
  com.elidot.inkdesk.domain.SpatialAnchorEngineTest \
  com.elidot.inkdesk.spatial.SpatialPanelLayoutEngineTest \
  com.elidot.inkdesk.spatial.ExplodedModelControllerTest \
  com.elidot.inkdesk.spatial.SpatialAudioEngineTest \
  com.elidot.inkdesk.spatial.SpatialSessionStoreTest \
  com.elidot.inkdesk.spatial.AnchorPersistenceAndAudioAssetTest

echo "[4/4] Compiling ui/*.kt and app/*.kt against strict PICO Spatial SDK 6.2.8 stubs..."
python3 - "$BUILD_DIR/stubs" <<'PY'
import sys
from pathlib import Path

stubs_dir = Path(sys.argv[1])
files = {
    "android_annotation.kt": """
package android.annotation
annotation class SuppressLint(vararg val value: String)
""",
    "android_app.kt": """
package android.app
open class Application {
    open fun onCreate() {}
}
""",
    "android_content_res.kt": """
package android.content.res
class Resources {
    fun getIdentifier(name: String, defType: String, defPackage: String): Int = 0
    fun openRawResource(id: Int): java.io.InputStream = java.io.ByteArrayInputStream(ByteArray(0))
}
""",
    "android_content.kt": """
package android.content
import android.content.res.Resources
import java.io.File

open class Context {
    open val filesDir: File = File(".")
    open val cacheDir: File = File(".")
    open val packageName: String = ""
    open val resources: Resources = Resources()
    open fun getExternalFilesDir(type: String?): File? = null
    open fun startActivity(intent: Intent) {}
}

class Intent(action: String = "") {
    var type: String? = null
    fun putExtra(name: String, value: String?): Intent = this
    fun addFlags(flags: Int): Intent = this
    companion object {
        const val ACTION_SEND = "android.intent.action.SEND"
        const val EXTRA_SUBJECT = "android.intent.extra.SUBJECT"
        const val EXTRA_TEXT = "android.intent.extra.TEXT"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
        fun createChooser(target: Intent, title: CharSequence?): Intent = target
    }
}
""",
    "androidx_compose_runtime.kt": """
package androidx.compose.runtime
import kotlin.reflect.KProperty

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.TYPE, AnnotationTarget.TYPE_PARAMETER, AnnotationTarget.PROPERTY_GETTER)
annotation class Composable

interface State<out T> {
    val value: T
}

interface MutableState<T> : State<T> {
    override var value: T
}

private class MutableStateImpl<T>(override var value: T) : MutableState<T>

operator fun <T> State<T>.getValue(thisObj: Any?, property: KProperty<*>): T = value
operator fun <T> MutableState<T>.setValue(thisObj: Any?, property: KProperty<*>, value: T) {
    this.value = value
}

fun <T> mutableStateOf(value: T): MutableState<T> = MutableStateImpl(value)
fun <T> remember(calculation: () -> T): T = calculation()

class DisposableEffectScope {
    inline fun onDispose(crossinline onDisposeEffect: () -> Unit): DisposableEffectResult = DisposableEffectResult
}
object DisposableEffectResult

fun DisposableEffect(key1: Any?, effect: DisposableEffectScope.() -> DisposableEffectResult) {}
fun LaunchedEffect(key1: Any?, block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {}
fun LaunchedEffect(key1: Any?, key2: Any?, block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {}
""",
    "androidx_compose_runtime_saveable.kt": """
package androidx.compose.runtime.saveable
fun <T> rememberSaveable(init: () -> T): T = init()
""",
    "androidx_compose_ui.kt": """
package androidx.compose.ui
interface Modifier {
    fun then(other: Modifier): Modifier = this
    companion object : Modifier
}

interface Alignment {
    interface Horizontal
    interface Vertical
    companion object {
        val TopStart: Alignment = object : Alignment {}
        val BottomCenter: Alignment = object : Alignment {}
        val Center: Alignment = object : Alignment {}
        val CenterVertically: Vertical = object : Vertical {}
    }
}
""",
    "androidx_compose_ui_unit.kt": """
package androidx.compose.ui.unit
@JvmInline
value class Dp(val value: Float) {
    companion object {
        val Unspecified = Dp(Float.NaN)
    }
}
val Int.dp: Dp get() = Dp(this.toFloat())
val Float.dp: Dp get() = Dp(this)
""",
    "androidx_compose_ui_graphics.kt": """
package androidx.compose.ui.graphics
interface Shape
class Color(val value: Long)
""",
    "androidx_compose_ui_draw.kt": """
package androidx.compose.ui.draw
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
fun Modifier.alpha(alpha: Float): Modifier = this
fun Modifier.clip(shape: Shape): Modifier = this
""",
    "androidx_compose_ui_text_font.kt": """
package androidx.compose.ui.text.font
class FontWeight private constructor() {
    companion object {
        val SemiBold = FontWeight()
        val Bold = FontWeight()
    }
}
""",
    "androidx_compose_ui_geometry.kt": """
package androidx.compose.ui.geometry
data class Offset(val x: Float, val y: Float)
""",
    "androidx_compose_ui_input_pointer.kt": """
package androidx.compose.ui.input.pointer
import androidx.compose.ui.Modifier
class PointerInputChange {
    fun consume() {}
}
interface PointerInputScope
fun Modifier.pointerInput(key1: Any?, block: suspend PointerInputScope.() -> Unit): Modifier = this
""",
    "androidx_compose_foundation_gestures.kt": """
package androidx.compose.foundation.gestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
suspend fun PointerInputScope.detectDragGestures(
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit
) {}
""",
    "androidx_compose_ui_platform.kt": """
package androidx.compose.ui.platform
import android.content.Context
object LocalContext {
    val current: Context get() = Context()
}
""",
    "androidx_compose_foundation.kt": """
package androidx.compose.foundation
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
fun Modifier.background(color: Color): Modifier = this
fun Modifier.clickable(onClick: () -> Unit): Modifier = this
""",
    "androidx_compose_foundation_shape.kt": """
package androidx.compose.foundation.shape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
class RoundedCornerShape(size: Dp) : Shape
""",
    "androidx_compose_foundation_layout.kt": """
package androidx.compose.foundation.layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

object Arrangement {
    interface HorizontalOrVertical : Horizontal, Vertical
    interface Horizontal
    interface Vertical
    val SpaceBetween: HorizontalOrVertical = object : HorizontalOrVertical {}
    fun spacedBy(space: Dp): HorizontalOrVertical = object : HorizontalOrVertical {}
}

interface RowScope {
    fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier = this
}
interface ColumnScope {
    fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier = this
}
interface BoxScope {
    fun Modifier.align(alignment: Alignment): Modifier = this
}

fun Row(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.SpaceBetween,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: RowScope.() -> Unit
) {}

fun Column(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.SpaceBetween,
    horizontalAlignment: Alignment.Horizontal = object : Alignment.Horizontal {},
    content: ColumnScope.() -> Unit
) {}

fun Box(
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    content: BoxScope.() -> Unit
) {}

fun Spacer(modifier: Modifier) {}
fun Modifier.fillMaxSize(): Modifier = this
fun Modifier.fillMaxWidth(): Modifier = this
fun Modifier.height(height: Dp): Modifier = this
fun Modifier.padding(all: Dp): Modifier = this
fun Modifier.padding(horizontal: Dp = Dp(0f), vertical: Dp = Dp(0f)): Modifier = this
""",
    "androidx_compose_foundation_lazy.kt": """
package androidx.compose.foundation.lazy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
interface LazyListScope
inline fun <T> LazyListScope.items(
    items: List<T>,
    noinline key: ((item: T) -> Any)? = null,
    crossinline itemContent: (item: T) -> Unit
) {}
fun LazyColumn(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.SpaceBetween,
    content: LazyListScope.() -> Unit
) {}
fun LazyRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.SpaceBetween,
    content: LazyListScope.() -> Unit
) {}
""",
    "androidx_lifecycle_compose.kt": """
package androidx.lifecycle.compose
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.StateFlow
fun <T> StateFlow<T>.collectAsStateWithLifecycle(): State<T> = mutableStateOf(this.value)
""",
    "pico_core_math.kt": """
package com.pico.spatial.core.math
data class Vector3(val x: Float, val y: Float, val z: Float)
data class Color4(val r: Float, val g: Float, val b: Float, val a: Float = 1f)
class Quat
data class EulerAngles(val x: Float, val y: Float, val z: Float) {
    fun toQuat(): Quat = Quat()
}
""",
    "pico_core_ecs.kt": """
package com.pico.spatial.core.ecs
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3

interface Component

class ComponentSet {
    fun <T : Component> get(cls: Class<T>): T? = null
    operator fun <T : Component> get(cls: Class<T>, unused: Unit = Unit): T? = null
    fun <T : Component> has(cls: Class<T>): Boolean = false
    fun set(component: Component) {}
}

@Suppress("UNCHECKED_CAST")
operator fun <T : Component> ComponentSet.get(cls: Class<T>): T? = get(cls, Unit)

class TransformComponent : Component {
    fun setPosition(pos: Vector3) {}
    fun setQuaternion(rot: Quat) {}
    fun setScale(scale: Vector3) {}
}

class ModelComponent(val mesh: MeshResource, val material: Material) : Component
class DirectionalLightComponent(val color: Color4, val intensity: Float, val castsShadowEnabled: Boolean = false) : Component
class PointLightComponent(val color: Color4, val intensity: Float, val attenuationRadius: Float) : Component

enum class CollisionResponseMode { COLLIDER_FULL, TRIGGER_FULL, TRIGGER_LITE }
enum class CollisionFilter { COLLISION_FILTER_DEFAULT }
enum class CollisionInfoDetailLevel { BRIEF, FULL }

// Strictly enforces SDK 6.2.8 required parameters: collisionShape & physicsMaterial have NO defaults
class CollisionComponent(
    val collisionShape: List<ShapeResource>,
    val physicsMaterial: PhysicsMaterialResource,
    val collisionResponseMode: CollisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
    val collisionFilter: CollisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
    val collisionInfoDetailLevel: CollisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF
) : Component

class InteractableComponent : Component
class HoverEffectComponent : Component

enum class LoadType { FROM_ASSETS, FROM_STORAGE }

class Entity {
    var enabled: Boolean = true
    val components: ComponentSet = ComponentSet()
    fun setName(name: String) {}
    fun getName(): String = ""
    fun addChild(child: Entity) {}
    fun getChildren(): List<Entity> = emptyList()
    fun destroy() {}
    fun prepareAudio(resource: AudioResource): AudioPlayerController = AudioPlayerController()
    companion object {
        suspend fun loadSuspend(uri: String): Entity = Entity()
    }
}
""",
    "pico_core_ecs_audio.kt": """
package com.pico.spatial.core.ecs.audio
class AudioPlayerController {
    fun stop() {}
    fun setVolume(volume: Float) {}
    fun setLoop(loop: Boolean) {}
    fun play() {}
    fun close() {}
}
""",
    "pico_core_ecs_resource.kt": """
package com.pico.spatial.core.ecs.resource
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

enum class PolygonFillMode { SOLID, LINE }

open class Material
class UnlitMaterial : Material() {
    fun setBaseColor(color: Color4) {}
    fun setPolygonFillMode(mode: PolygonFillMode) {}
    fun close() {}
    companion object {
        fun create(): UnlitMaterial = UnlitMaterial()
    }
}

class MeshResource {
    fun close() {}
    companion object {
        fun createSphere(radius: Float): MeshResource = MeshResource()
        fun createBox(size: Vector3, cornerRadius: Float = 0f): MeshResource = MeshResource()
    }
}

class ShapeResource {
    companion object {
        fun createBox(size: Vector3): ShapeResource = ShapeResource()
        fun createSphere(radius: Float): ShapeResource = ShapeResource()
        fun createCapsule(height: Float, radius: Float): ShapeResource = ShapeResource()
    }
}

class PhysicsMaterialResource(
    val staticFriction: Float = 0.6f,
    val dynamicFriction: Float = 0.6f,
    val restitution: Float = 0f
)

class AudioResource {
    fun close() {}
    companion object {
        fun load(name: String, path: String, loadType: LoadType): AudioResource = AudioResource()
    }
}
""",
    "pico_ui_geometry.kt": """
package com.pico.spatial.ui.geometry
data class Offset3D(val x: Float, val y: Float, val z: Float) {
    companion object {
        val Zero = Offset3D(0f, 0f, 0f)
    }
}
""",
    "pico_ui_gesture.kt": """
package com.pico.spatial.ui.foundation.gesture
import android.content.Context
import androidx.compose.ui.input.pointer.PointerInputScope
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.ui.geometry.Offset3D

class TargetEntity private constructor() {
    companion object {
        fun any(): TargetEntity = TargetEntity()
        fun any(predicate: (Entity) -> Boolean): TargetEntity = TargetEntity()
        fun hit(entity: Entity): TargetEntity = TargetEntity()
    }
}

class SpatialTapValue(
    val position: Offset3D = Offset3D.Zero,
    val targetEntity: Entity? = null,
    val interactionKind: Any? = null
)

class SpatialDragValue(
    val dragAmount: Offset3D = Offset3D.Zero
)

suspend fun PointerInputScope.detectSpatialTapGesture(
    context: Context,
    targetedToEntity: TargetEntity = TargetEntity.any(),
    onTap: (SpatialTapValue) -> Unit
) {}

suspend fun PointerInputScope.detectSpatialDragGesture(
    context: Context,
    targetedToEntity: TargetEntity = TargetEntity.any(),
    onDrag: (SpatialDragValue) -> Unit
) {}
""",
    "pico_ui_content.kt": """
package com.pico.spatial.ui.foundation.content
import androidx.compose.ui.Modifier
import com.pico.spatial.core.ecs.Entity

class SpatialViewContent {
    fun addEntity(entity: Entity) {}
}

fun SpatialView(
    modifier: Modifier = Modifier,
    update: (SpatialViewContent, Any?) -> Unit = { _, _ -> },
    initial: (SpatialViewContent, Any?) -> Unit = { _, _ -> }
) {}
""",
    "pico_ui_hover.kt": """
package com.pico.spatial.ui.foundation.hover
import androidx.compose.ui.Modifier
fun Modifier.spatialHoverEffect(): Modifier = this
""",
    "pico_ui_platform_resize.kt": """
package com.pico.spatial.ui.platform.resize
enum class ContainerResizeType { Automatic, ContentMinSize, ContentSize }
""",
    "pico_ui_platform_containers.kt": """
package com.pico.spatial.ui.platform.containers
class SpatialNavigator {
    fun openWindowContainer(id: String, tag: String? = null) {}
    fun closeWindowContainer(id: String, tag: String? = null) {}
}
object LocalSpatialNavigator {
    val current: SpatialNavigator get() = SpatialNavigator()
}
""",
    "pico_ui_platform_stub.kt": """
package com.pico.spatial.ui.platform.stub
open class SpatialLaunchActivity
""",
    "pico_ui_dsl.kt": """
package com.pico.spatial.ui.foundation.dsl
import android.app.Application
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.pico.spatial.ui.platform.resize.ContainerResizeType

enum class Form { Planar, Volumetric }
data class WindowContainerSize(val width: Dp, val height: Dp)

class SpatialWindowScope {
    fun Modifier.windowConstraints(
        minWidth: Dp = Dp.Unspecified,
        minHeight: Dp = Dp.Unspecified,
        width: Dp = Dp.Unspecified,
        height: Dp = Dp.Unspecified
    ): Modifier = this
}

class SpatialAppScope

fun SpatialAppScope.DefaultWindowContainer(content: SpatialWindowScope.() -> Unit) {}
fun SpatialAppScope.WindowContainer(
    id: String,
    form: Form,
    defaultSize: WindowContainerSize,
    resizeType: ContainerResizeType,
    enableMaterialBackground: Boolean = true,
    content: SpatialWindowScope.() -> Unit
) {}

fun Application.launch(app: (SpatialAppScope) -> Unit) {}
""",
    "pico_ui_design.kt": """
package com.pico.spatial.ui.design
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

data class TextStyleStub(val dummy: Int = 0)
object PicoTypography {
    val bodySmall = TextStyleStub()
    val labelMedium = TextStyleStub()
    val titleSmall = TextStyleStub()
    val titleMedium = TextStyleStub()
}
object PicoColorScheme {
    val fillTertiary = Color(0L)
    val fillSecondary = Color(0L)
    val labelPrimary = Color(0L)
    val labelSecondary = Color(0L)
    val labelTertiary = Color(0L)
    val dividerLine = Color(0L)
    val interaction = Color(0L)
    val alert = Color(0L)
    val passable = Color(0L)
    val labelPrimaryLight = Color(0L)
    val error = Color(0L)
}
object PicoTheme {
    val typography = PicoTypography
    val colorScheme = PicoColorScheme
}
object LocalDisableAlpha {
    val current: Float = 0.38f
}
@Suppress("NOTHING_TO_INLINE")
inline fun PicoTheme(content: () -> Unit) { content() }

class ButtonColors
object ButtonDefaults {
    fun buttonColors(
        containerColor: Color = Color(0L),
        contentColor: Color = Color(0L)
    ): ButtonColors = ButtonColors()
}

fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: () -> Unit
) {}

fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyleStub = PicoTypography.bodySmall,
    fontWeight: Any? = null,
    color: Color = Color(0L)
) {}

fun TitleBar(
    modifier: Modifier = Modifier,
    title: () -> Unit
) {}

fun ToggleableChip(
    isToggleOn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: () -> Unit
) {}

fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f
) {}

fun Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {}

fun HorizontalDivider(modifier: Modifier = Modifier) {}

fun TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: () -> Unit = {}
) {}
""",
    "pico_ui_design_windows.kt": """
package com.pico.spatial.ui.design.windows
fun AlertDialog(
    onDismissRequest: () -> Unit,
    title: () -> Unit,
    content: () -> Unit,
    buttons: () -> Unit
) {}
"""
}

for name, content in files.items():
    (stubs_dir / name).write_text(content.lstrip(), encoding="utf-8")
PY

"$JAVA_BIN" -cp "$KOTLIN_CLI_DIR/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib \
  -jvm-target 17 \
  -classpath "$BUILD_DIR/main:$KOTLIN_CLI_DIR/kotlin-stdlib-2.1.20.jar:$KOTLIN_CLI_DIR/kotlinx-coroutines-core-jvm-1.9.0.jar" \
  "$BUILD_DIR/stubs"/*.kt \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/ui/InkDeskTheme.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/ui/PicoSpatialAudioBridge.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/ui/InkDeskViewModel.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/ui/StagePanel.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/ui/AudioFocusDockPanel.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/ui/NotesInspectorPanel.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/app/InkDeskMain.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/app/InkDeskSpatialApplication.kt" \
  "$ROOT_DIR/app/src/main/java/com/elidot/inkdesk/app/LaunchActivity.kt" \
  -d "$BUILD_DIR/ui"
echo "UI & App SDK Stub compilation OK (0 errors)"
