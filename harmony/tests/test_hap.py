from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import hap


class LinkScratchTests(unittest.TestCase):
    def test_each_link_owns_its_directory_even_on_failure(self):
        with TemporaryDirectory(prefix="hap path ") as workspace:
            root = Path(workspace).resolve()
            neighbor = root / "build/kn-other/included123"
            neighbor.mkdir(parents=True)
            protected = neighbor / "libskia.a"
            protected.touch()
            args = ["gradlew", ":example:linkDebugSharedOhosX64", "-PdeviceTests=true"]
            paths = []

            def link(command, *, cwd, check):
                self.assertEqual(cwd, root)
                self.assertTrue(check)
                self.assertEqual(command[:-2], args)
                self.assertEqual(command[-2], "--no-daemon")
                prefix = "-Djava.io.tmpdir="
                self.assertTrue(command[-1].startswith(prefix))
                scratch = Path(command[-1][len(prefix):])
                self.assertEqual(scratch.parent, root / "build")
                self.assertTrue(scratch.is_dir())
                self.assertNotIn(scratch, paths)
                paths.append(scratch)
                included = scratch / "included123"
                included.mkdir()
                (included / "libskia.a").touch()
                if len(paths) == 2:
                    raise subprocess.CalledProcessError(2, command)
                with self.assertRaises(subprocess.CalledProcessError):
                    hap.run_link(args)
                self.assertTrue(included.is_dir())
                self.assertFalse(paths[1].exists())

            with patch.object(hap, "ROOT", root), patch.object(hap.subprocess, "run", link):
                hap.run_link(args)
            self.assertFalse(paths[0].exists())
            self.assertTrue(protected.is_file())

    def test_rejects_redirected_scratch_parent(self):
        with TemporaryDirectory() as workspace, TemporaryDirectory() as other:
            root = Path(workspace).resolve()
            with patch.object(hap, "ROOT", root), patch.object(hap.subprocess, "run") as run:
                # Simulate the resolved target of a junction without requiring Windows privileges.
                with patch.object(Path, "resolve", return_value=Path(other)), self.assertRaises(ValueError):
                    hap.run_link(["gradlew", "link"])
                run.assert_not_called()
