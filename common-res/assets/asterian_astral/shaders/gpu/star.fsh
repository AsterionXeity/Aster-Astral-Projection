#version 150
// A star close by: a boiling surface, its corona, arcs of fire off its edge
uniform float R;
uniform vec3 Hot;
uniform vec3 Warm;
uniform vec3 Cold;
uniform float Power;
uniform float Seed;
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl
void main() {
    vec3 scene = texture(Scene, uv).rgb, rd = look(uv);
    float far = room(uv), b = dot(At, rd), d2 = dot(At, At) - b * b, r = sqrt(max(d2, 0.0)) / R;
    color = vec4(scene, 1.0);
    if (Power <= 0.0 || b < 0.0 || r > 9.0) return;
    float away = length(At);
    if (far < away - R) return;
    float t = Time * 0.55;
    vec3 c = scene;
    // the corona, in rays that shift
    vec3 near = (rd * b - At) / (R * max(r, 0.001));
    float ray = fbm3(near * 3.1 + vec3(0.0, t * 0.6, Seed)) * 0.7 + fbm3(near * 9.0 - vec3(t * 0.9, 0.0, Seed)) * 0.5;
    float x = max(r - 1.0, 0.0), cor = exp(-x * (2.6 - 1.7 * ray)) * (0.35 + ray) + 0.035 * exp(-x * 0.55);
    float loop1 = smoothstep(0.62, 0.9, fbm3(near * 5.0 + vec3(t, Seed, 0.0))) * exp(-abs(r - 1.12) * 16.0) * 3.0;
    c += (mix(Warm, Hot, exp(-x * 3.0)) * cor * 1.25 + Hot * loop1) * Power * (1.0 - smoothstep(6.0, 9.0, r));
    if (r < 1.0) {
        vec3 n = (rd * (b - sqrt(R * R - d2)) - At) / R;
        float mu = max(0.0, -dot(n, rd));
        vec3 q = n * 3.4 + Seed;
        float w = fbm3(q + vec3(t * 0.4)), g = fbm3(q * 2.3 + w * 2.2 - vec3(0.0, t * 0.7, 0.0)), cell = fbm3(q * 6.0 + g * 1.6 + t * 0.5);
        float heat = 0.35 + 0.9 * g + 0.5 * cell - 0.25 * (1.0 - mu);
        vec3 s = mix(Cold, Warm, smoothstep(0.35, 0.75, heat));
        s = mix(s, Hot, smoothstep(0.65, 1.1, heat));
        s = mix(s, vec3(1.3), smoothstep(1.0, 1.35, heat));
        s *= 0.8 + 3.0 * heat * heat;
        s += Hot * pow(1.0 - mu, 3.0) * 3.0;
        c = mix(c, s * Power, smoothstep(1.0, 0.985, r) * smoothstep(0.0, 0.25, Power));
    }
    color = vec4(c, 1.0);
}
