#version 330

/*
 * Nova Premium Dual-Kawase backdrop downsample (pass 1 of 2).
 * Reads Minecraft's main colour buffer (the real GPU background) once with one centre
 * bilinear tap and four diagonal bilinear taps, and writes the half-resolution target.
 */

uniform sampler2D InSampler;

in vec2 vUv;

out vec4 fragColor;

void main() {
    vec2 sourceTexel = 1.0 / vec2(textureSize(InSampler, 0));
    vec2 tap = sourceTexel * 0.75;
    vec4 sum = texture(InSampler, vUv) * 4.0;
    sum += texture(InSampler, vUv + tap * vec2(-1.0, -1.0));
    sum += texture(InSampler, vUv + tap * vec2(1.0, -1.0));
    sum += texture(InSampler, vUv + tap * vec2(-1.0, 1.0));
    sum += texture(InSampler, vUv + tap * vec2(1.0, 1.0));
    fragColor = sum / 8.0;
}
