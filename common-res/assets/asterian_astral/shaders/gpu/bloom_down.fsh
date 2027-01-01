#version 150
uniform sampler2D Scene;
uniform vec2 Texel;
uniform float First;
in vec2 uv;
out vec4 color;
vec3 at(float x, float y) {
    vec3 c = texture(Scene, uv + vec2(x, y) * Texel).rgb;
    if (First > 0.5) {
        c = min(c, vec3(60.0));
        float l = max(c.r, max(c.g, c.b));
        c *= max(0.0, l - 0.95) / max(l, 1.0e-4); // only what is brighter than white
        c /= 1.0 + 0.04 * l;
    }
    return c;
}
void main() {
    vec3 s = at(0, 0) * 0.125 + (at(-2, -2) + at(2, -2) + at(-2, 2) + at(2, 2)) * 0.03125
        + (at(-2, 0) + at(2, 0) + at(0, -2) + at(0, 2)) * 0.0625 + (at(-1, -1) + at(1, -1) + at(-1, 1) + at(1, 1)) * 0.125;
    color = vec4(max(s, vec3(0.0)), 1.0);
}
