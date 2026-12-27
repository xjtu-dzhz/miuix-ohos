"""Measure app buffer submission intervals during one drag in a text HiTrace file."""
import argparse
import json
import math
import re
import statistics
from pathlib import Path

EVENT = re.compile(
    r"\s(\d+\.\d+):\s+tracing_mark_write: B\|(\d+)\|H:"
    r"(NativeWindowFlushBuffer|DVSyncDelay::SetTouchEvent, touchType:(\d+))(?=\||\s|$)"
)


def summarize(lines, pid):
    touches, frames = [], []
    for line in lines:
        match = EVENT.search(line)
        if not match or int(match[2]) != pid:
            continue
        timestamp = float(match[1])
        if match[4]:
            if match[4] != "3":
                touches.append((match[4], timestamp))
        else:
            frames.append(timestamp)
    if [event for event, _ in touches] != ["2", "4"]:
        raise ValueError("Expected exactly one complete drag for this PID")
    start, end = touches[0][1], touches[1][1]
    frames = [t for t in frames if start <= t <= end]
    if len(frames) < 2:
        raise ValueError("Insufficient app submissions during drag")
    gaps = [(b - a) * 1000 for a, b in zip(frames, frames[1:])]
    if min(gaps) <= 0:
        raise ValueError("Buffer timestamps must increase")
    return {
        "submissions": len(frames),
        "drag_ms": round((end - start) * 1000, 2),
        "submissions_per_second": round(1000 / statistics.mean(gaps), 2),
        "median_ms": round(statistics.median(gaps), 2),
        "p95_ms": round(sorted(gaps)[math.ceil(0.95 * len(gaps)) - 1], 2),
        "over_50ms_percent": round(100 * sum(gap > 50 for gap in gaps) / len(gaps), 2),
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pid", type=int, required=True, help="Gallery process ID at capture time")
    parser.add_argument("trace", type=Path, nargs="+")
    args = parser.parse_args()
    for path in args.trace:
        with path.open(encoding="utf-8", errors="replace") as stream:
            print(json.dumps({"trace": path.name, **summarize(stream, args.pid)}))
