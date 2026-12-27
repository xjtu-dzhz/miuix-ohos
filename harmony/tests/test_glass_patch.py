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


def string_body(source, declaration):
    return source.split(declaration, 1)[1].split('"""', 2)[1]


class GlassPatchTests(unittest.TestCase):
    def test_each_stack_preserves_the_original_color_math_and_alpha_boundary(self):
        original, shader = patch("internal/GlassShader")
        upstream = string_body(original, "internal val GLASS_COLOR_BLEND_SHADER:")
        core = string_body(shader, "private const val GLASS_BLEND_CORE:")
        fallback = string_body(shader, "internal const val GLASS_COLOR_BLEND_SHADER =")
        stacked = string_body(shader, "internal const val GLASS_STACKED_BLEND_SHADER =")
        self.assertEqual(core + fallback.lstrip("\n"), upstream)
        helper = stacked.split("half4 applyStack(", 1)[1].split(") {", 1)[1].split("\n}", 1)[0]
        for label, name in (("c0", "0"), ("c1", "1"), ("c2", "2"), ("modes", "Mode")):
            helper = helper.replace(label, "in_blend" + name)
        self.assertEqual(helper, fallback.split("half4 src = child.eval(coord);")[1].split("\n}")[0])
        self.assertEqual(stacked.count("child.eval("), 1)
        self.assertIn("half4 base = applyStack(child.eval(coord), in_base0, in_base1, in_base2, in_baseMode);\n"
                      "    return applyStack(base, in_blend0, in_blend1, in_blend2, in_blendMode);", stacked)

    def test_underlay_uniforms_are_separate_and_always_full_strength(self):
        _, uniforms = patch("internal/GlassUniforms")
        self.assertIn('val cacheKey = if (underlay == null) key else "${key}Stacked"', uniforms)
        for index, prop in enumerate(("first", "second", "third")):
            self.assertIn(f'setLayerUniform({index}, underlay.{prop}, 1f, "in_base")', uniforms)
        self.assertIn('prefix: String = "in_blend"', uniforms)
        self.assertIn("first.color.alpha * surfaceAlpha", uniforms)
        self.assertIn("layer.color.alpha * surfaceAlpha", uniforms)

    def test_stacked_path_is_after_blur_with_original_fallback_and_cache_invalidation(self):
        original, pipeline = patch("Glass")
        self.assertIn(original[original.index("            if (underlayMaterial != null) {"):], pipeline)
        steps = ("cachedMaterialBlendEffect = null", "stackedBlendRejected = false",
                 "cachedBlendEffectGeneration = generation", "blur(radius)",
                 "if (!shading && underlayMaterial != null && material != null && !stackedBlendRejected)",
                 "buildColorBlendEffect(material, alpha, underlay = underlayMaterial)", "catch (_: Exception)",
                 "effect(stacked)", "return@with", "stackedBlendRejected = true", "effect(underlay)",
                 "effect(blend)", "if (shading) glassEffect(")
        pos = 0
        for step in steps:
            pos = pipeline.index(step, pos) + len(step)

    def test_flat_interior_skips_only_unused_geometry_and_light_work(self):
        original, shader = patch("internal/GlassShader")
        agsl = next((adapt.ROOT / "miuix-material/src/commonMain").rglob("MaterialAgsl.kt")).read_text(encoding="utf-8")
        self.assertIn("if (x >= 0.85) return 1.0;", agsl)
        self.assertIn("float depth = clamp(-d / edge, 0.0, 1.0);", shader)
        self.assertIn("bool isFlat = shaped >= 1.0;", shader)
        self.assertIn("float2 gradient = -d < edge ? sdfGradient(local) : float2(0.0);", shader)
        rim = shader.split("if (rimZ > 0.000001) {")[1].split("\n    }")[0]
        self.assertIn("float4 mirrored = sampleBackdrop(", rim)
        self.assertIn("material.rgb = addLight(material.rgb, mirrored.rgb,", rim)
        self.assertIn("return color + lightColor * strength * mix(", shader)
        self.assertEqual(shader.split("if (-d < edge &&")[1].split('"""')[0],
                         original.split("if (-d < edge &&")[1].split('"""')[0])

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
