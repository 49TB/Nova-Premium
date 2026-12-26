#version 330

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
in float LineWidth;

out vec4 vColor;
out vec2 vLocal;
flat out ivec2 vSize;
flat out ivec2 vParams;
flat out vec3 vMeta;
flat out float vPackedRadii;
out vec2 vScreenUv;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vColor = Color;
    vLocal = UV0;
    vSize = UV1;
    vParams = UV2;
    // Normal carries the per-element material meta packed into three normalized channels:
    // x = material id (0..3), y = element sheen gain (0..1), z = element flags (0..15 at 0.125 steps:
    // 1 = border only, 2 = refracted backdrop, 4 = text-bearing container).
    vMeta = Normal;
    // LineWidth carries four 6-bit corner radii (TL, TR, BR, BL) in half-pixel units.
    vPackedRadii = LineWidth;
    vec2 ndc = gl_Position.xy / max(gl_Position.w, 0.0001);
    vScreenUv = vec2(ndc.x * 0.5 + 0.5, 0.5 - ndc.y * 0.5);
}
