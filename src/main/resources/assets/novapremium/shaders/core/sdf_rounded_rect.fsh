#version 330

/*
 * Nova Premium flagship SDF shader.
 *
 * Shape: exact signed-distance rounded box with independent per-corner radii sampled through
 * the surface gradient at the bevel. Frame-global values (screen size, continuous time, global
 * sheen, softness, blur and backdrop availability) arrive in the std140 SdfGlobals uniform
 * block, which the render pass binds before every Nova SDF draw. Per-element geometry, corner
 * radii, border width, material id, sheen gain and flags arrive as flat vertex attributes
 * because Minecraft 1.21.11 batches GUI quads that share one pipeline into a single draw call;
 * the uniforms below keep the exact names listed in the shader program definition.
 *
 * Materials:
 *   0 Liquid Glass  - refractive frosted backdrop, chromatic rim dispersion, flowing caustics
 *   1 Liquid Gold   - anisotropic 24k brushed/molten bands, warm bronze ambient occlusion
 *   2 Liquid Silver - chrome/platinum mercury waves, cool-white studio rim
 *   3 Diamond       - faceted crystalline interior, prismatic bevel dispersion, star glints
 */

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};
layout(std140) uniform SdfGlobals {
    vec2 uScreenSize;
    float uTime;
    float uIntensity;
    float uSoftness;
    float uBlur;
    int uHasBackdrop;
    int uDefaultMaterial;
};
uniform sampler2D uBackdrop;

in vec4 vColor;
in vec2 vLocal;
flat in ivec2 vSize;
flat in ivec2 vParams;
flat in vec3 vMeta;
flat in float vPackedRadii;
in vec2 vScreenUv;

out vec4 fragColor;

const vec3 GOLD_DEEP = vec3(0.235, 0.118, 0.020);
const vec3 GOLD_MID = vec3(0.86, 0.62, 0.16);
const vec3 GOLD_BRIGHT = vec3(1.00, 0.89, 0.56);
const vec3 SILVER_DEEP = vec3(0.055, 0.075, 0.105);
const vec3 SILVER_MID = vec3(0.52, 0.62, 0.74);
const vec3 SILVER_BRIGHT = vec3(0.95, 0.98, 1.00);

float sdRoundedBox(vec2 p, vec2 halfSize, vec4 radii) {
    // p is relative to the box centre. Local y grows downward, so p.y > 0 selects the
    // bottom corners. radii = (top-left, top-right, bottom-right, bottom-left).
    float top = (p.x > 0.0) ? radii.y : radii.x;
    float bottom = (p.x > 0.0) ? radii.z : radii.w;
    float r = (p.y > 0.0) ? bottom : top;
    r = min(r, min(halfSize.x, halfSize.y));
    vec2 q = abs(p) - halfSize + vec2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, vec2(0.0))) - r;
}

/**
 * Smooth outward bevel normal that stays valid across the full surface, not only within
 * one pixel of the edge: radial on rounded corners and corners, gently blended towards the
 * nearest edge deep inside. Drives the top-left key and bottom-right rim lighting.
 */
vec2 bevelNormal(vec2 p, vec2 halfSize, vec4 radii) {
    float top = (p.x > 0.0) ? radii.y : radii.x;
    float bottom = (p.x > 0.0) ? radii.z : radii.w;
    float r = min((p.y > 0.0) ? bottom : top, min(halfSize.x, halfSize.y));
    vec2 inner = max(halfSize - vec2(r), vec2(0.0001));
    vec2 q = p - clamp(p, -inner, inner);
    if (dot(q, q) > 0.000001) {
        return normalize(q);
    }
    vec2 edge = max(halfSize - abs(p), vec2(0.25));
    float sx = p.x < 0.0 ? -1.0 : 1.0;
    float sy = p.y < 0.0 ? -1.0 : 1.0;
    return normalize(vec2(sx / edge.x, sy / edge.y));
}

vec3 rainbow(float t) {
    return 0.5 + 0.5 * cos(6.2831853 * (vec3(0.0, 0.33, 0.67) + t));
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

/* ----------------------------- Liquid Glass ----------------------------- */

vec3 shadeGlass(vec2 p, vec2 uv, vec3 base, vec3 grad, float dist, float fresnel,
                float sheen, float time, vec3 backdrop, bool useBackdrop) {
    // Subtle caustic filaments drifting through the glass.
    float caus1 = sin(p.x * 0.085 + p.y * 0.055 + time * 0.75
            + sin(p.y * 0.043 - time * 0.52) * 2.2);
    float caus2 = sin(p.x * 0.061 - p.y * 0.094 - time * 0.61
            + cos(p.x * 0.038 + time * 0.44) * 1.8);
    float caustic = pow(clamp(0.5 + 0.5 * caus1 * caus2, 0.0, 1.0), 5.0);

    // Refractive backdrop sampling: warped by the bevel gradient and blur amount.
    vec2 refractUv = clamp(uv + grad * (0.0025 + 0.0090 * fresnel) * (0.35 + uBlur), 0.001, 0.999);
    vec3 refracted = backdrop;
    if (useBackdrop && uHasBackdrop != 0 && uBlur > 0.001) {
        // Chromatic rim dispersion: three slightly offset taps near the bevel.
        float disp = (0.0015 + 0.0045 * fresnel) * uBlur;
        float r = texture(uBackdrop, clamp(refractUv + vec2(disp, 0.0), 0.001, 0.999)).r;
        float g = texture(uBackdrop, refractUv).g;
        float b = texture(uBackdrop, clamp(refractUv - vec2(disp, 0.0), 0.001, 0.999)).b;
        vec3 split = vec3(r, g, b);
        float mixAmount = clamp(0.20 + 0.42 * (0.35 + uBlur) + 0.20 * fresnel, 0.0, 0.78);
        refracted = mix(refracted, split, clamp(uBlur * 0.85, 0.0, 1.0));
        base = mix(base, refracted * (0.85 + base * 0.35), mixAmount);
    }

    // Crisp directional key + bottom-right rim.
    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float spec = pow(key, 26.0) * 0.55 * sheen;

    vec3 color = base;
    color += vec3(0.42, 0.62, 0.86) * caustic * (0.10 + 0.22 * fresnel) * sheen;
    color += vec3(0.86, 0.95, 1.00) * fresnel * (0.16 + 0.22 * key) * sheen;
    color += vec3(0.74, 0.88, 1.00) * rim * fresnel * 0.18 * sheen;
    color += vec3(1.0) * spec;
    return color;
}

/* ------------------------------ Liquid Gold ----------------------------- */

vec3 shadeGold(vec2 p, vec2 local, vec2 size, vec3 base, vec3 grad, float dist,
               float fresnel, float sheen, float time) {
    // Anisotropic brushed/molten wave bands flowing across the surface.
    float flow = sin((p.x * 0.075 + p.y * 0.115) + time * 1.15
            + sin(p.y * 0.038 - time * 0.62) * 1.9 + sin(p.x * 0.026 + time * 0.31) * 1.1);
    float bands = 0.5 + 0.5 * sin((p.x - p.y) * 0.19 + flow * 2.3);
    float molten = pow(bands, 3.0);
    float brushed = 0.94 + 0.06 * sin(p.x * 1.7 + sin(p.y * 0.9 + time * 1.4));

    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float spec = pow(key, 18.0) * 0.85 * sheen + pow(molten, 8.0) * 0.30 * sheen;

    // Warm bronze ambient occlusion gathered towards the bottom-right corner.
    vec2 uv01 = clamp(local / max(size, vec2(1.0)), 0.0, 1.0);
    float ao = mix(0.62, 1.0, 1.0 - 0.55 * smoothstep(0.45, 1.0, uv01.y)
            - 0.35 * smoothstep(0.50, 1.0, uv01.x));

    vec3 goldTone = mix(GOLD_DEEP, GOLD_MID, 0.30 + 0.55 * molten + 0.20 * (1.0 - uv01.y));
    goldTone = mix(goldTone, GOLD_BRIGHT, clamp(0.18 + 0.50 * molten + 0.35 * key, 0.0, 1.0));
    // Respect the fill colour so dark glass cards become warm liquid bronze with molten
    // gold bands instead of flat bright gold, while bright accent fills glow 24k.
    vec3 metal = mix(base * 1.25 + GOLD_DEEP * 0.18, goldTone,
            clamp(0.42 + 0.34 * molten + 0.26 * key, 0.0, 0.94));

    vec3 color = metal * ao * brushed;
    color += GOLD_BRIGHT * fresnel * (0.26 + 0.30 * key) * sheen;
    color += vec3(1.00, 0.95, 0.78) * rim * fresnel * 0.28 * sheen;
    color += vec3(1.00, 0.98, 0.88) * spec;
    return color;
}

/* ----------------------------- Liquid Silver ---------------------------- */

vec3 shadeSilver(vec2 p, vec3 base, vec3 grad, float dist, float fresnel, float sheen,
                 float time) {
    // High-contrast liquid chrome with mercury wave distortion.
    float wave = sin(p.x * 0.065 + p.y * 0.045 + time * 0.95
            + sin(p.y * 0.055 + time * 0.53) * 2.4);
    float wave2 = sin(p.x * 0.135 - p.y * 0.085 - time * 0.71
            + cos(p.x * 0.031 + time * 0.37) * 1.7);
    float mercury = 0.5 + 0.5 * wave * wave2;

    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float studio = pow(clamp(0.5 + 0.5 * sin(p.y * 0.028 + wave * 1.3 + 0.55), 0.0, 1.0), 3.5);
    float spec = pow(key, 34.0) * 0.95 * sheen + pow(mercury, 12.0) * 0.22 * sheen;

    vec3 chromeTone = mix(SILVER_DEEP, SILVER_MID, clamp(0.22 + 0.72 * mercury + 0.30 * key, 0.0, 1.0));
    chromeTone = mix(chromeTone, SILVER_BRIGHT, clamp(0.10 + 0.55 * studio + 0.30 * mercury * mercury, 0.0, 1.0));
    // Blend the chrome over the fill colour so dark UI stays legible while bright fills
    // read as polished silver.
    vec3 chrome = mix(base * 1.30 + SILVER_DEEP * 0.12, chromeTone,
            clamp(0.40 + 0.30 * mercury + 0.26 * key, 0.0, 0.94));

    vec3 color = chrome;
    color += vec3(0.92, 0.97, 1.00) * fresnel * (0.28 + 0.34 * key) * sheen;
    color += vec3(0.86, 0.94, 1.00) * rim * fresnel * 0.34 * sheen;
    color += vec3(1.0) * spec;
    return color;
}

/* -------------------------------- Diamond ------------------------------- */

vec3 shadeDiamond(vec2 p, vec2 uv, vec3 base, vec3 grad, float dist, float fresnel,
                  float sheen, float time, vec3 backdrop, bool useBackdrop) {
    // Faceted crystalline interior: folded triangular facets with hard value steps.
    vec2 cell = floor(p / 18.0);
    vec2 localFacet = fract(p / 18.0);
    float side = step(0.5, fract((p.x + p.y) / 36.0));
    float facet = mix(localFacet.x + localFacet.y, 2.0 - localFacet.x - localFacet.y, side);
    float facetId = hash21(cell + vec2(side, side * 2.0));
    float facetShade = 0.55 + 0.45 * smoothstep(0.0, 1.0, facet) * (0.65 + 0.55 * facetId);

    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);

    // Prismatic spectral dispersion along the bevels.
    vec3 spectrum = rainbow((p.x + p.y) * 0.012 + facet * 0.45 + time * 0.055);
    float prismBand = pow(fresnel, 1.3) * (0.35 + 0.65 * clamp(0.5 + 0.5 * sin(p.x * 0.11 + p.y * 0.07 + time * 0.9), 0.0, 1.0));

    vec3 crystalTone = mix(vec3(0.52, 0.72, 0.92), vec3(0.88, 0.96, 1.00), facet * 0.55 + 0.25);
    crystalTone *= facetShade;
    // Dark fills keep a deep crystalline body with brighter facets; bright fills sparkle.
    vec3 crystal = mix(base * 1.40 + crystalTone * 0.32, crystalTone,
            clamp(0.30 + 0.28 * fresnel + 0.22 * facet, 0.0, 0.88));

    // Refractive backdrop glints inside the crystalline body.
    if (useBackdrop && uHasBackdrop != 0 && uBlur > 0.001) {
        vec2 refractUv = clamp(uv + grad * (0.003 + 0.008 * fresnel) * (0.4 + uBlur), 0.001, 0.999);
        vec3 back = texture(uBackdrop, refractUv).rgb;
        crystal = mix(crystal, back * 1.15 + base * 0.25, 0.26 + 0.22 * fresnel);
    }

    // Sharp star-glint sparkles: two crossing sparkle lattices that twinkle with time.
    vec2 sp = p * 0.16;
    float s1 = pow(max(0.0, 1.0 - abs(fract(sp.x + sin(sp.y * 1.7 + time) * 0.6) - 0.5) * 2.0), 18.0);
    float s2 = pow(max(0.0, 1.0 - abs(fract(sp.y + cos(sp.x * 1.3 - time * 0.8) * 0.6) - 0.5) * 2.0), 18.0);
    float twinkle = 0.5 + 0.5 * sin(time * 3.1 + floor(sp.x) * 2.7 + floor(sp.y) * 4.1);
    float glint = clamp((s1 + s2) * twinkle, 0.0, 1.0) * 0.65 * sheen;

    vec3 color = crystal;
    color += spectrum * prismBand * (0.42 + 0.28 * key) * sheen;
    color += vec3(0.94, 0.98, 1.00) * fresnel * (0.24 + 0.28 * key) * sheen;
    color += spectrum * rim * fresnel * 0.24 * sheen;
    color += vec3(1.0) * glint;
    color += vec3(1.0) * pow(key, 30.0) * 0.35 * sheen;
    return color;
}

/* ------------------------------ Border stroke --------------------------- */

vec3 shadeBorder(int material, vec3 base, vec3 grad, float fresnel, float sheen, float time) {
    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float sweep = 0.5 + 0.5 * sin((grad.x + grad.y) * 2.4 + time * 0.8);

    if (material == 0) {
        vec3 border = mix(base, vec3(0.86, 0.95, 1.00), 0.58);
        return border + vec3(0.72, 0.90, 1.00) * (0.18 + 0.42 * key) * sheen * (0.6 + 0.4 * fresnel);
    }
    if (material == 1) {
        vec3 border = mix(base, GOLD_BRIGHT, 0.68);
        float molten = pow(sweep, 3.0);
        return border * (0.86 + 0.30 * molten) + vec3(1.00, 0.97, 0.84) * (0.20 + 0.36 * key) * sheen;
    }
    if (material == 2) {
        vec3 border = mix(base, SILVER_BRIGHT, 0.72);
        return border * (0.84 + 0.32 * sweep) + vec3(0.92, 0.97, 1.00) * (0.22 + 0.40 * key) * sheen;
    }
    vec3 spectrum = rainbow((grad.x + grad.y) * 0.22 + time * 0.12);
    vec3 border = mix(base, vec3(0.94, 0.98, 1.00), 0.55) + spectrum * 0.42;
    return border + spectrum * (0.20 + 0.48 * key) * sheen + vec3(1.0) * rim * 0.18 * sheen;
}

void main() {
    vec2 uSize = vec2(vSize) * 0.25;
    vec2 halfSize = max(uSize * 0.5, vec2(0.0001));

    int packedRadii = int(vPackedRadii + 0.5);
    vec4 uRadii = vec4(
            float(packedRadii & 63),
            float((packedRadii >> 6) & 63),
            float((packedRadii >> 12) & 63),
            float((packedRadii >> 18) & 63)) * 0.5;
    float maxRadius = min(halfSize.x, halfSize.y);
    uRadii = clamp(uRadii, 0.0, maxRadius);

    float uBorderWidth = max(0.0, float(vParams.x) * 0.0625);

    vec2 p = vLocal - halfSize;
    float dist = sdRoundedBox(p, halfSize, uRadii);

    // Smooth bevel normal across the whole surface: radial on corners and directed towards
    // the nearest edge inside, so key/rim lighting spans the full 14px Fresnel band.
    vec2 grad = bevelNormal(p, halfSize, uRadii);

    // Sub-pixel vector anti-aliasing: never thinner than the shader softness.
    float aa = max(uSoftness, fwidth(dist));
    aa = max(aa * 0.72, 0.0001);

    // Per-element decoded material meta: x in {-1, -1/3, +1/3, +1} maps to 0..3.
    int uMaterial = clamp(int(floor((vMeta.x + 1.0) * 1.5 + 0.5)), 0, 3);
    float sheen = clamp((vMeta.y + 1.0) * 0.5, 0.0, 1.0) * max(uIntensity, 0.0);
    int flags = clamp(int(floor((vMeta.z + 1.0) * 4.0 + 0.5)), 0, 7);
    bool borderOnly = (flags & 1) != 0;
    bool wantsBackdrop = (flags & 2) != 0;

    float fresnel = pow(clamp(1.0 + dist / 14.0, 0.0, 1.0), 2.4);

    float fillCoverage = 1.0 - smoothstep(-aa, aa, dist);
    float borderMask = uBorderWidth > 0.0001
            ? smoothstep(-uBorderWidth - aa, -uBorderWidth + aa, dist) : 0.0;
    float coverage = (borderOnly && uBorderWidth > 0.0001)
            ? fillCoverage * borderMask : fillCoverage;
    float alpha = vColor.a * coverage;
    if (alpha <= 0.001) {
        discard;
    }

    vec3 backdrop = vec3(0.5);
    if (uHasBackdrop != 0 && wantsBackdrop) {
        backdrop = texture(uBackdrop, clamp(vScreenUv, 0.001, 0.999)).rgb;
    }

    vec3 base = vColor.rgb;
    vec3 surface;
    if (uMaterial == 1) {
        surface = shadeGold(p, vLocal, uSize, base, grad, dist, fresnel, sheen, uTime);
    } else if (uMaterial == 2) {
        surface = shadeSilver(p, base, grad, dist, fresnel, sheen, uTime);
    } else if (uMaterial == 3) {
        surface = shadeDiamond(p, vLocal, vScreenUv, base, grad, dist, fresnel, sheen, uTime,
                backdrop, wantsBackdrop);
    } else {
        surface = shadeGlass(p, vScreenUv, base, grad, dist, fresnel, sheen, uTime, backdrop,
                wantsBackdrop);
    }

    vec3 borderBase = borderOnly ? base : mix(vec3(0.86, 0.90, 0.98), base, 0.30);
    vec3 borderShaded = shadeBorder(uMaterial, borderBase, grad, fresnel, sheen, uTime);

    vec3 rgb;
    if (borderOnly) {
        rgb = borderShaded;
    } else if (uBorderWidth > 0.0001) {
        rgb = mix(surface, borderShaded, clamp(borderMask, 0.0, 1.0));
    } else {
        rgb = surface;
    }

    fragColor = vec4(rgb, alpha) * ColorModulator;
}
