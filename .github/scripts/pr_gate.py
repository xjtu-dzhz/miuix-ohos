"""Route changes and enforce the downstream gate without a third-party diff action."""
import json
import os
import subprocess
import sys
from pathlib import Path

JOBS = ("style", "android", "desktop", "web", "ohos")


def select(paths):
    # An empty/unknown diff must never give an untested commit a green check.
    if not paths:
        return set(JOBS)
    jobs = set()
    for path in paths:
        if path.startswith(("docs/", ".github/ISSUE_TEMPLATE/", ".github/DISCUSSION_TEMPLATE/")):
            continue
        if path in ("README.md", "README.zh-CN.md", "CONTRIBUTING.md", "harmony/README.md",
                    "harmony/README.zh-CN.md", "harmony/PORTING.md"):
            continue
        if path == "harmony/tools/unsigned.gradle":
            jobs.add("android")
        elif path.startswith("harmony/"):
            jobs.add("ohos")
        elif path.startswith(("example/android/", "baselineprofile/")):
            jobs.update(("style", "android"))
        elif path.startswith(("example/desktop/", "example/desktop-nucleus/")):
            jobs.update(("style", "desktop"))
        elif path.startswith("example/web/"):
            jobs.update(("style", "web"))
        elif path.startswith(("example/ios/", "example/macos/")):
            # Apple runners are only requested explicitly in Matrix CI.
            jobs.add("style")
        else:
            # Shared sources, Gradle, workflows, new modules and license files.
            return set(JOBS)
    return jobs


def changed_paths(event, payload):
    if event == "pull_request":
        pr = payload["pull_request"]
        if any(label["name"] == "ci/full" for label in pr["labels"]):
            return []
        base = pr["base"]["sha"]  # HEAD is the merge result tested by checkout.
    elif event == "push":
        base = payload["before"]
    else:
        return []
    if not base.strip("0"):
        return []
    try:
        # Include both sides of a rename and handle spaces and newlines in paths.
        diff = subprocess.check_output(["git", "diff", "--name-only", "--no-renames",
                                        "-z", base, "HEAD", "--"])
    except subprocess.CalledProcessError:
        print("::warning::Base unavailable, running every check")
        return []
    return [os.fsdecode(path) for path in diff.split(b"\0") if path]


def gate(needs):
    plan = needs["changes"]
    rows = ["| Job | Expected | Actual |", "| --- | --- | --- |"]
    passed = plan["result"] == "success"
    if not passed:
        print("::error::Could not determine required checks")
    for job in JOBS:
        expected = {"true": "success", "false": "skipped"}.get(plan["outputs"].get(job))
        result = needs[job]["result"]
        rows.append(f"| {job} | {expected} | {result} |")
        if not expected or result != expected:
            passed = False
            print(f"::error::{job} expected {expected}, got {result}")
    return passed, "\n".join(rows) + "\n"


if __name__ == "__main__":
    if sys.argv[1] == "changes":
        payload = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
        selected = select(changed_paths(os.environ["GITHUB_EVENT_NAME"], payload))
        with open(os.environ["GITHUB_OUTPUT"], "a") as out:
            for name in JOBS:
                line = f"{name}={str(name in selected).lower()}"
                print(line)
                print(line, file=out)
    elif sys.argv[1] == "gate":
        ok, summary = gate(json.loads(os.environ["NEEDS"]))
        Path(os.environ["GITHUB_STEP_SUMMARY"]).write_text(summary)
        sys.exit(0 if ok else 1)
    else:
        sys.exit("Expected changes or gate")
