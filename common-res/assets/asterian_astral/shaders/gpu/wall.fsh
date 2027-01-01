#version 150
// The end coming on: a wall of fire and light as high as the sky, standing in a ring that runs outward, and the pillar it came from
uniform float R;
uniform float High;
uniform float Power;
uniform float Core;   // the pillar in the middle
uniform float Thick;
uniform vec3 Hot;
uniform vec3 Warm;
uniform vec3 Cold;
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl
void main() {
    vec3 scene = texture(Scene, uv).rgb, rd = look(uv);
    float far = room(uv), left = 1.0, a = max(dot(rd.xz, rd.xz), 1.0e-6), b = dot(rd.xz, At.xz), jit = grain(gl_FragCoord.xy);
    vec3 sum = vec3(0.0);
    const int N = 9;
    // near side and far side, each in layers from the front back; whichever the ray comes to first is gone through first
    for (int side = 0; side < 2; side++) {
        for (int i = 0; i < N; i++) {
            float f = (float(side == 0 ? i : N - 1 - i) + jit) / float(N), r = R - f * Thick;
            if (r <= 0.0) continue;
            float q = b * b - a * (dot(At.xz, At.xz) - r * r);
            if (q <= 0.0) continue;
            float t = (b + (side == 0 ? -sqrt(q) : sqrt(q))) / a;
            if (t <= 0.0 || t > far) continue;
            vec3 p = rd * t - At;
            float h = p.y / High;
            if (h > 1.0 || h < -1.2) continue;
            float up = max(h, 0.0);
            vec3 s = vec3(p.x, p.y - Time * 55.0, p.z) * 0.021;
            s.xz *= 1.7;
            float n = fbm3(s + n3(s * 2.1) * 0.9);
            float tall = 0.45 + 0.75 * n3(vec3(p.x * 0.012, Time * 0.35, p.z * 0.012));
            float d = smoothstep(0.34 + 0.35 * up, 0.72, n + 0.25 * (1.0 - up)) * (1.0 - smoothstep(tall * 0.55, tall, up));
            float heat = clamp((1.15 - f) * (1.2 - up * 1.3) + (n - 0.5) * 1.8, 0.0, 1.5);
            vec3 c = mix(Cold * 0.5, Warm * 1.2, smoothstep(0.1, 0.55, heat));
            c = mix(c, Hot * 1.6, smoothstep(0.45, 0.95, heat));
            c = mix(c, vec3(2.8), smoothstep(1.05, 1.45, heat));
            // the foot of it burns white
            c += vec3(1.4, 1.4, 2.0) * exp(-up * High / 9.0) * (1.0 - f);
            float k = (1.0 - exp(-d * 0.62)) * smoothstep(0.0, 6.0, far - t);
            sum += left * k * c;
            left *= 1.0 - k * 0.8;
        }
    }
    if (Core > 0.0) {
        float t = b / a, w = 7.0 + 0.10 * R;
        vec3 p = rd * t - At;
        if (t > 0.0 && t < far) {
            float x = length(p.xz) / w, h = clamp(p.y / 600.0, 0.0, 1.0);
            float run = fbm3(vec3(p.x / w, p.y * 0.012 - Time * 3.0, p.z / w));
            sum += left * Core * ((vec3(1.0) * exp(-x * x * 9.0) * 4.0 + Hot * exp(-x * x * 2.2) * (0.5 + 2.2 * run)) + Warm * exp(-x * 1.7) * 0.5) * (1.0 - h * 0.6);
        }
    }
    color = vec4(scene * mix(1.0, left, Power) + sum * Power, 1.0);
}
