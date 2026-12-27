"""Inspect the real Maven repository, including metadata, source archives and native variants."""
from pathlib import Path
from zipfile import ZipFile
import json
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
VERSION = next(line.split("=")[1] for line in (ROOT / "gradle.properties").read_text().splitlines()
               if line.startswith("miuixVersion="))
GROUP = "io.github.jimmywang0417"
REPO = (Path(sys.argv[1]) if len(sys.argv) > 1 else Path.home() / ".m2/repository") / GROUP.replace(".", "/")
MODULES = {
    "core": [], "icons-symbol": ["core"], "material": [], "squircle": ["material"],
    "ui": ["core", "squircle", "icons-symbol"], "preference": ["ui", "icons-symbol"],
    "blur": ["material"], "glass": ["blur", "ui", "material", "icons-symbol"],
    "nav": ["squircle", "core"], "window": ["ui"],
}


def check(name, deps):
    for suffix in ("", "-ohosarm64", "-ohosx64"):
        artifact = f"miuix-{name}{suffix}"
        directory = REPO / artifact / VERSION
        base = f"{artifact}-{VERSION}"
        pom = ET.parse(directory / f"{base}.pom").getroot()
        assert pom.findtext("{*}groupId") == GROUP
        assert pom.findtext("{*}artifactId") == artifact
        info = json.loads((directory / f"{base}.module").read_text())
        assert info["component"]["version"] == VERSION
        variants = info["variants"]
        sources = directory / f"{base}-sources.jar"
        with ZipFile(sources) as jar:
            assert any(p.endswith(".kt") for p in jar.namelist()), sources
            if name == "window":
                assert any(p.endswith("MiuixWindow.ets") for p in jar.namelist()), sources
        if suffix:
            with ZipFile(directory / f"{base}.klib") as klib:
                assert "default/manifest" in klib.namelist()
            modules = {dep["module"] for v in variants for dep in v.get("dependencies", []) if dep["group"] == GROUP}
            for dep in deps:
                assert f"miuix-{dep}" in modules, (artifact, modules, dep)
        else:
            targets = {v["available-at"]["module"] for v in variants if "available-at" in v}
            assert {artifact + "-ohosarm64", artifact + "-ohosx64"} <= targets
        print("OK", artifact)


for module, dependencies in MODULES.items():
    check(module, dependencies)
