#version 150
uniform sampler2D Scene;
uniform vec2 Texel;
uniform float Gain;
in vec2 uv;
out vec4 color;
vec3 at(float x, float y) { return texture(Scene, uv + vec2(x, y) * Texel).rgb; }
void main() {
    vec3 s = at(0, 0) * 4.0 + (at(-1, 0) + at(1, 0) + at(0, -1) + at(0, 1)) * 2.0 + at(-1, -1) + at(1, -1) + at(-1, 1) + at(1, 1);
    color = vec4(s / 16.0 * Gain, 0.0);
}
