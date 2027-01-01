"""OHOS overlays for the glass pipeline. Keep the upstream colour equations and sample order."""


def transform(path, text, once):
    # Upstream now bypasses the gradient in the flat interior and specializes its
    # own blend programs. Leave its rim integration, blend passes and dither intact.
    if path.endswith("/glass/internal/GlassShader.kt"):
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

    return text
