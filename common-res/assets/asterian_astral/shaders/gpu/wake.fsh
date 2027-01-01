#version 150
// Air torn open by a flyer: a cone of pressed air and light standing off them, streaming back
uniform vec3 Dir;
uniform float Fast;   // 0 to 1
uniform float Long;
uniform float Mine;   // seen by the flyer: 1
uniform vec3 Hot;
uniform vec3 Warm;
uniform vec3 Veer;    // the flyer's own eyes: how far the far end of it all is swung off the way they go, into their turn
uniform float Carve;  // how hard they turn, 0 to 1
uniform float Roll;   // how far the far end is wound about the way they go, in turns
uniform vec3 Bend;    // from outside: how the trail curves, toward the inside of the turn, one over blocks
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl

// In a turn the air comes at the flyer out of the curve they fly into: the tunnel is bent like a bow, hardly at the edges
// of what they see and most at its far end. This gives the way a ray would have if the tunnel were straight.
vec3 straight(vec3 rd) {
    float c = dot(rd, Dir);
    if (c <= 0.0 || dot(Veer, Veer) < 1.0e-7) return rd;
    vec3 v = rd - Dir * c, u = v, far = Veer * smoothstep(0.0, 0.35, c);
    for (int i = 0; i < 7; i++) u = v - far / (1.0 + dot(u, u) * 4.0);
    return normalize(Dir * sqrt(max(1.0 - dot(u, u), 1.0e-4)) + u);
}

// Light whipping past the flyer's own eyes. Worked out anew from where they look, every frame: it cannot trail behind.
vec3 past(vec3 rd, vec3 side, vec3 over) {
    float c = dot(rd, Dir), s = sqrt(max(1.0 - c * c, 1.0e-6)), az = atan(dot(rd, over), dot(rd, side)) / 6.2831853;
    // the outside of a turn: there the air is pressed hardest
    float outer = Carve > 0.001 ? -dot(rd - Dir * c, normalize(Veer + 1.0e-6)) / s : 0.0;
    az += Roll * (1.0 - s) * (1.0 - s);
    vec3 sum = vec3(0.0);
    for (int l = 0; l < 4; l++) {
        float L = float(l), n = 34.0 + L * 27.0, a = az * n + L * 0.37, id = mod(floor(a), n);
        float h = hash21(vec2(id, L * 7.1 + 3.0)), h2 = hash21(vec2(id, L * 3.3 + 9.0));
        float there = smoothstep(0.0, 0.05, 0.27 + 0.4 * Fast + 0.3 * Carve * max(outer, 0.0) - h2);
        if (there <= 0.0) continue;
        float R = 1.8 + 3.2 * h, off = R / s;
        float t = fract((R * c / s + Time * (46.0 + 40.0 * h2)) / 34.0 + h * 17.0), len = 0.07 + 0.16 * hash21(vec2(id, L + 21.0));
        float along = smoothstep(0.0, 0.015, t) * (1.0 - smoothstep(len * 0.25, len, t));
        float wide = max(0.0011, 0.010 / off), q = (abs(fract(a) - 0.5) * 6.2831853 / n * s) / wide;
        sum += mix(Warm, Hot, h) * along * there * exp(-q * q) * exp(-off * 0.035);
    }
    sum *= 1.0 + 0.9 * Carve * outer;
    if (Carve > 0.01) {
        // sheets of vapour peeling off along the outside
        float edge = smoothstep(0.34, 0.85, s) * smoothstep(-0.15, 0.9, outer) * Carve, z = 2.6 * c / s, a = az * 6.2831853;
        float wide = n3(vec3(cos(a) * 4.0, sin(a) * 4.0, z * 0.5 + Time * 11.0)), fine = n3(vec3(cos(a) * 15.0, sin(a) * 15.0, z * 0.32 + Time * 17.0));
        sum += (mix(Warm, Hot, wide) * smoothstep(0.38, 0.9, wide) * 0.42 + Hot * smoothstep(0.58, 0.95, fine) * 0.55) * edge;
    }
    return sum * smoothstep(0.10, 0.34, s) * 0.8;
}

void main() {
    vec3 scene = texture(Scene, uv).rgb, rd = look(uv);
    if (Mine > 0.5) rd = straight(rd);
    vec3 side = normalize(abs(Dir.y) < 0.95 ? cross(Dir, vec3(0, 1, 0)) : cross(Dir, vec3(1, 0, 0))), over = cross(Dir, side);
    if (Mine > 0.5) scene += past(rd, side, over) * Fast;
    color = vec4(scene, 1.0);
    vec3 tip = At + Dir * (1.5 + Fast), mid = tip - Dir * Long * 0.5 + Bend * Long * Long * 0.125;
    float b = dot(mid, rd), d2 = dot(mid, mid) - b * b, big = Long * 0.62 + length(Bend) * Long * Long * 0.4;
    if (d2 > big * big) return;
    // the air right before the flyer's own eyes: trees and hills they skim past never cut into it
    float q = sqrt(big * big - d2), far = Mine > 0.5 ? 1.0e7 : room(uv), t0 = max(b - q, 0.0), t1 = min(b + q, far);
    if (t1 <= t0) return;
    const int N = 26;
    // the flyer looks down the middle of it: clear there, light only round the edge of what they see
    float clear = mix(1.0, smoothstep(0.01, 0.12, 1.0 - dot(rd, Dir)), Mine);
    float dt = (t1 - t0) / float(N), jit = grain(gl_FragCoord.xy), press = 0.0, slope = mix(0.62, 0.34, Fast);
    vec3 sum = vec3(0.0);
    for (int i = 0; i < N; i++) {
        vec3 p = rd * (t0 + (float(i) + jit) * dt) - tip;
        float s = -dot(p, Dir);
        if (s < 0.0 || s > Long) continue;
        vec3 r = p + Dir * s - Bend * s * s * 0.5;
        float l = length(r), want = slope * pow(s, 0.82) + 0.12, w = 0.10 + 0.05 * s, x = (l - want) / w;
        float shell = exp(-x * x) / (1.0 + s * 0.28);
        float back = 1.0 - smoothstep(Long * 0.35, Long, s);
        if (shell * back < 0.004) continue;
        float cx = dot(r, side) / max(l, 0.01), cy = dot(r, over) / max(l, 0.01);
        float line = smoothstep(0.42, 0.85, n3(vec3(cx * 5.0, cy * 5.0, s * 0.35 - Time * 16.0)));
        float fine = smoothstep(0.6, 0.95, n3(vec3(cx * 17.0, cy * 17.0, s * 0.22 - Time * 21.0)));
        float k = shell * back * dt;
        press += k;
        sum += (mix(Warm, Hot, exp(-s * 0.4)) * (0.10 + 0.9 * line) + (Hot + 0.4) * fine * 1.3 + vec3(1.0) * exp(-s * 1.4) * 0.8) * k;
    }
    vec4 m = ProjView * vec4(At + normalize(Dir + Veer) * 3.0, 1.0);
    vec2 way = m.w > 0.0 ? uv - (m.xy / m.w * 0.5 + 0.5) : vec2(0.0);
    vec3 bent = beyond(uv - way * min(press, 1.0) * mix(0.10, 0.055, Mine) * Fast * clear, uv);
    if (Mine > 0.5) bent += scene - texture(Scene, uv).rgb;
    color = vec4(bent + sum * Fast * mix(1.5, 0.27, Mine) * clear, 1.0);
}
