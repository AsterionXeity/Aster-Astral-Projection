#version 150
// A burst: a ball of fire and torn gas, swelling, cooling and blowing away
uniform float R;     // how far it has come
uniform float Age;   // 0 to 1
uniform float Power;
uniform float Flat1; // 1: a dome over the ground
uniform float Seed;
uniform vec3 Hot;
uniform vec3 Warm;
uniform vec3 Cold;
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl
void main() {
    vec3 scene = texture(Scene, uv).rgb, rd = look(uv);
    color = vec4(scene, 1.0);
    float far = room(uv), b = dot(At, rd), d2 = dot(At, At) - b * b;
    if (d2 > R * R) return;
    float q = sqrt(R * R - d2), t0 = max(b - q, 0.0), t1 = min(b + q, far);
    if (t1 <= t0) return;
    const int N = 46;
    float dt = (t1 - t0) / float(N), left = 1.0, jit = grain(gl_FragCoord.xy);
    vec3 sum = vec3(0.0);
    float hollow = smoothstep(0.0, 0.7, Age) * 0.85, thin = 1.0 - smoothstep(0.45, 1.0, Age), fade = dt / R;
    float lift = Age * 1.6;
    for (int i = 0; i < N; i++) {
        vec3 p = (rd * (t0 + (float(i) + jit) * dt) - At) / R;
        float r = length(p);
        vec3 s = p * (2.3 + 2.6 * Age) + vec3(Seed, -lift, Seed * 0.7);
        float n = fbm3(s + fbm3(s * 1.7 + Age * 2.0) * 1.1);
        float shell = smoothstep(hollow - 0.25, hollow + 0.1, r) * (1.0 - smoothstep(0.62 + 0.25 * n, 1.0, r));
        float d = smoothstep(0.36 + 0.24 * Age, 0.70, n + 0.18 * (1.0 - r)) * shell;
        if (d <= 0.001) continue;
        float heat = clamp((1.25 - Age * 1.35) * (1.25 - r * 0.75) + (n - 0.5) * 2.3, 0.0, 1.4);
        vec3 c = mix(Cold * 0.35, Warm * 1.6, smoothstep(0.05, 0.5, heat));
        c = mix(c, Hot * 1.9, smoothstep(0.4, 0.9, heat));
        c = mix(c, vec3(3.4), smoothstep(1.0, 1.35, heat));
        float a = 1.0 - exp(-d * fade * 15.0 * thin);
        sum += left * a * c;
        left *= 1.0 - a * 0.92;
        if (left < 0.02) break;
    }
    // so bright at first that it lights the air round it
    float glow = exp(-Age * 14.0) * exp(-d2 / (R * R) * 2.5) * 5.0;
    color = vec4(scene * mix(1.0, left, Power) + (sum + Hot * glow) * Power, 1.0);
}
