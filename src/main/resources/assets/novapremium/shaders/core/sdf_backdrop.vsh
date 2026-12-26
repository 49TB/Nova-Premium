#version 330

/*
 * Nova Premium backdrop blur vertex shader.
 * One full-screen triangle generated from gl_VertexID: the Dual-Kawase passes need no
 * vertex buffer, no uniforms and no attributes (pipeline vertex format is EMPTY).
 */

out vec2 vUv;

void main() {
    vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
    vUv = uv;
}
