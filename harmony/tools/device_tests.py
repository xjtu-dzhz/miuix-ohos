"""Install and check only the instrumented gallery on one explicitly selected emulator."""
import argparse
from pathlib import Path
import re
import subprocess
import time

from hap import ROOT, TARGETS, verify

BUNDLE = "io.github.jimmywang0417.miuix.tests"
SUMMARY = re.compile(r"MiuixNativeTests status=(-?\d+) tests=(\d+) ignored=(\d+) suites=(\d+)")


def check(log):
    match = SUMMARY.search(log)
    if not match:
        raise ValueError("No Kotlin/Native test summary from the instrumented process")
    status, count, ignored, suites = map(int, match.groups())
    if status or ignored or count < 184 or suites < 26 or f"[  PASSED  ] {count} tests." not in log:
        raise ValueError(match.group())
    if "HarmonyBackDispatcherTest.rootFallsThroughAndReentrantDispatchDoesNotPopTwice" not in log:
        raise ValueError("OHOS back dispatcher test is missing")
    if "WindowMetricsTest.handlesUnmeasuredAndResizedSurfaces" not in log:
        raise ValueError("OHOS window bounds test is missing")
    if "HarmonyGravitySourceTest.sharesOneSubscriptionAndClearsStaleSamples" not in log:
        raise ValueError("OHOS gravity subscription test is missing")
    return match.group()


def run(device, abi):
    def hdc(*args):
        return subprocess.check_output(["hdc", "-t", device, *args], encoding="utf-8", errors="replace", timeout=60)

    artifact = ROOT / "build/artifacts" / f"miuix-{abi}-tests-unsigned.hap"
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
    (ROOT / "build/device-tests.log").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(check(log))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--device", required=True, help="Exact hdc target identifier")
    parser.add_argument("--abi", choices=TARGETS, default="x86_64")
    args = parser.parse_args()
    run(args.device, args.abi)
