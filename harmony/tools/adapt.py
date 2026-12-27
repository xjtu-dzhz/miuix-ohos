"""Build only the CPF 1.12 overlays. Never modify the upstream checkout."""
import hashlib
import json
from pathlib import Path
import re
import sys
from zipfile import ZipFile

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
