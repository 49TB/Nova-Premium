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
 *   0 Liquid Glass  - dark smoked-frosted base, white/violet specular rim, soft refraction
 *   1 Liquid Gold   - deep obsidian-gold panel, wide diagonal satin sheen, bright 24k rim
 *   2 Liquid Silver - deep obsidian-silver panel, wide diagonal satin sheen, mirror rim
 *   3 Diamond       - deep sapphire-slate crystal, smooth diagonal light beams, prism rim
 *
 * Panels (flag 4) always use the deep dark base for legibility and concentrate the bright
 * metal on the beveled rim and soft corner glints. Small accent shapes without the panel flag
 * keep their fill colour and only receive a smooth satin sheen and rim highlight.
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

const vec3 GLASS_SMOKED = vec3(10.0 / 255.0, 12.0 / 255.0, 18.0 / 255.0);
const vec3 GOLD_OBSIDIAN = vec3(0.09, 0.07, 0.04);
const vec3 GOLD_SATIN = vec3(0.34, 0.25, 0.11);
const vec3 GOLD_MID = vec3(0.86, 0.62, 0.16);
const vec3 GOLD_BRIGHT = vec3(1.00, 0.89, 0.56);
const vec3 SILVER_OBSIDIAN = vec3(0.055, 0.065, 0.085);
const vec3 SILVER_SATIN = vec3(0.29, 0.34, 0.41);
const vec3 SILVER_MID = vec3(0.52, 0.62, 0.74);
const vec3 SILVER_BRIGHT = vec3(0.95, 0.98, 1.00);
const vec3 SAPPHIRE_SLATE = vec3(0.07, 0.11, 0.17);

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

/** Soft radial glint anchored near a corner of the normalized local UV (0..1). */
float softGlint(vec2 uv, vec2 center, float spread) {
    vec2 d = (uv - center) * vec2(1.0, 1.7);
    return pow(clamp(1.0 - length(d) / spread, 0.0, 1.0), 4.0);
}

/* ----------------------------- Liquid Glass ----------------------------- */

vec3 shadeGlass(vec2 local, vec3 base, vec2 grad, float fresnel, float sheen, float time,
                vec3 backdrop, bool useBackdrop, bool panel) {
    // Subtle caustic filaments drifting through the glass, kept faint so the body stays calm.
    float caus1 = sin(local.x * 0.085 + local.y * 0.055 + time * 0.75
            + sin(local.y * 0.043 - time * 0.52) * 2.2);
    float caus2 = sin(local.x * 0.061 - local.y * 0.094 - time * 0.61
            + cos(local.x * 0.038 + time * 0.44) * 1.8);
    float caustic = pow(clamp(0.5 + 0.5 * caus1 * caus2, 0.0, 1.0), 5.0);

    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float topness = clamp(-grad.y, 0.0, 1.0);
    float bevel = pow(fresnel, 2.2);

    if (panel) {
        // Rich dark smoked-frosted base rgba(10, 12, 18, 0.82) so white text stays sharp even
        // over a very bright wallpaper.
        vec3 smoked = GLASS_SMOKED;
        if (useBackdrop && uHasBackdrop != 0 && uBlur > 0.001) {
            vec2 refractUv = clamp(vScreenUv
                    + grad * (0.0025 + 0.0080 * fresnel) * (0.35 + uBlur), 0.001, 0.999);
            float disp = (0.0015 + 0.0045 * fresnel) * uBlur;
            float r = texture(uBackdrop, clamp(refractUv + vec2(disp, 0.0), 0.001, 0.999)).r;
            float g = texture(uBackdrop, refractUv).g;
            float b = texture(uBackdrop, clamp(refractUv - vec2(disp, 0.0), 0.001, 0.999)).b;
            // Only a faint, dark-tinted refraction so the base keeps its contrast.
            float tintAmount = clamp(0.08 + 0.12 * uBlur, 0.0, 0.18);
            smoked = mix(smoked, vec3(r, g, b) * 0.42, tintAmount);
        }
        vec3 color = smoked;
        color += vec3(0.42, 0.62, 0.86) * caustic * 0.030 * sheen;
        // Subtle top-edge white specular rim with a soft violet falloff on the sides.
        color += mix(vec3(0.64, 0.54, 1.00), vec3(0.98, 0.99, 1.00), topness)
                * bevel * (0.12 + 0.24 * topness + 0.10 * key) * sheen;
        color += vec3(0.86, 0.93, 1.00) * rim * bevel * 0.09 * sheen;
        return color;
    }

    // Small glass controls (chips, switches, badges): keep the fill colour and add frost.
    vec3 color = base;
    if (useBackdrop && uHasBackdrop != 0 && uBlur > 0.001) {
        vec2 refractUv = clamp(vScreenUv
                + grad * (0.0025 + 0.0090 * fresnel) * (0.35 + uBlur), 0.001, 0.999);
        vec3 refracted = texture(uBackdrop, refractUv).rgb;
        color = mix(color, refracted * (0.75 + color * 0.35),
                clamp(0.14 + 0.24 * (0.35 + uBlur) + 0.12 * fresnel, 0.0, 0.42));
    }
    float spec = pow(key, 26.0) * 0.40 * sheen;
    color += vec3(0.42, 0.62, 0.86) * caustic * (0.05 + 0.14 * fresnel) * sheen;
    color += mix(vec3(0.64, 0.54, 1.00), vec3(0.90, 0.95, 1.00), topness) * fresnel * 0.18 * sheen;
    color += vec3(1.0) * spec;
    return color;
}

/* ------------------------------ Liquid Gold ----------------------------- */

vec3 shadeGold(vec2 local, vec2 size, vec3 base, vec2 grad, float fresnel, float sheen,
               float time, bool panel) {
    vec2 uv01 = clamp(local / max(size, vec2(1.0)), 0.0, 1.0);
    // Smooth, subtle, wide-angle diagonal satin gradient: no high-frequency stripes.
    float satin = smoothstep(0.0, 1.0,
            uv01.x * 0.6 + uv01.y * 0.4 + sin(time * 0.4) * 0.08);

    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float bevel = pow(fresnel, 1.8);

    if (panel) {
        // Deep dark obsidian-gold body: text drawn on top stays fully legible.
        vec3 body = mix(GOLD_OBSIDIAN, GOLD_SATIN, satin * 0.55);
        body = mix(body, base * 0.22, 0.12); // faint tint from the fill colour
        // Soft corner glints only; the bright 24k gold lives on the beveled rim.
        float glint = softGlint(uv01, vec2(0.08, 0.09), 0.24)
                + softGlint(uv01, vec2(0.92, 0.90), 0.22) * 0.6;
        body += GOLD_BRIGHT * glint * 0.14 * sheen;

        vec3 color = body;
        color += mix(GOLD_MID, GOLD_BRIGHT, key) * bevel * (0.26 + 0.42 * key) * sheen;
        color += vec3(1.00, 0.95, 0.78) * rim * bevel * 0.32 * sheen;
        return color;
    }

    // Small gold accents: keep the fill hue and use the smooth satin gradient.
    vec3 body = base * (0.72 + 0.34 * satin);
    body += GOLD_MID * satin * 0.12 * sheen;
    body += GOLD_BRIGHT * fresnel * (0.20 + 0.26 * key) * sheen;
    body += vec3(1.00, 0.95, 0.80) * pow(key, 22.0) * 0.38 * sheen;
    return body;
}

/* ----------------------------- Liquid Silver ---------------------------- */

vec3 shadeSilver(vec2 local, vec2 size, vec3 base, vec2 grad, float fresnel, float sheen,
                 float time, bool panel) {
    vec2 uv01 = clamp(local / max(size, vec2(1.0)), 0.0, 1.0);
    float satin = smoothstep(0.0, 1.0,
            uv01.x * 0.6 + uv01.y * 0.4 + sin(time * 0.4) * 0.08);

    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float bevel = pow(fresnel, 1.8);

    if (panel) {
        // Deep obsidian-silver body with the same wide satin sweep as Liquid Gold.
        vec3 body = mix(SILVER_OBSIDIAN, SILVER_SATIN, satin * 0.50);
        body = mix(body, base * 0.20, 0.12);
        float glint = softGlint(uv01, vec2(0.08, 0.09), 0.24)
                + softGlint(uv01, vec2(0.92, 0.90), 0.22) * 0.6;
        body += SILVER_BRIGHT * glint * 0.16 * sheen;

        vec3 color = body;
        color += mix(SILVER_MID, SILVER_BRIGHT, key) * bevel * (0.26 + 0.44 * key) * sheen;
        color += vec3(0.90, 0.96, 1.00) * rim * bevel * 0.34 * sheen;
        return color;
    }

    vec3 body = base * (0.72 + 0.34 * satin);
    body += SILVER_MID * satin * 0.12 * sheen;
    body += SILVER_BRIGHT * fresnel * (0.22 + 0.28 * key) * sheen;
    body += vec3(1.0) * pow(key, 26.0) * 0.40 * sheen;
    return body;
}

/* -------------------------------- Diamond ------------------------------- */

vec3 shadeDiamond(vec2 local, vec2 size, vec3 base, vec2 grad, float fresnel, float sheen,
                  float time, vec3 backdrop, bool useBackdrop, bool panel) {
    vec2 uv01 = clamp(local / max(size, vec2(1.0)), 0.0, 1.0);
    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float bevel = pow(fresnel, 1.9);

    // Smooth diagonal crystal light beams: broad, continuous and never tiled or gridded.
    float diag = uv01.x * 0.64 + uv01.y * 0.36;
    float drift = sin(time * 0.32) * 0.06;
    float beam1 = pow(clamp(0.5 + 0.5 * sin((diag * 1.45 + drift) * 6.2831853), 0.0, 1.0), 4.0);
    float crossDiag = uv01.x * -0.38 + uv01.y * 0.92;
    float beam2 = pow(clamp(0.5 + 0.5 * sin((crossDiag * 1.15 + 0.27 - drift * 0.8) * 6.2831853),
            0.0, 1.0), 6.0);
    float beam = clamp(beam1 * 0.70 + beam2 * 0.30, 0.0, 1.0);

    vec3 spectrum = rainbow(uv01.x * 0.38 + uv01.y * 0.26 + (grad.x - grad.y) * 0.10 + time * 0.05);
    float glint = softGlint(uv01, vec2(0.08, 0.09), 0.26)
            + softGlint(uv01, vec2(0.92, 0.90), 0.24) * 0.65;

    if (panel) {
        // Deep sapphire-slate glass base with soft diagonal beams inside the crystal.
        vec3 body = mix(SAPPHIRE_SLATE, vec3(0.15, 0.23, 0.34), beam * 0.52);
        body = mix(body, base * 0.18, 0.10);
        if (useBackdrop && uHasBackdrop != 0 && uBlur > 0.001) {
            vec2 refractUv = clamp(vScreenUv
                    + grad * (0.003 + 0.007 * fresnel) * (0.4 + uBlur), 0.001, 0.999);
            vec3 back = texture(uBackdrop, refractUv).rgb;
            body = mix(body, back * 0.36, clamp(0.08 + 0.10 * uBlur, 0.0, 0.16));
        }
        vec3 color = body;
        color += vec3(0.50, 0.72, 1.00) * beam * 0.10 * sheen;
        // Subtle prismatic highlights concentrated on the bevel and rim.
        color += spectrum * bevel * (0.24 + 0.22 * key) * sheen;
        color += vec3(0.88, 0.95, 1.00) * bevel * key * 0.42 * sheen;
        color += spectrum * rim * bevel * 0.22 * sheen;
        color += vec3(0.92, 0.97, 1.00) * glint * 0.18 * sheen;
        return color;
    }

    // Small crystal accents: keep the fill tint and add a soft prismatic bevel.
    vec3 body = base * (0.85 + 0.25 * beam);
    body += vec3(0.55, 0.75, 1.0) * beam * 0.09 * sheen;
    body += spectrum * fresnel * (0.18 + 0.18 * key) * sheen;
    body += vec3(0.95, 0.98, 1.0) * pow(key, 28.0) * 0.36 * sheen;
    return body;
}

/* ------------------------------ Border stroke --------------------------- */

vec3 shadeBorder(int material, vec3 base, vec2 grad, float sheen, float time) {
    float key = clamp(dot(grad, normalize(vec2(-0.65, -0.75))), 0.0, 1.0);
    float rim = clamp(dot(grad, normalize(vec2(0.70, 0.70))), 0.0, 1.0);
    float topness = clamp(-grad.y, 0.0, 1.0);
    float sweep = 0.5 + 0.5 * sin((grad.x + grad.y) * 1.4 + time * 0.55);

    if (material == 0) {
        // Subtle 1.0px white/violet specular rim: white along the top edge, violet elsewhere.
        vec3 rimTint = mix(vec3(0.68, 0.58, 0.98), vec3(0.98, 0.99, 1.00), topness);
        vec3 border = mix(base, rimTint, 0.62);
        return border + vec3(0.88, 0.92, 1.00) * (0.08 + 0.24 * key + 0.16 * topness) * sheen;
    }
    if (material == 1) {
        // Concentrated 24k gold rim with a slow, smooth sweep.
        vec3 border = mix(base, GOLD_BRIGHT, 0.74);
        return border * (0.90 + 0.18 * sweep) + vec3(1.00, 0.96, 0.82) * (0.14 + 0.34 * key) * sheen;
    }
    if (material == 2) {
        // Mirror silver rim with a cool studio highlight.
        vec3 border = mix(base, SILVER_BRIGHT, 0.76);
        return border * (0.90 + 0.16 * sweep) + vec3(0.92, 0.97, 1.00) * (0.16 + 0.38 * key) * sheen;
    }
    // Diamond: prismatic cut-crystal rim.
    vec3 spectrum = rainbow((grad.x + grad.y) * 0.20 + time * 0.10);
    vec3 border = mix(base, vec3(0.94, 0.98, 1.00), 0.58) + spectrum * 0.38;
    return border + spectrum * (0.18 + 0.42 * key) * sheen + vec3(1.0) * rim * 0.16 * sheen;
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
    bool panel = (flags & 4) != 0;

    float fresnel = pow(clamp(1.0 + dist / 14.0, 0.0, 1.0), 2.4);

    float fillCoverage = 1.0 - smoothstep(-aa, aa, dist);
    float borderMask = uBorderWidth > 0.0001
            ? smoothstep(-uBorderWidth - aa, -uBorderWidth + aa, dist) : 0.0;
    float coverage = (borderOnly && uBorderWidth > 0.0001)
            ? fillCoverage * borderMask : fillCoverage;
    float alpha = vColor.a * coverage;
    if (!borderOnly && panel) {
        // Panels use a deep, high-contrast base: Liquid Glass rgba(10, 12, 18, 0.82),
        // metals and diamond 0.88 at full fill strength. The base opacity scales smoothly
        // with the caller's alpha, so fades (splash bar) and custom HUD opacity still work
        // instead of snapping to an opaque floor.
        float panelAlpha = (uMaterial == 0) ? 0.82 : 0.88;
        float scaledAlpha = panelAlpha * clamp(vColor.a / 0.80, 0.0, 1.0);
        alpha = max(alpha, scaledAlpha * coverage);
    }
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
        surface = shadeGold(vLocal, uSize, base, grad, fresnel, sheen, uTime, panel);
    } else if (uMaterial == 2) {
        surface = shadeSilver(vLocal, uSize, base, grad, fresnel, sheen, uTime, panel);
    } else if (uMaterial == 3) {
        surface = shadeDiamond(vLocal, uSize, base, grad, fresnel, sheen, uTime,
                backdrop, wantsBackdrop, panel);
    } else {
        surface = shadeGlass(vLocal, base, grad, fresnel, sheen, uTime,
                backdrop, wantsBackdrop, panel);
    }

    vec3 borderBase = borderOnly ? base : mix(vec3(0.86, 0.90, 0.98), base, 0.30);
    vec3 borderShaded = shadeBorder(uMaterial, borderBase, grad, sheen, uTime);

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
