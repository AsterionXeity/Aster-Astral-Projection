#version 150
// A shell of force: cells of light knitted over a ball, bright at the rim and where it meets the land, ringing where it is struck
uniform float R;
uniform float Up;      // how much of it stands, from the feet up
uniform float Power;
uniform float Held;    // how much it has taken in
uniform vec4 Hit[8];   // which way, and seconds since
uniform float HitPower[8];
uniform int Hits;
uniform vec3 Hot;
uniform vec3 Warm;
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl

// the nearest of N points spread evenly in a spiral over the ball: which one, and how far the border to the next is (0 to 1)
vec2 cell(vec3 p, float n) {
    const float G = 1.61803398875;
    float phi = atan(p.y, p.x), c = clamp(p.z, -0.9995, 0.9995);
    float k = max(2.0, floor(log(n * 3.14159265 * sqrt(5.0) * (1.0 - c * c)) / log(G * G)));
    float fk = pow(G, k) / sqrt(5.0);
    vec2 F = vec2(floor(fk + 0.5), floor(fk * G + 0.5));
    vec2 ka = 2.0 * F / n, kb = 6.2831853 * (fract((F + 1.0) * G) - (G - 1.0));
    mat2 inv = mat2(ka.y, -ka.x, kb.y, -kb.x) / (ka.y * kb.x - ka.x * kb.y);
    vec2 b = floor(inv * vec2(phi, c - (1.0 - 1.0 / n)));
    float d1 = 9.0, d2 = 9.0, id = 0.0;
    for (int s = 0; s < 16; s++) {
        float i = dot(F, vec2(float(s & 3) - 1.0, float(s >> 2) - 1.0) + b);
        if (i < 0.0 || i > n - 1.0) continue;
        float a = 6.2831853 * fract(i * G), z = 1.0 - (2.0 * i + 1.0) / n, q = sqrt(1.0 - z * z);
        float d = distance(vec3(cos(a) * q, sin(a) * q, z), p);
        if (d < d1) { d2 = d1; d1 = d; id = i; }
        else if (d < d2 && abs(i - id) > 0.5) d2 = d;
    }
    return vec2(id, (d2 - d1) / sqrt(12.566 / n));
}

vec3 skin(vec3 n, vec3 rd, float gap, bool back, bool within) {
    vec2 c = cell(n, 420.0);
    float rnd = hash21(vec2(c.x, 3.7)), stands = smoothstep(0.0, 0.12, Up * 1.35 - (n.y * 0.5 + 0.5) - rnd * 0.2);
    if (stands <= 0.0) return vec3(0.0);
    float line = 1.0 - smoothstep(0.0, 0.16, c.y), rim = pow(1.0 - abs(dot(n, rd)), 3.0);
    float beat = pow(0.5 + 0.5 * sin(Time * (0.7 + rnd * 1.6) + rnd * 40.0), 8.0);
    float flow = smoothstep(0.45, 0.8, fbm3(n * 2.6 + vec3(0.0, -Time * 0.35, Time * 0.1)));
    float l = line * (0.16 + 0.85 * flow) + 0.10 * beat + 0.05 * flow + rim * 0.95;
    vec3 col = mix(Warm, Hot, clamp(rim + line * 0.5 + flow * 0.3, 0.0, 1.0)) * l;
    // new cells come up burning
    col += vec3(1.0) * (1.0 - smoothstep(0.12, 0.5, Up * 1.35 - (n.y * 0.5 + 0.5) - rnd * 0.2)) * (line + 0.3) * 1.6;
    // what it holds runs over it as lightning
    float bolt = 1.0 - smoothstep(0.0, 0.05, abs(fbm3(n * 3.7 + Time * 0.8) - 0.5));
    col += (Hot + 0.4) * bolt * Held * 1.3;
    if (within) col *= back ? 0.42 : 0.2;
    else if (back) col *= 0.4;
    for (int i = 0; i < Hits; i++) {
        float a = acos(clamp(dot(n, Hit[i].xyz), -1.0, 1.0)), t = Hit[i].w, w = a - t * 3.4;
        float ring = exp(-w * w * 60.0) + 0.5 * exp(-(w + 0.45) * (w + 0.45) * 90.0);
        float heart = exp(-a * a * 14.0) * exp(-t * 5.0) * 2.5;
        col += (Hot * (0.6 + line * 2.2) * ring * exp(-t * 2.4) + vec3(1.0) * heart * (0.5 + line)) * (0.6 + 2.2 * HitPower[i]);
    }
    col += (Hot + 0.25) * exp(-max(gap, 0.0) * 5.0) * 1.6;
    return col * stands;
}

void main() {
    vec3 scene = texture(Scene, uv).rgb, rd = look(uv);
    color = vec4(scene, 1.0);
    float b = dot(At, rd), d2 = dot(At, At) - b * b;
    if (d2 > R * R * 1.7 || Up <= 0.0) return;
    float far = room(uv);
    bool within = dot(At, At) < R * R;
    // the air just outside it glows
    float off1 = sqrt(d2) - R;
    vec3 sum = vec3(0.0);
    if (!within && b > 0.0 && off1 > 0.0 && far > b) sum += Warm * exp(-off1 * 9.0 / R) * 0.22 * Up;
    if (d2 < R * R) {
        float q = sqrt(R * R - d2), t0 = b - q, t1 = b + q;
        if (t0 > 0.0 && t0 < far) {
            vec3 n = (rd * t0 - At) / R;
            float rim = pow(1.0 - abs(dot(n, rd)), 2.0);
            vec4 m = ProjView * vec4(At, 1.0);
            vec2 mid = m.w > 0.0 ? m.xy / m.w * 0.5 + 0.5 : vec2(0.5);
            scene = beyond(uv + (mid - uv) * rim * 0.16 * Up, uv) * (1.0 - 0.18 * Up);
            sum += skin(n, rd, far - t0, false, false);
        }
        if (t1 > 0.0 && t1 < far) sum += skin((rd * t1 - At) / R, rd, far - t1, true, within);
    }
    color = vec4(scene + sum * Power, 1.0);
}
