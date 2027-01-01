import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import adapt
import glass_patch

GLASS = "miuix-glass/src/commonMain/kotlin/top/yukonga/miuix/kmp/glass/"


def patch(name):
    path = GLASS + name + ".kt"
    original = (adapt.ROOT / path).read_text(encoding="utf-8")
    return original, glass_patch.transform(path, original, adapt.once)


class GlassPatchTests(unittest.TestCase):
    def test_upstream_blends_use_compact_presets_and_bounded_fallback_passes(self):
        # Keep upstream's preset programs and avoid six-layer general shaders.
        for name in ("Glass", "internal/GlassUniforms", "internal/GlassColorBlend"):
            self.assertEqual(*patch(name))
        _, blend = patch("internal/GlassColorBlend")
        self.assertIn("underlay == GlassMaterials.ActionBarMaskLight) -> BlendProgram.Light", blend)
        self.assertIn("underlay == GlassMaterials.ActionBarMaskDark) -> BlendProgram.Dark", blend)
        self.assertIn("if (count <= 3)", blend)
        self.assertIn("bindLayer(i, underlayMaterial.layer(i), 1f)", blend)
        self.assertIn("bindLayer(i, material.layer(i - offset), opacity)", blend)
        self.assertIn("val bottom = buildThreeLayerEffect(underlayMaterial, null, 1f, 0f)", blend)
        self.assertIn("val top = buildThreeLayerEffect(null, material, opacity, ditherCoeff)", blend)
        self.assertIn("return bottom.chainWith(top)", blend)

    def test_blend_cache_tracks_dither_and_preserves_pipeline_order(self):
        _, pipeline = patch("Glass")
        steps = ("cachedBlendEffect = null", "cachedBlendDitherCoeff = Float.NaN",
                 "cachedBlendEffectGeneration = generation", "cachedBlendShaderCache = shaderCache",
                 "blurBackdrop(", "if (hasColorBlend)", "cachedBlendDitherCoeff == blendDither",
                 "buildColorBlendEffect(", "underlayMaterial = underlayMaterial",
                 "ditherCoeff = blendDither", "pointwiseEffect(blend, inlineDitherApplied = blendDither > 0f)",
                 "if (shading)", "glassEffect(")
        pos = 0
        for step in steps:
            pos = pipeline.index(step, pos) + len(step)

    def test_unsupported_shader_backend_skips_blend_before_touching_skiko(self):
        path = "miuix-blur/src/commonMain/kotlin/top/yukonga/miuix/kmp/blur/BackdropEffectScope.kt"
        text = adapt.transform(path, (adapt.ROOT / path).read_text(encoding="utf-8"))
        builder = text.split("fun BackdropEffectScope.buildRuntimeShaderEffect(", 1)[1].split("\n}", 1)[0]
        self.assertLess(builder.index("if (!isRuntimeShaderSupported()) return null"),
                        builder.index("obtainRuntimeShader("))

    def test_flat_interior_skips_only_unused_geometry_and_light_work(self):
        original, shader = patch("internal/GlassShader")
        agsl = next((adapt.ROOT / "miuix-material/src/commonMain").rglob("MaterialAgsl.kt")).read_text(encoding="utf-8")
        self.assertIn("if (x >= 0.85) return 1.0;", agsl)
        self.assertIn("float depth = clamp(-d / edge, 0.0, 1.0);", shader)
        self.assertIn("bool isFlat = shaped >= 1.0;", shader)
        main = shader.split("half4 main(float2 coord) {", 1)[1]
        self.assertEqual(main, original.split("half4 main(float2 coord) {", 1)[1])
        self.assertIn("if (-d < edge) {\n        float2 gradient = sdfGradient(local);", main)
        rim_body = main.split("if (length(gradient) > 0.5) {", 1)[1].split("} else {", 1)[0]
        self.assertEqual(3, rim_body.count("shadeMaterial(local"))
        self.assertIn("material = finishMaterial(sampleBackdrop(local), local, glassTint);", main)
        rim = shader.split("if (rimZ > 0.000001) {")[1].split("\n    }")[0]
        self.assertIn("float4 mirrored = sampleBackdrop(", rim)
        self.assertIn("material.rgb = addLight(material.rgb, mirrored.rgb,", rim)
        self.assertIn("return color + lightColor * strength * mix(", shader)

    def test_tint_keeps_luminance_weight_and_all_wide_samples(self):
        original, shader = patch("internal/GlassShader")
        self.assertEqual(original.split("float4 computeGlassTint(")[0], shader.split("float4 computeGlassTint(")[0])
        tint = shader.split("float4 computeGlassTint(")[1].split("\n}")[0]
        self.assertLess(tint.index("if (in_tint.a == 1.0 && in_whiteMixBg.y == 0.0)"), tint.index("sampleWide(local)"))
        self.assertLess(tint.index("float colorRatio ="), tint.index("if (in_tint.a == 1.0)"))
        self.assertIn("return float4(in_tint.rgb, in_whiteMixBg.y * colorRatio);", tint)
        self.assertIn("ratio = mix(ratio, in_tint.rgb, in_tint.a);", tint)

    def test_drift_is_rejected_and_other_files_are_untouched(self):
        original, _ = patch("internal/GlassShader")
        with self.assertRaises(ValueError):
            glass_patch.transform(GLASS + "internal/GlassShader.kt", original + original, adapt.once)
        self.assertEqual(glass_patch.transform("unrelated.kt", original, adapt.once), original)


if __name__ == "__main__":
    unittest.main()
