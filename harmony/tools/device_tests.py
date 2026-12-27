"""Install and check only the instrumented gallery on one explicitly selected emulator."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import time
from uuid import uuid4

from hap import ROOT, TARGETS, verify

BUNDLE = "io.github.jimmywang0417.miuix.tests"
SUMMARY = re.compile(r"MiuixNativeTests status=(-?\d+) tests=(\d+) ignored=(\d+) suites=(\d+)")


def check(log, fusion=False):
    match = SUMMARY.search(log)
    if not match:
        raise ValueError("No Kotlin/Native test summary from the instrumented process")
    status, count, ignored, suites = map(int, match.groups())
    minimum_tests, minimum_suites = (187, 28) if fusion else (186, 27)
    if status or ignored or count < minimum_tests or suites < minimum_suites or f"[  PASSED  ] {count} tests." not in log:
        raise ValueError(match.group())
    if "HarmonyGlassShaderTest.verifiesGlassProgramsOrUnsupportedBackend" not in log:
        raise ValueError("OHOS glass shader test is missing")
    if fusion != ("FusionShaderTest.rejectsShadersBeforeEnteringSkiko" in log):
        raise ValueError("Test HAP renderer does not match the selected backend")
    if "HarmonyBackDispatcherTest.rootFallsThroughAndReentrantDispatchDoesNotPopTwice" not in log:
        raise ValueError("OHOS back dispatcher test is missing")
    if "HarmonyBackDispatcherTest.disposalCancelsOnlyTheActiveGestureAndRejectsLateInput" not in log:
        raise ValueError("OHOS back dispatcher disposal test is missing")
    if "WindowMetricsTest.handlesUnmeasuredAndResizedSurfaces" not in log:
        raise ValueError("OHOS window bounds test is missing")
    if "HarmonyGravitySourceTest.sharesOneSubscriptionAndClearsStaleSamples" not in log:
        raise ValueError("OHOS gravity subscription test is missing")
    return match.group()


def gallery_ready(layout):
    """Check the actual Compose text after ArkTS, N-API and Kotlin have exchanged metrics."""
    nodes = [layout]
    title = metrics = False
    while nodes:
        node = nodes.pop()
        nodes.extend(node.get("children", []))
        attrs = node.get("attributes", {})
        if attrs.get("visible") not in (True, "true"):
            continue
        text = attrs.get("text", "")
        if text == "Miuix  /  HarmonyOS":
            title = True
        if re.fullmatch(r"\w+ · [1-9]\d* × [1-9]\d* px · (Focused|Inactive)", text):
            metrics = True
    return title and metrics


def check_gallery(hdc, pid):
    # Only inspect the instrumented app. Never fall back to a global layout dump.
    for _ in range(5):
        if hdc("shell", f"pidof {BUNDLE}").strip() != pid:
            raise ValueError("Test gallery exited or restarted after running the suites")
        path = f"/data/local/tmp/miuix-{uuid4().hex}.json"
        try:
            result = hdc("shell", f"uitest dumpLayout -b {BUNDLE} -p {path}")
            if path in result and "saved" in result.lower():
                if gallery_ready(json.loads(hdc("shell", f"cat {path}"))):
                    return
        finally:
            hdc("shell", f"unlink {path}")
        time.sleep(1)
    raise ValueError("Expected the gallery title and nonzero window dimensions on the same screen")


def run(device, abi, verify_gallery=False, fusion=False):
    def hdc(*args):
        return subprocess.check_output(["hdc", "-t", device, *args], encoding="utf-8", errors="replace", timeout=60)

    suffix = "-fusion" if fusion else ""
    artifact = ROOT / "build/artifacts" / f"miuix-{abi}{suffix}-tests-unsigned.hap"
    verify(artifact, abi)
    installation = hdc("install", "-r", str(artifact))
    if "install bundle successfully" not in installation:
        raise RuntimeError(installation)
    launch = hdc("shell", f"aa start -a EntryAbility -b {BUNDLE}")
    if "start ability successfully" not in launch:
        raise RuntimeError(launch)
    log = ""
    for _ in range(30):
        time.sleep(1)
        pid = hdc("shell", f"pidof {BUNDLE}").strip()
        if pid.isdecimal():
            log = hdc("shell", f"hilog -x -P {pid}")
            if SUMMARY.search(log):
                break
    # Keep the Kotlin test output only. Never collect other applications' logs.
    lines = [line for line in log.splitlines() if "Konan_main" in line]
    (ROOT / f"build/device-tests{suffix}.log").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(check(log, fusion))
    if verify_gallery:
        check_gallery(hdc, pid)
        print("Gallery opened with nonzero window dimensions")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--device", required=True, help="Exact hdc target identifier")
    parser.add_argument("--abi", choices=TARGETS, default="x86_64")
    parser.add_argument("--fusion", action="store_true", help="Verify the Fusion compatibility test HAP")
    parser.add_argument("--check-gallery", action="store_true", help="Also verify the title and window size on a tall screen")
    args = parser.parse_args()
    run(args.device, args.abi, args.check_gallery, args.fusion)
