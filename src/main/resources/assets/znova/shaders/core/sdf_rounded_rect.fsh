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

in vec4 vColor;
in vec2 vLocal;
flat in ivec2 vSize;
flat in ivec2 vParams;

out vec4 fragColor;

// Exact signed distance to a rounded box centred at halfSize.
float sdRoundRect(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p - halfSize) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, vec2(0.0))) - radius;
}

void main() {
    vec2 size = vec2(vSize) * 0.25;
    vec2 halfSize = max(size * 0.5, vec2(0.0));
    float radius = max(0.0, float(vParams.x) * 0.0625);
    radius = min(radius, min(halfSize.x, halfSize.y));
    float thickness = max(0.0, float(vParams.y) * 0.0625);

    float dist = sdRoundRect(vLocal, halfSize, radius);
    // fwidth is measured in framebuffer pixels, so the feather is exactly one pixel at
    // any GUI scale and on any resolution.
    float aa = max(fwidth(dist) * 0.7, 0.0001);

    float coverage;
    if (thickness > 0.0001) {
        float ring = abs(dist + thickness * 0.5) - thickness * 0.5;
        coverage = 1.0 - smoothstep(-aa, aa, ring);
    } else {
        coverage = 1.0 - smoothstep(-aa, aa, dist);
    }

    float alpha = vColor.a * coverage;
    if (alpha <= 0.001) {
        discard;
    }
    fragColor = vec4(vColor.rgb, alpha) * ColorModulator;
}
