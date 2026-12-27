import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
from frame_stats import summarize


def record(time, touch=None, pid=107):
    marker = "NativeWindowFlushBuffer" if touch is None else f"DVSyncDelay::SetTouchEvent, touchType:{touch}"
    return f"app-107 [001] .... {time:.6f}: tracing_mark_write: B|{pid}|H:{marker}|M0538"


class FrameStatsTest(unittest.TestCase):
    def test_only_named_process_inside_drag(self):
        result = summarize([record(1), record(2, 2), record(2.01), record(2.02, pid=108),
                            record(2.03), record(2.04, 3), record(2.09), record(2.1, 4), record(3)], 107)
        self.assertEqual(result, dict(submissions=3, drag_ms=100, submissions_per_second=25,
                                      median_ms=40, p95_ms=60, over_50ms_percent=50))

    def test_missing_or_ambiguous_gestures(self):
        gesture = [record(1, 2), record(1.03), record(1.05), record(2, 4)]
        for trace in (gesture[:-1], gesture * 2, [record(1, 2), record(1.1), record(2, 4)],
                      [record(1, 2), record(1.2), record(1.1), record(2, 4)]):
            with self.assertRaises(ValueError):
                summarize(trace, 107)
