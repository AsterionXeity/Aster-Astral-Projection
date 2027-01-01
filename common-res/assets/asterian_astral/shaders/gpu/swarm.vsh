#version 150
// Matter winding into a hole, or light pouring out of one: every speck on its own way round, faster the further in, as things fall. There is no list of
// them anywhere. Where each is follows from its number and the time, so a great many cost no more than drawing them.
uniform mat4 ProjView;
uniform vec3 At;      // the hole's middle, seen from the eye
uniform vec3 Axis;
uniform vec3 Right;
uniform vec3 Up;
uniform float R;      // its horizon, in blocks
uniform float Time;
uniform float Seed;
uniform float Flow;   // 1: winding in, -1: pouring out the same way round
uniform float Pixel;  // pixels a block is at one block away
uniform vec4 Path;    // from how far out and to how far in (in horizons), turns on the way (radians), seconds on the way
uniform vec4 Thread;  // specks to a thread, how much of the way it is long, how loose it is, how high above the disc it starts
uniform vec4 Look;    // size (in horizons), light, seconds of its way a speck is drawn out over, how much it sparkles
uniform vec3 Hot;
uniform vec3 Warm;
uniform vec3 Cold;
out vec2 at;
out vec3 light;
flat out float size;

uint hash(uint x) {
    x ^= x >> 16; x *= 0x7feb352du; x ^= x >> 15; x *= 0x846ca68bu; x ^= x >> 16;
    return x;
}
float rnd(uint a, uint k) {
    return float(hash(a * 31u + k * 0x9e3779b9u + uint(Seed))) * (1.0 / 4294967296.0);
}

vec3 side, over;

// how far out it is once this much of its way is done: an orbit that sinks at an even pace
float out0(float c) {
    return pow(mix(pow(Path.x, 1.5), pow(Path.y, 1.5), c), 0.66667);
}

vec3 place(float c, float a0, float high, vec3 off) {
    float r = out0(Flow > 0.0 ? c : 1.0 - c), a = a0 + Flow * Path.z * 1.5 * log(Path.x / r);
    vec3 d = side * cos(a) + over * sin(a), along = cross(Axis, d);
    // high above the disc at first; it sinks into it on the way
    float h = high * r * pow(r / Path.x, 0.9);
    return (d * (r + off.x * r) + along * off.y * r + Axis * (h + off.z * r)) * R;
}

// light from behind goes round the hole to get here, so what is there is seen further out
vec3 bent(vec3 p) {
    float d = length(At), l = length(p);
    vec3 c = At / d, n = p / l;
    float b = dot(n, c), deep = l * b - d;
    float x = acos(clamp(b, -1.0, 1.0)), e2;
    if (deep > 0.0) e2 = 2.0 * R * deep / (d * l);
    else {
        // the near side is not let run across the shadow: it parts about it, so that the disc's inner edge lies round the
        // shadow evenly on every side
        if (b <= 0.0) return p;
        float sh = R * (2.57 - 0.25 * R / d);
        e2 = sh * max(0.0, sh - Path.y * R * abs(dot(Axis, c))) * smoothstep(0.0, 1.0, -deep / (Path.y * R)) / (d * d);
    }
    vec3 e = n - c * b;
    float el = length(e);
    if (el < 1.0e-5) return p;
    float th = 0.5 * (x + sqrt(x * x + 4.0 * e2));
    return (c * cos(th) + e / el * sin(th)) * l;
}

void main() {
    uint id = uint(gl_VertexID / 6);
    int c6 = gl_VertexID % 6;
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    at = vec2(0.0);
    light = vec3(0.0);
    size = 1.0;
    uint per = uint(Thread.x), th = id / per;
    float pace = Path.w * (0.75 + 0.5 * rnd(th, 1u)), turn = rnd(th, 2u) + Time / pace, lap = floor(turn);
    uint key = th * 1013u + uint(mod(lap, 4096.0)) * 7u;
    float r1 = rnd(id, 11u), r2 = rnd(id, 12u), r3 = rnd(id, 13u), r4 = rnd(id, 14u), r5 = rnd(id, 15u);
    float c = (turn - lap) * (1.0 + Thread.y) - r1 * Thread.y;
    if (c <= 0.0 || c >= 1.0) return;
    side = normalize(abs(Axis.y) < 0.95 ? cross(Axis, vec3(0, 1, 0)) : cross(Axis, vec3(1, 0, 0)));
    over = cross(Axis, side);
    float a0 = rnd(key, 3u) * 6.2831853, high = (rnd(key, 4u) * 2.0 - 1.0) * Thread.w;
    // most keep close to the heart of their thread, a few stray; some threads are finer than others
    float loose = Thread.z * (0.25 + 1.5 * rnd(key, 5u) * rnd(key, 6u)), q = sqrt(-2.0 * log(max(r2, 1.0e-4))) * loose, qa = r3 * 6.2831853;
    vec3 off = vec3(cos(qa) * q, (r4 - 0.5) * loose, sin(qa) * q * 0.6);
    float step1 = 0.002;
    vec3 rel = place(c, a0, high, off), v = (place(c + step1, a0, high, off) - rel) / (step1 * pace / (1.0 + Thread.y));
    vec3 p = bent(At + rel);
    float dist = length(p), d = length(At);
    vec3 look = p / max(dist, 1.0e-3);
    // nothing of it is drawn across the shadow
    float b = dot(At, look), shade = 1.0;
    if (b > 0.0 && d > R * 1.5) {
        float shadow = R * (2.57 - 0.25 * R / d), miss = sqrt(max(d * d - b * b, 0.0));
        shade = smoothstep(shadow * 0.99, shadow * 1.05, miss);
    }
    float far = out0(Flow > 0.0 ? c : 1.0 - c), heat = pow(clamp(Path.y / far, 0.0, 1.0), 0.8);
    float s = Look.x * R * (0.5 + r5 * r5) * (0.7 + 0.5 * rnd(key, 8u));
    float fade = Look.y * shade * (Flow > 0.0 ? smoothstep(0.0, 0.16, c) * (1.0 - smoothstep(0.94, 1.0, c)) : smoothstep(0.0, 0.05, c) * (1.0 - smoothstep(0.80, 1.0, c))) * (0.35 + 1.3 * rnd(key, 7u));
    // a thread is thin at both its ends
    fade *= smoothstep(0.0, 0.12, r1) * smoothstep(0.0, 0.35, 1.0 - r1);
    fade *= 1.0 - Look.w * (0.5 + 0.5 * sin(Time * (4.0 + 9.0 * r4) + r4 * 90.0));
    fade *= smoothstep(1.0, 6.0, dist);
    // what comes this way is brighter than what runs off
    vec3 go = normalize(v);
    fade *= 1.0 - 0.18 * dot(go, look) * smoothstep(0.0, 0.5, heat);
    float px = s * Pixel / max(dist, 0.05), least = 0.9;
    if (px < least) {
        float k = px / least;
        fade *= k;
        s *= least / max(px, 1.0e-4);
    }
    if (fade < 0.002) return;
    // drawn out along the way it is seen to go
    vec3 then = bent(At + rel + v * 0.02) - p, across = cross(then, look);
    float w = length(across);
    vec3 r = Right, u = Up;
    float along = 1.0;
    if (w > 1.0e-5) {
        r = across / w;
        u = normalize(cross(look, r));
        if (dot(u, then) < 0.0) u = -u;
        along = 1.0 + min(w * 50.0 * Look.z, dist * 0.12) / s;
    }
    vec2 corner = vec2(c6 == 1 || c6 == 2 || c6 == 4 ? 1.0 : -1.0, c6 == 2 || c6 == 4 || c6 == 5 ? 1.0 : -1.0);
    p += (r * corner.x + u * corner.y * along) * s;
    gl_Position = ProjView * vec4(p, 1.0);
    at = corner;
    size = s;
    vec3 col = mix(Cold * 1.6, Warm, smoothstep(0.02, 0.30, heat));
    col = mix(col, Hot, smoothstep(0.32, 0.80, heat + (r5 - 0.5) * 0.25));
    light = col * fade;
}
