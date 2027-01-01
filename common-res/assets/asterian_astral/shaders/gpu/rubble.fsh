#version 150
uniform sampler2D Blocks;
in vec2 uv;
in vec4 tint;
in vec3 hot;
out vec4 color;
void main() {
    vec4 t = texture(Blocks, uv);
    if (t.a < 0.3) discard;
    float l = dot(t.rgb, vec3(0.3, 0.6, 0.1));
    color = vec4(t.rgb * tint.rgb + hot * (0.25 + 1.5 * l * l), 1.0);
}
