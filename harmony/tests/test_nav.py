import sys
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import adapt


class NavigationTests(unittest.TestCase):
    def test_scrim_retains_the_transition_curve_and_draws_a_single_rect(self):
        with TemporaryDirectory() as tmp:
            adapt.sources(Path(tmp))
            source = next(Path(tmp).rglob("NavDisplay.kt")).read_text(encoding="utf-8")
            scrim = source[source.index("val scrimScope ="):source.index("NavEntryHost(", source.index("val scrimScope ="))]
            self.assertIn("effects.dimAmount * ownTransition.scrimFraction(scrimScope)", scrim)
            self.assertIn("if (alpha > 0f) drawRect(Color.Black", scrim)
            self.assertNotIn(".graphicsLayer", scrim)

    def test_review_showcase_geometry_if_the_default_slide_changes(self):
        # The sample mirrors the default upper entry's pixel snap and lower entry's parallax.
        source = next((adapt.ROOT / "miuix-nav/src/commonMain").rglob("NavTransitions.kt")).read_text(encoding="utf-8")
        slide = source[source.index("val MiuixDefault:"):source.index("val Modal:")]
        self.assertIn("((if (rtl) -1f else 1f) * (-d).coerceIn(0f, 1f) * width).fastRoundToInt()", slide)
        self.assertIn("(if (rtl) 1f else -1f) * coverProgress(d) * width * 0.25f", slide)
        self.assertIn("alpha = 1f - 0.1f * coverProgress(d)", slide)
        self.assertIn("fun coverProgress(d: Float): Float = d.coerceIn(0f, 1f)", source)
