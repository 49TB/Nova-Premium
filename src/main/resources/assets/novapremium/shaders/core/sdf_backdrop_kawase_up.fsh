#version 330

/*
 * Nova Premium Dual-Kawase backdrop blur (pass 2 of 2).
 * Eight-tap tent blur over the half-resolution downsample target. V is flipped once here so
 * the final backdrop has v = 0 at the top of the screen, matching the SDF shader's
 * vScreenUv and Minecraft's texture convention.
 */

uniform sampler2D InSampler;

in vec2 vUv;

out vec4 fragColor;

void main() {
    vec2 uv = vec2(vUv.x, 1.0 - vUv.y);
    vec2 texel = 1.6 / vec2(textureSize(InSampler, 0));
    vec4 sum = texture(InSampler, uv + vec2(-texel.x * 2.0, 0.0));
    sum += texture(InSampler, uv + vec2(-texel.x, texel.y)) * 2.0;
    sum += texture(InSampler, uv + vec2(0.0, texel.y * 2.0));
    sum += texture(InSampler, uv + vec2(texel.x, texel.y)) * 2.0;
    sum += texture(InSampler, uv + vec2(texel.x * 2.0, 0.0));
    sum += texture(InSampler, uv + vec2(texel.x, -texel.y)) * 2.0;
    sum += texture(InSampler, uv + vec2(0.0, -texel.y * 2.0));
    sum += texture(InSampler, uv + vec2(-texel.x, -texel.y)) * 2.0;
    fragColor = sum / 12.0;
}
