#version 150
uniform sampler2D Depth;
uniform vec2 Lens;
in vec2 at;
in vec3 light;
flat in float size;
out vec4 color;

float far(float d) {
    return Lens.y / (d * 2.0 - 1.0 + Lens.x);
}

void main() {
    float d = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
    float soft = 1.0;
    if (d < 1.0) {
        soft = clamp((far(d) - far(gl_FragCoord.z)) / clamp(size * 4.0, 0.5, 3.0), 0.0, 1.0);
        if (soft <= 0.0) discard;
    }
    float y = at.y * 0.5 + 0.5;
    // a hot thread with a halo, brightest at its head
    float g = (exp(-at.x * at.x * 16.0) + 0.16 * (1.0 - at.x * at.x)) * y * sqrt(y) * (1.0 - smoothstep(0.86, 1.0, y));
    color = vec4(light * g * soft, 0.0);
}
