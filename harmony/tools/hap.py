"""Stage a single ABI and build an unsigned HAP from the Gradle link task."""
from pathlib import Path
import argparse
import hashlib
import json
import os
import shutil
import subprocess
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
        if "module.json" not in names or "ets/modules.abc" not in names:
            raise ValueError("Missing ArkTS code or manifest")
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


def build(abi):
    target, _ = TARGETS[abi]
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    args = [str(wrapper), f":example:linkDebugShared{target[0].upper() + target[1:]}"]
    if os.environ.get("CPF_KOTLIN_NATIVE_HOME"):
        args.append("-Pkotlin.native.home=" + os.environ["CPF_KOTLIN_NATIVE_HOME"])
    subprocess.run([*args, "-Ppython=" + os.sys.executable], cwd=ROOT, check=True)
    stage = EXAMPLE / "build" / "host" / target
    if stage.exists():
        if stage.resolve().parent != (EXAMPLE / "build" / "host").resolve():
            raise ValueError(stage)
        shutil.rmtree(stage)
    shutil.copytree(EXAMPLE / "host", stage, ignore=shutil.ignore_patterns("build", "oh_modules", ".hvigor", ".cxx"))
    entry = stage / "entry"
    profile = entry / "build-profile.json5"
    config = json.loads(profile.read_text())
    config["buildOption"]["externalNativeOptions"]["abiFilters"] = [abi]
    other = next(name for name in TARGETS if name != abi)
    config["buildOption"]["nativeLib"] = {
        "debugSymbol": {"strip": True},
        "filter": {"pickFirsts": ["**/libc++_shared.so"], "excludes": [f"**/{other}/*.so", f"{other}/*.so"]},
    }
    profile.write_text(json.dumps(config, indent=2))
    native = EXAMPLE / "build" / "bin" / target / "debugShared"
    for filename, directory in (("libkn.so", entry / "libs" / abi),
                                ("libkn_api.h", entry / "src/main/cpp/include" / abi)):
        directory.mkdir(parents=True, exist_ok=True)
        shutil.copy2(native / filename, directory)
    shutil.copy2(ROOT / "miuix-window/src/ohosMain/ets/MiuixWindow.ets", entry / "src/main/ets")
    execute("ohpm", ["install", "--all"], stage)
    execute("hvigorw", ["--mode", "module", "-p", "product=default", "-p", "module=entry@default",
                        "-p", "buildMode=debug", "assembleHap", "--no-daemon"], stage)
    hap, = (entry / "build").rglob("*-unsigned.hap")
    verify(hap, abi)
    output = ROOT / "build/artifacts" / f"miuix-{abi}-unsigned.hap"
    output.parent.mkdir(exist_ok=True, parents=True)
    shutil.copy2(hap, output)
    digest = hashlib.sha256(output.read_bytes()).hexdigest()
    output.with_suffix(".hap.sha256").write_text(f"{digest}  {output.name}\n")
    print(output, digest)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("abi", choices=list(TARGETS), default="arm64-v8a", nargs="?")
    build(parser.parse_args().abi)
