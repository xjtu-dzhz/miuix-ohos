"""Build only the CPF 1.12 overlays. Never modify the upstream checkout."""
import hashlib
import json
from pathlib import Path
import re
import sys
from zipfile import ZipFile

import glass_patch
import nav_patch

HARMONY = Path(__file__).resolve().parents[1]
ROOT = HARMONY.parent
KOLOR_SHA = "ab1118cf96022aa0f4d4b8be5a3708df04712a1e9a01b15f824ddb9ae753b180"
STATE = "import androidx.compose.runtime.computedStateOf"
CAPTURE = "import androidx.compose.animation.CapturedAnimatedVisibility"


def once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"Expected exactly one occurrence of {old!r}")
    return text.replace(old, new)


def transform(path, text):
    original = text
    text = nav_patch.transform(path, text, once)
    text = glass_patch.transform(path, text, once)
    # CPF compiles metadata with the native frontend. No JVM ABI is produced.
    text = re.sub(r"(?m)^(?:import kotlin\.jvm\.JvmInline|[ \t]*@(?:kotlin\.jvm\.)?JvmInline)\n", "", text)
    if path.endswith("/GroupedCardItems.kt"):
        text = once(text, "content = segment,", "content = { segment() },")
    if path.endswith("/TextFieldSection.kt"):
        text = once(text, "import androidx.compose.foundation.text.input.maxLengthReject",
                    "import androidx.compose.foundation.text.input.maxLength as maxLengthReject")
    if "import kotlin.math.TAU\n" in text:
        text = once(text, "import kotlin.math.TAU\n", "")
        text = re.sub(r"\bTAU\b", "(2.0 * kotlin.math.PI)", text)
    if STATE in text:
        text = once(text, STATE, "import androidx.compose.runtime.derivedStateOf as computedStateOf")
    if CAPTURE in text:
        text = once(text, CAPTURE, "import androidx.compose.animation.AnimatedVisibility as CapturedAnimatedVisibility")
    if path.endswith(("/BottomSheetContentLayout.kt", "/DialogContentLayout.kt", "/MiuixPopupUtils.kt")):
        text = once(text, "import androidx.compose.ui.platform.LocalWindowInfo",
                    "import top.yukonga.miuix.kmp.utils.currentWindowBounds")
        text = text.replace("val windowInfo = LocalWindowInfo.current", "val windowInfo = currentWindowBounds()")
        text = text.replace("windowInfo.containerDpSize", "windowInfo")
        if "LocalWindowInfo" in text or "containerDpSize" in text:
            raise ValueError(f"Review window measurements in {path}")
    if path.endswith("/utils/Utils.kt"):
        text = once(text, "    Js,\n}", "    Js,\n    HarmonyOS,\n}")
    if path.endswith("/Utils.skiko.kt"):
        text = once(text, "actual fun getRoundedCorner(): Dp = 0.dp",
                    "actual fun getRoundedCorner(): Dp = with(androidx.compose.ui.platform.LocalDensity.current) "
                    "{ LocalSystemCornerRadiusPx.current.coerceAtLeast(0f).toDp() }")
    if path.endswith("/BackdropEffectScope.kt"):
        text = once(text, "    var runtimeShaderCache: RuntimeShaderCache = DefaultRuntimeShaderCache()",
                    "    var movingBackdrop = false\n    var runtimeShaderCache: RuntimeShaderCache = DefaultRuntimeShaderCache()")
    if path.endswith("/BackdropEffects.kt"):
        text = once(text, "    val blurScale = quantizedLevelScale(sigma * sigma)",
                    """    val stationaryScale = quantizedLevelScale(sigma * sigma)
    val blurScale = if (scope.movingBackdrop && !scope.progressiveRampActive &&
        scope.renderEffect == null && radiusX == radiusY
    ) {
        motionBlurScale(stationaryScale)
    } else {
        stationaryScale
    }""")
    if path.endswith("/DrawBackdropModifier.kt"):
        text = once(text, "            val cache = currentValueOf(LocalRuntimeShaderCache)",
                    """            effectScope.movingBackdrop = currentValueOf(LocalBackdropMotion)
            val cache = currentValueOf(LocalRuntimeShaderCache)""")
        text = once(text, "private var lastPositionInWindow: Offset = Offset.Unspecified",
                    "private val backdropPosition = HarmonyBackdropPosition()")
        text = once(text, """            layoutCoordinates = coordinates
            if (backdrop.isCoordinatesDependent) {
                val pos = coordinates.positionInWindow()
                if (pos != lastPositionInWindow) {
                    lastPositionInWindow = pos
                    if (enabled) {
                        requestDraw()
                    }
                }
            } else {
                lastPositionInWindow = Offset.Unspecified""",
                    """            if (layoutCoordinates !== coordinates) backdropPosition.clear()
            layoutCoordinates = coordinates
            if (enabled && backdrop.isCoordinatesDependent) {
                // Match LayerBackdrop.drawBackdrop's sample origin. A shared translation
                // of the source and consumer does not change the recorded sampling commands.
                var source = if (layerBlock == null && onDrawBackdrop === DefaultOnDrawBackdrop) {
                    (backdrop as? LayerBackdrop)?.backdropCoordinates
                } else {
                    null
                }
                val relative = try {
                    source?.localPositionOf(coordinates)
                } catch (_: Exception) {
                    // Separate coordinate trees can reject localPositionOf.
                    source = null
                    null
                }
                val pos = relative ?: coordinates.positionInWindow()
                val extent = source?.size ?: IntSize.Zero
                if (!pos.isSpecified || !pos.x.isFinite() || !pos.y.isFinite()) {
                    backdropPosition.clear()
                    requestDraw()
                } else if (backdropPosition.update(source, pos.x, pos.y, extent.width, extent.height)) {
                    requestDraw()
                }
            } else {
                backdropPosition.clear()""")
        text = once(text, "lastPositionInWindow = Offset.Unspecified", "backdropPosition.clear()")
        # drawFullResolutionTiles releases its tiles on every surface size change. Reuse the
        # immutable output rect with its tile, keeping clip rejection and the filter halo intact.
        text = once(text, "private class EffectTile(val layer: GraphicsLayer)",
                    "private class EffectTile(val layer: GraphicsLayer, val bounds: Rect)")
        text = once(text, "val bounds = Rect(left.toFloat(), top.toFloat(), right, bottom)",
                    """val key = IntOffset(left, top)
                val cached = effectTiles[key]
                val bounds = cached?.bounds ?: Rect(left.toFloat(), top.toFloat(), right, bottom)""")
        text = once(text, "val tile = effectTiles.getOrPut(IntOffset(left, top)) { EffectTile(graphicsContext.createGraphicsLayer()) }",
                    "val tile = cached ?: EffectTile(graphicsContext.createGraphicsLayer(), bounds).also { effectTiles[key] = it }")
    if path.endswith("/RenderEffectCompat.skiko.kt"):
        text = once(text, "import androidx.compose.ui.graphics.skiaCanvas\n", "")
        text = once(text, """    val clip = skiaCanvas.localClipBounds
    return clip.isEmpty || bounds.right <= clip.left || bounds.bottom <= clip.top || bounds.left >= clip.right || bounds.top >= clip.bottom""",
                    "    // Skiko 0.150.1 performs the remaining clip in Skia.\n    return bounds.isEmpty")
    if text == original:
        raise ValueError(f"Unnecessary patch for {path}")
    return text


def write(root, path, text):
    target = root / path
    target.parent.mkdir(exist_ok=True, parents=True)
    target.write_text(text, encoding="utf-8", newline="\n")


def sources(out, root=ROOT, manifest=HARMONY / "patches.json"):
    catalog = (root / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    for key, value in (("kotlin", "2.5.0"), ("jetbrains-compose-multiplatform", "1.13.0"),
                       ("materialKolor-utilities", "6.1.0")):
        if f'{key} = "{value}"' not in catalog.splitlines():
            raise ValueError(f"Review compatibility with new {key}")
    locks = json.loads(manifest.read_text(encoding="utf-8"))
    for path, digest in locks.items():
        text = (root / path).read_text(encoding="utf-8")
        if hashlib.sha256(text.encode()).hexdigest() != digest:
            raise ValueError(f"Upstream source changed, review HarmonyOS patch for {path}")
        write(out, path, transform(path, text))
    for path in out.rglob("*.kt"):
        if path.relative_to(out).as_posix() not in locks:
            path.unlink()


def kolor(out, jar):
    if hashlib.sha256(jar.read_bytes()).hexdigest() != KOLOR_SHA:
        raise ValueError("Unexpected material-color-utilities 6.1.0 source JAR")
    converted = set()
    with ZipFile(jar) as archive:
        for path in archive.namelist():
            if path.startswith("META-INF/LICENSE-"):
                write(out, path, archive.read(path).decode())
                continue
            if not (path.startswith("commonMain/") and path.endswith(".kt")):
                continue
            name = Path(path).stem
            text = archive.read(path).decode()
            text = re.sub(r"(?m)^(?:import kotlin\.jvm\.|[ \t]*@)Jvm(?:Static|Overloads)\n", "", text)
            if "\n@Poko\n" in text:
                converted.add(name)
                modifier = "@ConsistentCopyVisibility " if name in {"Cam16", "ViewingConditions"} else ""
                text = once(text, "import dev.drewhamilton.poko.Poko\n", "")
                text = once(text, "\n@Poko\n", "\n" + modifier + "data ")
                if name == "DynamicColor":
                    start = text.index("  internal fun copy(")
                    end = text.index("\n  )\n", start) + 4
                    text = text[:start] + text[end:]
                if name == "ViewingConditions":
                    text = once(text, "@Poko.ReadArrayContent internal val rgbD: DoubleArray",
                                "internal val rgbD: List<Double>")
                    text = once(text, ", nc, rgbD, fl,", ", nc, rgbD.toList(), fl,")
            if "Poko" in text:
                raise ValueError(path)
            write(out, path, text)
    if converted != {"Cam16", "ViewingConditions", "DynamicColor", "ToneDeltaPair", "CorePalettes"}:
        raise ValueError(f"Unexpected Poko classes {converted}")


if __name__ == "__main__":
    mode, output, *args = sys.argv[1:]
    {"sources": sources, "kolor": kolor}[mode](Path(output), *map(Path, args))
