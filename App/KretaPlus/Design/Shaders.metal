#include <metal_stdlib>
#include <SwiftUI/SwiftUI_Metal.h>
using namespace metal;

// Film grain / print texture. Used with .colorEffect.
static float kp_hash(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

[[ stitchable ]] half4 kpGrain(float2 position, half4 color, float seed, float amount) {
    float n = kp_hash(floor(position) + seed * 17.13) - 0.5;
    half3 c = color.rgb + half3(n * amount);
    return half4(clamp(c, half3(0), half3(color.a)), color.a);
}

// Halftone dots. Used with .layerEffect on hero numbers / artwork.
[[ stitchable ]] half4 kpHalftone(float2 position, SwiftUI::Layer layer, float dotSize) {
    float2 cell = floor(position / dotSize) * dotSize + dotSize * 0.5;
    half4 sampleColor = layer.sample(cell);
    float lum = dot(float3(sampleColor.rgb), float3(0.299, 0.587, 0.114));
    float coverage = sampleColor.a;
    float radius = dotSize * 0.5 * sqrt(clamp(coverage, 0.0, 1.0)) * (0.55 + 0.45 * (1.0 - lum * 0.2));
    float d = distance(position, cell);
    float a = smoothstep(radius, radius - 1.0, d);
    return half4(sampleColor.rgb / max(sampleColor.a, half(0.001)) * half(a), half(a));
}

// Misregistered print: samples the layer offset and tints it, behind the original.
[[ stitchable ]] half4 kpMisregister(float2 position, SwiftUI::Layer layer, float2 offset, half4 tint) {
    half4 base = layer.sample(position);
    half4 ghost = layer.sample(position - offset);
    half4 g = half4(tint.rgb * ghost.a, ghost.a) * 0.9h;
    return base + g * (1.0h - base.a);
}
