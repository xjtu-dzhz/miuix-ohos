import json
import sys
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import adapt
import device_tests


class SourceTests(unittest.TestCase):
    def test_manifest_covers_all_compatibility_imports(self):
        locks = json.loads((adapt.HARMONY / "patches.json").read_text())
        for source in adapt.ROOT.glob("miuix-*/src/commonMain/kotlin/**/*.kt"):
            data = source.read_text(encoding="utf-8")
            markers = (adapt.STATE, adapt.CAPTURE, "import kotlin.math.TAU", "containerDpSize",
                       "@JvmInline", "@kotlin.jvm.JvmInline")
            if any(key in data for key in markers):
                self.assertIn(source.relative_to(adapt.ROOT).as_posix(), locks)

    def test_sources_and_labels(self):
        with TemporaryDirectory() as tmp:
            adapt.sources(Path(tmp))
            text = "\n".join(p.read_text(encoding="utf-8") for p in Path(tmp).rglob("*.kt"))
            self.assertIn("derivedStateOf as computedStateOf", text)
            self.assertIn("AnimatedVisibility as CapturedAnimatedVisibility", text)
            self.assertNotIn("localClipBounds", text)
            self.assertNotIn("import kotlin.math.TAU", text)
            self.assertIn("LocalSystemCornerRadiusPx.current", text)
            self.assertEqual(5, text.count("val windowInfo = currentWindowBounds()"))

    def test_blur_invalidation_uses_the_capture_only_for_standard_sampling(self):
        with TemporaryDirectory() as tmp:
            adapt.sources(Path(tmp))
            draw = next(Path(tmp).rglob("DrawBackdropModifier.kt")).read_text(encoding="utf-8")
            placement = draw[draw.index("override fun onGloballyPositioned"):draw.index("override fun onObservedReadsChanged")]
            self.assertIn("enabled && backdrop.isCoordinatesDependent", placement)
            self.assertIn("layerBlock == null && onDrawBackdrop === DefaultOnDrawBackdrop", placement)
            self.assertIn("(backdrop as? LayerBackdrop)?.backdropCoordinates", placement)
            self.assertIn("source?.localPositionOf(coordinates)", placement)
            self.assertIn("relative ?: coordinates.positionInWindow()", placement)
            self.assertIn("backdropPosition.clear()", draw[draw.index("override fun onDetach()"):])
            self.assertNotIn("lastPositionInWindow", draw)
            self.assertNotIn("boundsInWindow", draw)

    def test_full_resolution_tile_cache_preserves_clip_and_halo(self):
        with TemporaryDirectory() as tmp:
            adapt.sources(Path(tmp))
            draw = next(Path(tmp).rglob("DrawBackdropModifier.kt")).read_text(encoding="utf-8")
            tiles = draw[draw.index("private fun DrawScope.drawFullResolutionTiles"):draw.index("private fun releaseEffectTiles")]
            self.assertIn("if (effectTileSize != size) {\n            releaseEffectTiles()", tiles)
            self.assertIn("val bounds = cached?.bounds ?: Rect(", tiles)
            self.assertLess(tiles.index("if (clipCanvas.rejectsTile(bounds)) continue"), tiles.index("createGraphicsLayer()"))
            self.assertIn("val overlap = EFFECT_TILE_OVERLAP_PX", tiles)
            self.assertIn("clipRect(bounds.left, bounds.top, right, bottom)", tiles)

    def test_motion_is_observed_and_does_not_override_custom_filters(self):
        with TemporaryDirectory() as tmp:
            adapt.sources(Path(tmp))
            draw = next(Path(tmp).rglob("DrawBackdropModifier.kt")).read_text(encoding="utf-8")
            observe = draw[draw.index("private fun observeEffects"):draw.index("private var lifecycle: Lifecycle?")]
            self.assertLess(observe.index("observeReads {"), observe.index("currentValueOf(LocalBackdropMotion)"))
            self.assertLess(observe.index("effectScope.movingBackdrop ="), observe.index("updateEffects()"))
            effects = next(Path(tmp).rglob("BackdropEffects.kt")).read_text(encoding="utf-8")
            self.assertIn("scope.movingBackdrop && !scope.progressiveRampActive", effects)
            self.assertIn("scope.renderEffect == null && radiusX == radiusY", effects)
            self.assertEqual(1, effects.count("motionBlurScale(stationaryScale)"))
            self.assertLess(effects.index("motionBlurScale("), effects.index("val kernelPadding = kernelReach * scale"))

    def test_changed_or_deleted_source_is_rejected(self):
        locks = json.loads((adapt.HARMONY / "patches.json").read_text())
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            catalog = "gradle/libs.versions.toml"
            adapt.write(root, catalog, (adapt.ROOT / catalog).read_text())
            path = next(iter(locks))
            manifest = root / "test.json"
            manifest.write_text(json.dumps({path: locks[path]}))
            with self.assertRaises(FileNotFoundError):
                adapt.sources(root / "out", root, manifest)
            adapt.write(root, path, (adapt.ROOT / path).read_text(encoding="utf-8") + "// drift")
            with self.assertRaisesRegex(ValueError, "Upstream source changed"):
                adapt.sources(root / "out", root, manifest)

    def test_wrong_archive_is_rejected(self):
        with TemporaryDirectory() as tmp:
            with self.assertRaisesRegex(ValueError, "Unexpected material"):
                adapt.kolor(Path(tmp), Path(__file__))

    def test_device_log_requires_successful_run_and_back_test(self):
        ok = ("HarmonyBackDispatcherTest.rootFallsThroughAndReentrantDispatchDoesNotPopTwice\n"
              "HarmonyBackDispatcherTest.disposalCancelsOnlyTheActiveGestureAndRejectsLateInput\n"
              "WindowMetricsTest.handlesUnmeasuredAndResizedSurfaces\n"
              "HarmonyGravitySourceTest.sharesOneSubscriptionAndClearsStaleSamples\n"
              "HarmonyGlassShaderTest.verifiesGlassProgramsOrUnsupportedBackend\n"
              "[  PASSED  ] 186 tests.\nMiuixNativeTests status=0 tests=186 ignored=0 suites=27")
        self.assertIn("status=0", device_tests.check(ok))
        fusion = "FusionShaderTest.rejectsShadersBeforeEnteringSkiko\n" + ok.replace("186", "187").replace("27", "28")
        self.assertIn("status=0", device_tests.check(fusion, fusion=True))
        with self.assertRaises(ValueError):
            device_tests.check(ok, fusion=True)
        with self.assertRaises(ValueError):
            device_tests.check(fusion)
        with self.assertRaises(ValueError):
            device_tests.check(fusion.replace("187", "186"), fusion=True)
        for partial in ("", ok.replace("status=0", "status=1"), ok.replace("ignored=0", "ignored=1"),
                        ok.replace("186", "185"), ok.replace("27", "26"), ok.replace("disposalCancels", "Other"),
                        ok.replace("HarmonyGlassShaderTest", "Other"),
                        ok.replace("HarmonyGravitySourceTest", "Other"), ok.replace("HarmonyBackDispatcherTest", "Other"),
                        ok.replace("WindowMetricsTest", "Other")):
            with self.assertRaises(ValueError):
                device_tests.check(partial)

    def test_gallery_requires_visible_title_and_measured_window(self):
        def label(text, visible="true"):
            return {"attributes": {"text": text, "visible": visible}}
        title = label("Miuix  /  HarmonyOS")
        size = "FullScreen · 1280 × 2832 px · Focused"
        self.assertTrue(device_tests.gallery_ready({"children": [title, {"children": [label(size)]}]}))
        for items in ([title], [label(size)], [title, label(size, "false")],
                      [title, label("Unknown · 0 × 0 px · Inactive")], [title, label(size.replace("1280", "0"))]):
            self.assertFalse(device_tests.gallery_ready({"children": items}))
