import unittest
from unittest.mock import patch

from pr_gate import JOBS, changed_paths, gate, select


class GateTests(unittest.TestCase):
    def test_shared_and_unclassified_changes_run_all(self):
        for path in ("gradle.properties", "example/shared/src/Main.kt", "miuix-ui/src/UI.kt",
                     "harmony/NOTICE.md", ".github/workflows/pr-gate.yml", "new/project"):
            self.assertEqual(select([path]), set(JOBS) if path != "harmony/NOTICE.md" else {"ohos"})
        self.assertEqual(select([]), set(JOBS))

    def test_docs_and_platforms(self):
        self.assertEqual(select(["README.md", "docs/pages/a.md", "harmony/PORTING.md"]), set())
        self.assertEqual(select(["harmony/tools/unsigned.gradle"]), {"android"})
        self.assertEqual(select(["example/web/a.kt", "harmony/tools/hap.py"]), {"style", "web", "ohos"})
        self.assertEqual(select(["example/android/res/x", "example/desktop/b"]), {"style", "android", "desktop"})
        self.assertEqual(select(["example/ios/a", "example/macos/b"]), {"style"})

    @patch("pr_gate.subprocess.check_output")
    def test_trigger_and_diff(self, git):
        self.assertEqual(changed_paths("workflow_dispatch", {}), [])
        self.assertEqual(changed_paths("push", {"before": "0" * 40}), [])
        pr = {"pull_request": {"labels": [{"name": "ci/full"}], "base": {"sha": "abc"}}}
        self.assertEqual(changed_paths("pull_request", pr), [])
        git.assert_not_called()
        pr["pull_request"]["labels"] = []
        git.return_value = b"docs/a\nfile.md\0example/web/a.kt\0"
        self.assertEqual(changed_paths("pull_request", pr), ["docs/a\nfile.md", "example/web/a.kt"])
        self.assertIn("--no-renames", git.call_args.args[0])

    def test_gate_rejects_missing_plan_and_unexpected_skip(self):
        plan = {"result": "success", "outputs": {job: "false" for job in JOBS}}
        needs = {"changes": plan, **{job: {"result": "skipped"} for job in JOBS}}
        self.assertTrue(gate(needs)[0])
        plan["outputs"]["ohos"] = "true"
        with patch("builtins.print"):
            for result in ("skipped", "cancelled", "failure"):
                needs["ohos"]["result"] = result
                self.assertFalse(gate(needs)[0])
            needs["ohos"]["result"] = "success"
            self.assertTrue(gate(needs)[0])
            plan["result"] = "failure"
            self.assertFalse(gate(needs)[0])
            plan["result"] = "success"
            del plan["outputs"]["android"]
            self.assertFalse(gate(needs)[0])
