"""Stage a single ABI and build an unsigned HAP from the Gradle link task."""
from pathlib import Path
import argparse
import hashlib
import json
import os
import shutil
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
EXAMPLE = ROOT / "example"
TARGETS = {"arm64-v8a": ("ohosArm64", 183), "x86_64": ("ohosX64", 62)}


def execute(tool, args, cwd):
    path = shutil.which(tool)
    if not path:
        raise SystemExit(f"Missing {tool} in PATH")
    subprocess.run([path, *args], cwd=cwd, check=True)


def verify(hap, abi):
    with ZipFile(hap) as archive:
        names = set(archive.namelist())
        if not any(p.endswith("/licenses/MaterialKolor.txt") for p in names):
            raise ValueError("Missing third-party notices")
        if "module.json" not in names or "ets/modules.abc" not in names:
            raise ValueError("Missing ArkTS code or manifest")
        permissions = json.loads(archive.read("module.json"))["module"].get("requestPermissions", [])
        if not any(item.get("name") == "ohos.permission.VIBRATE" for item in permissions):
            raise ValueError("Gallery haptics permission is missing")
        for library in ("libentry.so", "libkn.so", "libskikobridge.so"):
            name = f"libs/{abi}/{library}"
            with archive.open(name) as binary:
                header = binary.read(20)
                if header[:5] != b"\x7fELF\x02" or int.from_bytes(header[18:20], "little") != TARGETS[abi][1]:
                    raise ValueError(f"Unexpected ELF header in {name}")
        if any(n.startswith("libs/") and n.endswith(".so") and not n.startswith(f"libs/{abi}/") for n in names):
            raise ValueError("Unexpected foreign ABI in HAP")
        if archive.testzip() is not None:
            raise ValueError("Corrupt HAP entry")


def run_link(args):
    # CPF 2.4.21 registers an empty directory for deletion before copying Skia
    # into it. Own the whole directory so even a failed link leaves no archives.
    # Gradle forwards java.io.tmpdir to the OHOS compiler JVM. The property is
    # immutable, so never keep a daemon tied to this one-off directory.
    output = ROOT / "build"
    output.mkdir(exist_ok=True)
    if output.resolve() != output:
        raise ValueError(f"Refusing redirected build directory: {output}")
    with TemporaryDirectory(prefix="kn-", dir=output) as scratch:
        subprocess.run([*args, "--no-daemon", f"-Djava.io.tmpdir={scratch}"], cwd=ROOT, check=True)


def build(abi, tests=False, release=False, fusion=False):
    if tests and release:
        raise ValueError("The native test runner requires a debug build")
    target, _ = TARGETS[abi]
    mode = "release" if release else "debug"
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    args = [str(wrapper), f":example:link{mode.title()}Shared{target[0].upper() + target[1:]}"]
    if tests:
        args.append("-PdeviceTests=true")
    if fusion:
        args.append("-PrendererBackend=fusion-renderer")
    if os.environ.get("CPF_KOTLIN_NATIVE_HOME"):
        args.append("-Pkotlin.native.home=" + os.environ["CPF_KOTLIN_NATIVE_HOME"])
    run_link([*args, "-Ppython=" + os.sys.executable])
    suffix = "-tests" if tests else "-release" if release else ""
    if fusion:
        suffix = "-fusion" + suffix
    stage = EXAMPLE / "build" / "host" / (target + suffix.title().replace("-", ""))
    if stage.exists():
        if stage.is_symlink() or stage.resolve() != stage:
            raise ValueError(stage)
        # ArkTS cache paths can exceed MAX_PATH on a second Windows build.
        cleanup = "\\\\?\\" + str(stage.resolve()) if os.name == "nt" else stage
        shutil.rmtree(cleanup)
    shutil.copytree(EXAMPLE / "host", stage, ignore=shutil.ignore_patterns("build", "oh_modules", ".hvigor", ".cxx"))
    entry = stage / "entry"
    notices = entry / "src/main/resources/rawfile/licenses"
    shutil.copytree(ROOT / "licenses", notices)
    shutil.copy2(ROOT / "NOTICE.md", notices)
    shutil.copy2(ROOT.parent / "LICENSE", notices / "Apache-2.0.txt")
    if tests:
        manifest = stage / "AppScope/app.json5"
        app = json.loads(manifest.read_text())
        app["app"]["bundleName"] += ".tests"
        manifest.write_text(json.dumps(app, indent=2))
        with (entry / "src/main/cpp/CMakeLists.txt").open("a") as cmake:
            cmake.write("\ntarget_compile_definitions(entry PRIVATE MIUIX_TESTS)\n")
    profile = entry / "build-profile.json5"
    config = json.loads(profile.read_text())
    config["buildOption"]["externalNativeOptions"]["abiFilters"] = [abi]
    other = next(name for name in TARGETS if name != abi)
    config["buildOption"]["nativeLib"] = {
        "debugSymbol": {"strip": True},
        "filter": {"pickFirsts": ["**/libc++_shared.so"], "excludes": [f"**/{other}/*.so", f"{other}/*.so"]},
    }
    profile.write_text(json.dumps(config, indent=2))
    native = EXAMPLE / "build" / "bin" / target / f"{mode}Shared"
    for filename, directory in (("libkn.so", entry / "libs" / abi),
                                ("libkn_api.h", entry / "src/main/cpp/include" / abi)):
        directory.mkdir(parents=True, exist_ok=True)
        shutil.copy2(native / filename, directory)
    shutil.copy2(ROOT / "miuix-window/src/ohosMain/ets/MiuixWindow.ets", entry / "src/main/ets")
    execute("ohpm", ["install", "--all"], stage)
    execute("hvigorw", ["--mode", "module", "-p", "product=default", "-p", "module=entry@default",
                        "-p", f"buildMode={mode}", "assembleHap", "--no-daemon"], stage)
    hap, = (entry / "build").rglob("*-unsigned.hap")
    verify(hap, abi)
    output = ROOT / "build/artifacts" / f"miuix-{abi}{suffix}-unsigned.hap"
    output.parent.mkdir(exist_ok=True, parents=True)
    shutil.copy2(hap, output)
    digest = hashlib.sha256(output.read_bytes()).hexdigest()
    output.with_suffix(".hap.sha256").write_text(f"{digest}  {output.name}\n")
    print(output, digest)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("abi", choices=list(TARGETS), default="arm64-v8a", nargs="?")
    parser.add_argument("--fusion", action="store_true", help="Build the Fusion compatibility gallery without SkSL")
    variant = parser.add_mutually_exclusive_group()
    variant.add_argument("--tests", action="store_true", help="Build a separate HAP running the Kotlin/Native suites")
    variant.add_argument("--release", action="store_true", help="Optimize the unsigned gallery for performance testing")
    options = parser.parse_args()
    build(options.abi, options.tests, options.release, options.fusion)
