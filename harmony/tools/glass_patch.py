"""OHOS overlays for the glass pipeline. Keep the upstream colour equations and sample order."""


def transform(path, text, once):
    if path.endswith("/glass/Glass.kt"):
        # Both effects use the same coordinates. Keep blur first and front lighting after
        # the content. A driver rejecting the larger program gets the two original effects.
        text = once(text, "    private var cachedBlendEffectGeneration = 0L",
                    """    private var stackedBlendRejected = false
    private var cachedBlendEffectGeneration = 0L""")
        text = once(text, "            cachedBlendEffectGeneration = generation",
                    """            stackedBlendRejected = false
            cachedBlendEffectGeneration = generation""")
        anchor = "            if (underlayMaterial != null) {"
        return once(text, anchor, """            if (!shading && underlayMaterial != null && material != null && !stackedBlendRejected) {
                val stacked = cachedMaterialBlendEffect ?: try {
                    buildColorBlendEffect(material, alpha, underlay = underlayMaterial)
                } catch (_: Exception) {
                    null
                }
                if (stacked != null) {
                    cachedMaterialBlendEffect = stacked
                    effect(stacked)
                    return@with
                }
                stackedBlendRejected = true
            }
""" + anchor)

    if path.endswith("/glass/internal/GlassUniforms.kt"):
        # The underlay is always at full strength. The foreground keeps its own alpha.
        text = once(text, "    key: String = GLASS_COLOR_BLEND_SHADER_KEY,\n): RenderEffect? {",
                    """    key: String = GLASS_COLOR_BLEND_SHADER_KEY,
    underlay: GlassMaterial? = null,
): RenderEffect? {""")
        text = once(text, '    return buildRuntimeShaderEffect(key, GLASS_COLOR_BLEND_SHADER, "child") {',
                    """    val source = if (underlay == null) GLASS_COLOR_BLEND_SHADER else GLASS_STACKED_BLEND_SHADER
    val cacheKey = if (underlay == null) key else "${key}Stacked"
    return buildRuntimeShaderEffect(cacheKey, source, "child") {
        if (underlay != null) {
            val layers = 1f + (if (underlay.second != null) 1f else 0f) + (if (underlay.third != null) 1f else 0f)
            setLayerUniform(0, underlay.first, 1f, "in_base")
            setLayerUniform(1, underlay.second, 1f, "in_base")
            setLayerUniform(2, underlay.third, 1f, "in_base")
            setFloatUniform(
                "in_baseMode",
                underlay.first.mode.id,
                underlay.second?.mode?.id ?: 0f,
                underlay.third?.mode?.id ?: 0f,
                layers,
            )
        }""")
        text = once(text, "private fun RuntimeShader.setLayerUniform(index: Int, layer: GlassColorLayer?, surfaceAlpha: Float) {",
                    '''private fun RuntimeShader.setLayerUniform(
    index: Int,
    layer: GlassColorLayer?,
    surfaceAlpha: Float,
    prefix: String = "in_blend",
) {
    val name = "$prefix$index"''')
        text = once(text, 'setFloatUniform("in_blend$index", 0f', 'setFloatUniform(name, 0f')
        return once(text, 'setFloatUniform("in_blend$index", layer.color', 'setFloatUniform(name, layer.color')

    if path.endswith("/glass/internal/GlassShader.kt"):
        # In the flat interior depth == 1, the normal is constant and the three-tap
        # rim branch is unreachable. Avoid four further silhouette evaluations.
        text = once(text, "    float2 gradient = sdfGradient(local);",
                    "    float2 gradient = -d < edge ? sdfGradient(local) : float2(0.0);")
        # Without a reflected tap the light colour is exactly zero. Keep the light
        # calculation in the same branch so the interior also avoids its distance().
        text = once(text, "    float4 mirrored = float4(0.0);\n", "")
        text = once(text, "        mirrored = sampleBackdrop(", "        float4 mirrored = sampleBackdrop(")
        light = "material.rgb = addLight(material.rgb, mirrored.rgb, (1.0 - shaped) * in_iorRefl.z);"
        text = once(text, "    }\n    " + light, "        " + light + "\n    }")
        # Only skip wide sampling when both its hue and luminance have zero weight.
        text = once(text, "float4 computeGlassTint(float2 local) {",
                    """float4 computeGlassTint(float2 local) {
    if (in_tint.a == 1.0 && in_whiteMixBg.y == 0.0) return float4(in_tint.rgb, 0.0);""")
        # Preserve the luminance-dependent weight even for a fully specified tint.
        text = once(text, "    float3 ratio = mix(float3(1.0), wide.rgb, colorRatio);",
                    """    if (in_tint.a == 1.0) return float4(in_tint.rgb, in_whiteMixBg.y * colorRatio);
    float3 ratio = mix(float3(1.0), wide.rgb, colorRatio);""")
        # Share the formula source with the single-stack fallback. Its main() stays
        # unchanged. Keep the premultiplied half4 boundary between the two stacks.
        text = once(text, "internal val GLASS_COLOR_BLEND_SHADER: String =",
                    "private const val GLASS_BLEND_CORE: String =")
        entry = "half4 main(float2 coord) {\n    half4 src = child.eval(coord);"
        start = text.index(entry)
        end = text.index('\n"""', start)
        original = text[start:end]
        helper = once(original, entry, "half4 applyStack(half4 src, float4 c0, float4 c1, float4 c2, float4 modes) {")
        for suffix, name in (("0", "c0"), ("1", "c1"), ("2", "c2"), ("Mode", "modes")):
            helper = helper.replace("in_blend" + suffix, name)
        return once(text, original, '''"""

internal const val GLASS_COLOR_BLEND_SHADER = GLASS_BLEND_CORE + """
''' + original + '''
"""

internal const val GLASS_STACKED_BLEND_SHADER = GLASS_BLEND_CORE + """
uniform float4 in_base0;
uniform float4 in_base1;
uniform float4 in_base2;
uniform float4 in_baseMode;

''' + helper + '''

half4 main(float2 coord) {
    half4 base = applyStack(child.eval(coord), in_base0, in_base1, in_base2, in_baseMode);
    return applyStack(base, in_blend0, in_blend1, in_blend2, in_blendMode);
}''')

    return text
