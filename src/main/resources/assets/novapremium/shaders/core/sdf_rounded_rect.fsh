#version 330

/*
 * Nova Premium flagship SDF shader (v2.9.0).
 *
 * Every rounded rectangle is shaded from its exact signed distance field with real 3D
 * bevel surface normals, physically based GGX specular highlights, Schlick Fresnel and a
 * procedural studio environment map:
 *
 *   - flat interior: N = vec3(0, 0, 1) with a very subtle micro-ripple
 *   - outer 8px bevel: N = normalize(vec3(grad * sin(bevelAngle), cos(bevelAngle)))
 *   - view vector V = vec3(0, 0, 1), reflection R = reflect(-V, N), env = sampleEnvMap(R)
 *   - FLAG_GLOW quads use the same SDF with a smoothstep halo falloff for band-free bloom
 *
 * Text-bearing containers (FLAG_CONTAINER) always keep a deep, low-luminance smoked
 * obsidian interior (0.05, 0.06, 0.08) at 0.82..0.88 alpha. The sampled backdrop is
 * desaturated to 35% and dimmed to 35%, so busy wallpapers and vivid themes stay subtle
 * and every label keeps crisp contrast. Material luxury (24k gold, liquid silver, diamond
 * dispersion, glass Fresnel) is concentrated on the curved 3D bevel rims and on accent
 * fills (selected badges, active toggle pills, subtle hover highlights).
 *
 * Meta encoding (Normal attribute, normalized -1..1):
 *   x = material id (0..3), y = sheen gain (0..1), z = flags (0..15 at 0.125 steps)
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

/* Flag bits packed into vMeta.z (see SdfRenderer.FLAG_*). */
const int FLAG_BORDER_ONLY = 1;
const int FLAG_BACKDROP = 2;
const int FLAG_CONTAINER = 4;
const int FLAG_GLOW = 8;

const float PI = 3.14159265;
const float BEVEL_WIDTH = 8.0;

const vec3 VIEW_DIR = vec3(0.0, 0.0, 1.0);
const vec3 KEY_LIGHT = vec3(-0.5, -0.7, 0.8);
const vec3 RIM_LIGHT = vec3(0.6, 0.6, 0.5);
const vec3 KEY_COLOR = vec3(0.82, 0.92, 1.00);
const vec3 RIM_COLOR = vec3(0.72, 0.68, 1.00);

/* Deep, low-luminance container interiors: never flooded with bright color. */
const vec3 SMOKED_OBSIDIAN = vec3(0.05, 0.06, 0.08);
const vec3 ESPRESSO_OBSIDIAN = vec3(0.07, 0.05, 0.03);
const vec3 GUNMETAL_OBSIDIAN = vec3(0.06, 0.07, 0.09);
const vec3 SAPPHIRE_OBSIDIAN = vec3(0.05, 0.08, 0.12);

/* ------------------------------------------------------------------ geometry */

float sdRoundedBox(vec2 p, vec2 halfSize, vec4 radii) {
    float r = (p.x > 0.0) ? ((p.y > 0.0) ? radii.z : radii.y)
                          : ((p.y > 0.0) ? radii.w : radii.x);
    r = min(r, min(halfSize.x, halfSize.y));
    vec2 q = abs(p) - halfSize + vec2(r);
    return length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float cornerRadiusFor(vec2 p, vec2 halfSize, vec4 radii) {
    float top = (p.x > 0.0) ? radii.y : radii.x;
    float bottom = (p.x > 0.0) ? radii.z : radii.w;
    float r = (p.y > 0.0) ? bottom : top;
    return min(r, min(halfSize.x, halfSize.y));
}

/**
 * Analytic SDF gradient pointing outward. Used to curve the 3D bevel normal smoothly
 * along every straight side and every rounded corner.
 */
vec2 sdfGradient(vec2 p, vec2 halfSize, float r) {
    vec2 q = abs(p) - halfSize + vec2(r);
    vec2 d = max(q, vec2(0.0));
    if (d.x > 0.0001 || d.y > 0.0001) {
        vec2 side = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
        return normalize(side * d);
    }
    float dx = halfSize.x - abs(p.x);
    float dy = halfSize.y - abs(p.y);
    if (dx < dy) {
        return vec2(p.x < 0.0 ? -1.0 : 1.0, 0.0);
    }
    return vec2(0.0, p.y < 0.0 ? -1.0 : 1.0);
}

/* --------------------------------------------------- physically based lighting */

/**
 * Smooth procedural studio environment map: cool overhead softbox, dark floor and two
 * soft window panels matching the key and rim lights. Reads the reflection vector R.
 */
vec3 sampleEnvMap(vec3 R) {
    vec3 dir = normalize(R);
    float downward = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.14, 0.20, 0.32), vec3(0.025, 0.035, 0.065),
            smoothstep(0.0, 1.0, downward));
    // Bevel reflections point mostly sideways and slightly back (R.z <= 0), so the two
    // studio softboxes are evaluated with |dir.z| to stay visible on curved 3D rims.
    vec3 softDir = vec3(dir.x, dir.y, abs(dir.z));
    float keyBox = pow(max(dot(softDir, normalize(KEY_LIGHT)), 0.0), 6.0);
    float rimBox = pow(max(dot(softDir, normalize(RIM_LIGHT)), 0.0), 5.0);
    float horizon = pow(1.0 - abs(dir.z), 5.0);
    return base
            + vec3(0.80, 0.90, 1.00) * keyBox * 1.20
            + vec3(0.70, 0.64, 1.00) * rimBox * 0.55
            + vec3(0.32, 0.42, 0.58) * horizon * 0.10;
}

vec3 fresnelSchlick(vec3 F0, float cosTheta) {
    return F0 + (vec3(1.0) - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
}

float ggxDistribution(float NdH, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float denom = NdH * NdH * (a2 - 1.0) + 1.0;
    return a2 / max(PI * denom * denom, 0.0001);
}

/** Cook-Torrance GGX specular term (Trowbridge-Reitz NDF, Smith-Schlick G, Fresnel). */
vec3 ggxSpecular(vec3 N, vec3 V, vec3 L, vec3 F0, float roughness, vec3 lightColor) {
    vec3 lightDir = normalize(L);
    float NdL = max(dot(N, lightDir), 0.0);
    float NdV = max(dot(N, V), 0.0001);
    if (NdL <= 0.0) {
        return vec3(0.0);
    }
    vec3 H = normalize(V + lightDir);
    float NdH = max(dot(N, H), 0.0);
    float VdH = max(dot(V, H), 0.0);
    float D = ggxDistribution(NdH, roughness);
    float k = (roughness + 1.0) * (roughness + 1.0) / 8.0;
    float Gv = NdV / (NdV * (1.0 - k) + k);
    float Gl = NdL / (NdL * (1.0 - k) + k);
    vec3 F = fresnelSchlick(F0, VdH);
    vec3 spec = (D * Gv * Gl) * F / max(4.0 * NdV * NdL, 0.001);
    return min(spec, vec3(2.5)) * NdL * lightColor;
}

/* ------------------------------------------------------------ backdrop glass */

vec3 backdropAt(vec2 uv) {
    return texture(uBackdrop, clamp(uv, 0.001, 0.999)).rgb;
}

/**
 * Refracts the real half-resolution Dual-Kawase backdrop along N.xy with a per-channel
 * chromatic offset, then desaturates to 35% and dims to 35% so busy wallpapers and worlds
 * stay subtle and readable through the frosted glass.
 */
vec3 refractBackdrop(vec2 uv, vec3 N, float spread) {
    if (uHasBackdrop == 0) {
        return vec3(0.0);
    }
    vec2 offset = N.xy * spread * (0.5 + clamp(uBlur, 0.0, 1.0));
    vec3 bg = vec3(backdropAt(uv + offset).r, backdropAt(uv).g, backdropAt(uv - offset).b);
    float luma = dot(bg, vec3(0.299, 0.587, 0.114));
    bg = mix(vec3(luma), bg, 0.35);
    return bg * 0.35;
}

/* -------------------------------------------------------------- materials */

/* Liquid Glass (0): chromatic refraction over smoked glass, white/violet bevel. */
vec3 shadeGlass(vec3 base, vec3 N, vec3 V, vec3 env, vec2 screenUv, float NdV,
                float bevelBand, float richness, float sheen, bool container,
                bool wantsBackdrop) {
    vec3 F0 = vec3(0.06, 0.07, 0.10);
    vec3 F = fresnelSchlick(F0, NdV);
    vec3 color;
    if (container) {
        // Deep smoked obsidian glass interior; refracted backdrop stays dim/desaturated.
        vec3 smoked = SMOKED_OBSIDIAN + base * 0.03;
        float caus1 = sin(vLocal.x * 0.085 + vLocal.y * 0.055 + uTime * 0.75
                + sin(vLocal.y * 0.043 - uTime * 0.52) * 2.2);
        float caus2 = sin(vLocal.x * 0.061 - vLocal.y * 0.094 - uTime * 0.61
                + cos(vLocal.x * 0.038 + uTime * 0.44) * 1.8);
        float caustic = pow(clamp(0.5 + 0.5 * caus1 * caus2, 0.0, 1.0), 5.0);
        color = smoked;
        if (uHasBackdrop != 0) {
            vec3 bg = refractBackdrop(screenUv, N, 0.02);
            color = mix(color, bg, 0.58);
        }
        color += vec3(0.42, 0.62, 0.86) * caustic * bevelBand * 0.20 * sheen;
        // Faint env sheen on the interior, full Fresnel reflection on the 8px bevel.
        color += env * F * (0.14 + 0.86 * bevelBand) * (0.45 + 0.15 * sheen);
        color += mix(vec3(0.86, 0.94, 1.00), vec3(0.72, 0.62, 1.00), 0.45)
                * F * bevelBand * 0.55 * sheen;
    } else {
        // Accent fills (toggles, badges, chips, subtle fills) keep their chosen colour as
        // the interior; the glass response builds up on the outer bevel and bright rims.
        color = base;
        if (wantsBackdrop && uHasBackdrop != 0) {
            color = mix(color, refractBackdrop(screenUv, N, 0.02) + base * 0.20, 0.40);
        }
        color += env * F * (0.10 + 0.90 * bevelBand) * 0.45 * sheen;
        color += mix(vec3(0.86, 0.94, 1.00), vec3(0.72, 0.62, 1.00), 0.45)
                * F * bevelBand * 0.70 * sheen;
    }
    vec3 spec = ggxSpecular(N, V, KEY_LIGHT, F0, 0.10, KEY_COLOR)
            + ggxSpecular(N, V, RIM_LIGHT, F0, 0.14, RIM_COLOR);
    color += spec * (0.55 + 0.45 * bevelBand) * sheen;
    return color;
}

/* Liquid Gold (1): conductor F0 = (1.0, 0.78, 0.34) over espresso obsidian. */
vec3 shadeGold(vec3 base, vec3 N, vec3 V, vec3 env, float NdV, float bevelBand,
               float richness, float sheen, bool container) {
    vec3 F0 = vec3(1.00, 0.78, 0.34);
    vec3 F = fresnelSchlick(F0, NdV);
    vec3 color;
    if (container) {
        color = ESPRESSO_OBSIDIAN + base * 0.03;
        float satin = 0.5 + 0.5 * sin(vLocal.x * 0.018 + vLocal.y * 0.024 + uTime * 0.35);
        color += vec3(0.050, 0.034, 0.014) * satin;
        // Gold conductor reflection: restrained interior, full mirror-gold bevel.
        color += env * F * (0.10 + 0.90 * bevelBand) * (0.40 + 0.25 * sheen);
        color += F0 * bevelBand * 0.10 * sheen;
    } else {
        // Accent surfaces stay close to the picked colour, take a small warm tint and keep
        // the mirror-gold response concentrated on the bevel.
        vec3 goldTone = F0 * (0.30 + 0.50 * max(env.g, env.b)) + env * 0.30;
        color = mix(base, goldTone, 0.10 + 0.14 * richness + 0.16 * bevelBand);
        color += env * F * (0.10 + 0.90 * bevelBand) * 0.45 * sheen;
    }
    vec3 spec = ggxSpecular(N, V, KEY_LIGHT, F0, 0.20, KEY_COLOR)
            + ggxSpecular(N, V, RIM_LIGHT, F0, 0.24, RIM_COLOR);
    color += spec * (0.55 + 0.45 * bevelBand) * sheen;
    return color;
}

/* Liquid Silver (2): conductor F0 = (0.92, 0.94, 0.97) over gunmetal obsidian. */
vec3 shadeSilver(vec3 base, vec3 N, vec3 V, vec3 env, float NdV, float bevelBand,
                 float richness, float sheen, bool container) {
    vec3 F0 = vec3(0.92, 0.94, 0.97);
    vec3 F = fresnelSchlick(F0, NdV);
    vec3 color;
    if (container) {
        color = GUNMETAL_OBSIDIAN + base * 0.03;
        float satin = 0.5 + 0.5 * sin(vLocal.x * 0.014 + vLocal.y * 0.026 - uTime * 0.30);
        color += vec3(0.030, 0.036, 0.046) * satin;
        color += env * F * (0.11 + 0.89 * bevelBand) * (0.40 + 0.25 * sheen);
        color += F0 * bevelBand * 0.08 * sheen;
    } else {
        vec3 chromeTone = F0 * (0.30 + 0.42 * max(env.b, env.g)) + env * 0.34;
        color = mix(base, chromeTone, 0.08 + 0.12 * richness + 0.16 * bevelBand);
        color += env * F * (0.10 + 0.90 * bevelBand) * 0.42 * sheen;
    }
    vec3 spec = ggxSpecular(N, V, KEY_LIGHT, F0, 0.16, KEY_COLOR)
            + ggxSpecular(N, V, RIM_LIGHT, F0, 0.20, RIM_COLOR);
    color += spec * (0.55 + 0.45 * bevelBand) * sheen;
    return color;
}

/* Diamond (3): IOR 2.417 bevel refraction, prism dispersion and rim star glints. */
vec3 shadeDiamond(vec3 base, vec3 N, vec3 V, vec3 env, vec2 screenUv, float NdV,
                  float bevelBand, float inset, float richness, float sheen,
                  bool container, bool wantsBackdrop) {
    const float IOR = 2.417;
    vec3 F0 = vec3(0.17, 0.19, 0.25);
    vec3 F = fresnelSchlick(F0, NdV);
    vec3 prismColor = 0.5 + 0.5 * cos(6.2831853 * (vec3(0.0, 0.33, 0.67)
            + (vLocal.x + vLocal.y) * 0.005 + inset * 0.12 + uTime * 0.035));
    vec3 color;
    if (container) {
        color = SAPPHIRE_OBSIDIAN + base * 0.03;
        if (uHasBackdrop != 0) {
            vec3 bg = refractBackdrop(screenUv, N, 0.02 * (IOR / 1.5));
            color = mix(color, bg, 0.56);
        }
        color += vec3(0.06, 0.10, 0.16) * bevelBand * 0.35;
        color += env * F * (0.14 + 0.86 * bevelBand) * (0.45 + 0.25 * sheen);
        color += prismColor * bevelBand * (0.16 + 0.16 * NdV) * sheen;
    } else {
        color = base;
        if (wantsBackdrop && uHasBackdrop != 0) {
            vec3 bg = refractBackdrop(screenUv, N, 0.02 * (IOR / 1.5));
            color = mix(color, bg + base * 0.25, 0.42);
        }
        color += vec3(0.08, 0.14, 0.22) * (0.06 + 0.94 * bevelBand)
                * (0.30 + 0.30 * richness);
        color += env * F * (0.10 + 0.90 * bevelBand) * 0.50 * sheen;
        color += prismColor * bevelBand * (0.16 + 0.34 * richness) * 0.55 * sheen;
    }
    // Sparse diamond fire: only a few cells along the curved rim carry a tiny twinkling
    // four-point star, so the surface never shows a repeating grid or bright stripes.
    vec2 fireCell = floor(vLocal / 56.0);
    vec2 fireLocal = fract(vLocal / 56.0) - 0.5;
    float fireSeed = fract(sin(dot(fireCell, vec2(127.1, 311.7))) * 43758.5453);
    float fireMask = smoothstep(0.55, 0.85, fireSeed) * bevelBand * bevelBand;
    float twinkle = 0.55 + 0.45 * sin(uTime * 2.3 + fireSeed * 41.0);
    float star = exp(-abs(fireLocal.x) * 36.0) * exp(-abs(fireLocal.y) * 7.0)
            + exp(-abs(fireLocal.y) * 36.0) * exp(-abs(fireLocal.x) * 7.0);
    color += vec3(0.92, 0.97, 1.00) * clamp(star * fireMask * twinkle, 0.0, 1.0)
            * 1.20 * sheen;
    vec3 spec = ggxSpecular(N, V, KEY_LIGHT, F0, 0.08, KEY_COLOR)
            + ggxSpecular(N, V, RIM_LIGHT, F0, 0.12, RIM_COLOR);
    color += (spec + env * F * 0.35) * (0.55 + 0.45 * bevelBand) * sheen;
    return color;
}

/* ----------------------------------------------------- hairline border strokes */

vec3 materialF0(int materialId, vec3 base) {
    if (materialId == 1) {
        return vec3(1.00, 0.78, 0.34);
    }
    if (materialId == 2) {
        return vec3(0.92, 0.94, 0.97);
    }
    if (materialId == 3) {
        return vec3(0.17, 0.19, 0.25);
    }
    return vec3(0.06, 0.07, 0.10);
}

void shadeBorder(vec3 base, vec3 edgeNormal, vec3 tangent, int materialId, float NdV,
                 float inset, float sheen, out vec3 outColor, out float outAlpha) {
    vec3 V = VIEW_DIR;
    vec3 N = normalize(edgeNormal);
    vec3 F0 = materialF0(materialId, base);
    float matF0Light = materialId == 3 ? 0.19 : 0.95;
    F0 = F0 + (base * matF0Light - F0) * 0.30;
    vec3 F = fresnelSchlick(F0, NdV);
    vec3 R = reflect(-V, N);
    vec3 env = sampleEnvMap(R);
    vec3 spec = ggxSpecular(N, V, KEY_LIGHT, F0, 0.14, KEY_COLOR)
            + ggxSpecular(N, V, RIM_LIGHT, F0, 0.18, RIM_COLOR);

    // Subtle travelling glint that rides along each edge's real length instead of
    // flashing the whole border at once.
    float along = dot(tangent, vec3(vLocal, 0.0));
    float travel = fract(along * 0.011 - uTime * 0.085);
    float glintOffset = (travel - 0.5) * 12.0;
    float pulse = exp(-glintOffset * glintOffset);

    vec3 color = base;
    if (materialId == 1) {
        color = mix(base, F0 * (0.55 + 0.45 * env.g) + env * 0.45, 0.45);
    } else if (materialId == 2) {
        color = mix(base, F0 * (0.55 + 0.45 * env.b) + env * 0.45, 0.45);
    } else if (materialId == 3) {
        vec3 prism = 0.5 + 0.5 * cos(6.2831853 * (vec3(0.0, 0.33, 0.67)
                + (tangent.x + tangent.y) * 0.006 + inset * 0.10 + uTime * 0.04));
        color = mix(base, prism * 0.9 + env * 0.35, 0.35);
    } else {
        color = mix(base, vec3(0.85, 0.92, 1.0) + base * 0.4, 0.35);
    }
    color += env * F * 0.90 * (0.40 + 0.60 * sheen);
    color += spec * 1.10 * (0.40 + 0.60 * sheen);
    color += vec3(1.0) * pulse * 0.32 * (0.35 + 0.65 * sheen);

    float fade = 1.0 - smoothstep(3.5, 6.5, inset);
    outColor = mix(base, color, fade);
    outAlpha = clamp(vColor.a * (0.35 + 0.65 * fade), 0.0, 1.0);
}

/* -------------------------------------------------------------------- main */

void main() {
    vec2 halfSize = (vec2(vSize) * 0.25) * 0.5;
    if (halfSize.x < 0.01 || halfSize.y < 0.01) {
        discard;
    }
    vec2 p = vLocal - halfSize;
    int radiiPacked = int(vPackedRadii + 0.5);
    vec4 radii = vec4(float(radiiPacked & 63), float((radiiPacked >> 6) & 63),
            float((radiiPacked >> 12) & 63), float((radiiPacked >> 18) & 63)) * 0.5;
    float dist = sdRoundedBox(p, halfSize, radii);

    // Analytic anti-aliasing at the true silhouette, driven by the frame softness uniform.
    float aa = max(uSoftness, 0.3);
    float coverage = 1.0 - smoothstep(-aa, aa, dist);

    // Flags are encoded at 0.125 steps in the normalized -1..1 meta channel.
    int flags = clamp(int(floor((vMeta.z + 1.0) * 8.0 + 0.5)), 0, 15);
    bool borderOnly = (flags & FLAG_BORDER_ONLY) != 0;
    bool wantsBackdrop = (flags & FLAG_BACKDROP) != 0;
    bool container = (flags & FLAG_CONTAINER) != 0 && !borderOnly;

    int materialId = clamp(int(floor((vMeta.x + 1.0) * 1.5 + 0.5)), 0, 3);
    float sheen = clamp((vMeta.y + 1.0) * 0.5, 0.0, 1.0) * clamp(uIntensity, 0.0, 2.0);
    float thickness = max(1.0, float(vParams.x) / 16.0);

    vec3 base = vColor.rgb;
    float baseAlpha = vColor.a;
    float baseLuma = dot(base, vec3(0.299, 0.587, 0.114));
    float baseChroma = max(max(base.r, base.g), base.b) - min(min(base.r, base.g), base.b);
    float richness = clamp(baseLuma * 0.85 + baseChroma * 0.65, 0.0, 1.0);

    // Soft halo: the quad is the shape expanded by `spread`; the original boundary sits at
    // dist = -spread and the outer edge at dist = 0. A smoothstep falloff gives a band-free
    // bloom from full strength at the shape to zero at the outer edge in one draw.
    if ((flags & FLAG_GLOW) != 0) {
        float spread = max(1.0, float(vParams.y) / 4.0);
        float t = clamp(-dist / spread, 0.0, 1.0);
        float falloff = t * t * (3.0 - 2.0 * t);
        float alpha = baseAlpha * falloff * coverage;
        if (alpha < 0.002) {
            discard;
        }
        fragColor = vec4(base, alpha) * ColorModulator;
        return;
    }

    // True 3D bevel normals: flat interior with subtle micro-ripple, smoothly curving
    // across the outer 8px bevel along the SDF gradient. inset = distance inward from edge.
    float inset = -dist;
    float bevelT = clamp(inset / BEVEL_WIDTH, 0.0, 1.0);
    float bevelAngle = (1.0 - bevelT) * (PI * 0.5);
    float cornerR = cornerRadiusFor(p, halfSize, radii);
    vec2 grad = sdfGradient(p, halfSize, cornerR);
    float ripple = sin(vLocal.x * 0.11 + uTime * 0.9) + sin(vLocal.y * 0.13 - uTime * 0.7);
    vec3 flatNormal = normalize(vec3(grad * sin(ripple * 0.010), 1.0));
    vec3 normal = normalize(vec3(grad * sin(bevelAngle), cos(bevelAngle)));
    vec3 N = normalize(mix(flatNormal, normal, smoothstep(0.0, 0.10, 1.0 - bevelT)));
    float bevelBand = pow(1.0 - smoothstep(0.0, 1.0, bevelT), 1.35);

    vec3 V = VIEW_DIR;
    float NdV = clamp(dot(N, V), 0.0, 1.0);
    vec3 R = reflect(-V, N);
    vec3 env = sampleEnvMap(R);

    /* Border-only strokes: material hairline driven by its edge normal. */
    if (borderOnly) {
        float borderMask = 1.0 - smoothstep(thickness - 0.6, thickness + 0.4, inset);
        float borderAlpha = baseAlpha * borderMask * coverage;
        if (borderAlpha < 0.004) {
            discard;
        }
        vec3 tangent;
        if (abs(grad.x) > abs(grad.y)) {
            tangent = vec3(0.0, 1.0, 0.0);
        } else {
            tangent = vec3(1.0, 0.0, 0.0);
        }
        vec3 edgeNormal = normalize(vec3(grad * 0.72, 0.69));
        vec3 outColor;
        float outAlpha;
        shadeBorder(base, edgeNormal, tangent, materialId, NdV, inset, sheen,
                outColor, outAlpha);
        // Soft highlight shoulder: sub-1.0 colours (obsidian base, refracted backdrop) pass
        // through untouched; only over-bright specular peaks are folded down.
        vec3 over = max(outColor - 1.0, 0.0);
        vec3 rgb = max(min(outColor, vec3(1.0)) + over * 0.35, 0.0);
        fragColor = vec4(rgb, outAlpha * borderMask) * ColorModulator;
        return;
    }

    if (coverage < 0.004) {
        discard;
    }

    float borderWidth = clamp(thickness, 0.0, 32.0);
    // Screen-space fragment UV, used by glass and diamond to refract the blurred backdrop.
    vec2 screenUv = vScreenUv;

    /* Interior fill: material-specific shading, with luxury on the bevel and accents. */
    vec3 fillColor;
    if (materialId == 1) {
        fillColor = shadeGold(base, N, V, env, NdV, bevelBand, richness, sheen, container);
    } else if (materialId == 2) {
        fillColor = shadeSilver(base, N, V, env, NdV, bevelBand, richness, sheen, container);
    } else if (materialId == 3) {
        fillColor = shadeDiamond(base, N, V, env, screenUv, NdV, bevelBand, inset, richness,
                sheen, container, wantsBackdrop);
    } else {
        fillColor = shadeGlass(base, N, V, env, screenUv, NdV, bevelBand, richness, sheen,
                container, wantsBackdrop);
    }

    /* Inner border ring: material hairline lighting blended into the outer rim. */
    if (borderWidth > 0.05) {
        float ringBlend = 1.0 - smoothstep(borderWidth - 0.5, borderWidth + 0.9, inset);
        if (ringBlend > 0.001) {
            vec3 tangent;
            if (abs(grad.x) > abs(grad.y)) {
                tangent = vec3(0.0, 1.0, 0.0);
            } else {
                tangent = vec3(1.0, 0.0, 0.0);
            }
            vec3 edgeNormal = normalize(vec3(grad * 0.72, 0.69));
            vec3 ringColor;
            float ringAlpha;
            shadeBorder(base, edgeNormal, tangent, materialId, NdV, inset, sheen,
                    ringColor, ringAlpha);
            fillColor = mix(fillColor, ringColor, ringBlend * 0.68);
        }
    }

    float fillAlpha = baseAlpha;
    if (container) {
        // Text-bearing containers never go above 0.82..0.88 alpha and always keep the
        // deep smoked-obsidian interior tone regardless of the accent fill color.
        fillAlpha = clamp(fillAlpha, 0.82, 0.88);
    }

    // Soft highlight shoulder: sub-1.0 colours (obsidian base, backdrop, bevel ambient) pass
    // through untouched; only over-bright specular peaks are folded toward 1.35.
    vec3 over = max(fillColor - 1.0, 0.0);
    vec3 rgb = max(min(fillColor, vec3(1.0)) + over * 0.35, vec3(0.0));

    float alpha = fillAlpha * coverage;
    fragColor = vec4(rgb, alpha) * ColorModulator;
}
