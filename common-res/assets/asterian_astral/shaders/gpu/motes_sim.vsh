#version 150
// Moves one speck of light on, or makes it: P place and age (below 0: not born yet), V speed and length of life,
// M look, size, seed, and where on its way out it was made
in vec4 P;
in vec4 V;
in vec4 M;
out vec4 oP;
out vec4 oV;
out vec4 oM;
uniform samplerBuffer Looks;
uniform samplerBuffer Emits;
uniform int EmitCount;
uniform ivec2 Fresh;
uniform int Size;
uniform float Dt;
uniform float Time;
//#include noise.glsl
//#include fields.glsl
//#include land.glsl

vec3 toss(vec3 p, float t) {
    // the curl of a few waves: air that swirls and never piles up
    vec3 q = p * 0.35;
    return vec3(cos(q.y * 1.7 + t) - sin(q.z * 1.3 - t * 0.7), cos(q.z * 1.9 + t * 1.1) - sin(q.x * 1.5 + t * 0.6), cos(q.x * 1.6 - t * 0.9) - sin(q.y * 1.4 + t * 0.8))
         + 0.5 * vec3(cos(q.y * 4.1 - t * 1.7) - sin(q.z * 3.7), cos(q.z * 4.3) - sin(q.x * 3.9 + t * 1.9), cos(q.x * 4.7 + t) - sin(q.y * 3.5));
}

void make(int e) {
    vec4 a = texelFetch(Emits, e * 7), b = texelFetch(Emits, e * 7 + 1), c = texelFetch(Emits, e * 7 + 2), d = texelFetch(Emits, e * 7 + 3);
    vec4 f = texelFetch(Emits, e * 7 + 4), g = texelFetch(Emits, e * 7 + 5), h = texelFetch(Emits, e * 7 + 6);
    uint s = uint(gl_VertexID) * 16U + uint(h.z * 4099.0) * 7919U;
    float r0 = hash1(s), r1 = hash1(s + 1U), r2 = hash1(s + 2U), r3 = hash1(s + 3U), r4 = hash1(s + 4U), r5 = hash1(s + 5U), r6 = hash1(s + 6U), r7 = hash1(s + 7U);
    float an = r0 * 6.2831853, cz = r1 * 2.0 - 1.0, sz = sqrt(max(0.0, 1.0 - cz * cz));
    vec3 dir = vec3(cos(an) * sz, cz, sin(an) * sz), n = c.xyz;
    vec3 side = normalize(abs(n.y) < 0.95 ? cross(n, vec3(0, 1, 0)) : cross(n, vec3(1, 0, 0))), over = cross(n, side);
    vec3 round = side * cos(an) + over * sin(an);
    vec3 p = vec3(0.0), way = dir;
    if (a.z < 0.5) p = dir * b.w * pow(r2, 0.3333);
    else if (a.z < 1.5) p = dir * b.w;
    else if (a.z < 2.5) {
        p = round * b.w * sqrt(mix((1.0 - c.w) * (1.0 - c.w), 1.0, r2)) + n * (r1 - 0.5) * b.w * 0.03;
        way = round;
    } else if (a.z < 3.5) {
        p = round * b.w * sqrt(r2) + n * h.x * r1;
        way = n;
    } else if (a.z > 5.5) {
        // five strands wound about a line and carried along it, opening out from its root
        float tw = 1.25 / b.w, go = (d.x + d.y) * 0.5, k = r1, open = 0.14 + 0.86 * smoothstep(0.0, 0.4, k);
        float bell = (r2 + r5 + hash1(s + 8U) - 1.5) * 1.2, strand = floor(r0 * 5.0);
        float turn = strand * 1.2566371 + tw * k * h.x - fract(Time * go * tw / 6.2831853) * 6.2831853 + bell * c.w;
        float off = (r3 + hash1(s + 9U) - 1.0) * c.w;
        // every other strand lies deeper and winds the other way
        if (mod(strand, 2.0) > 0.5) { turn = -turn; off -= 0.45; }
        if (hash1(s + 10U) < 0.05) { turn = r6 * 6.2831853; off = -r2; }
        round = side * cos(turn) + over * sin(turn);
        p = round * b.w * open * (1.0 + off) + n * h.x * k;
        way = n + round * (0.86 * 6.0 * clamp(k / 0.4, 0.0, 1.0) * (1.0 - clamp(k / 0.4, 0.0, 1.0)) / 0.4) * b.w / h.x;
    } else if (a.z < 4.5) {
        p = dir * b.w * r2;
        float t = c.w * 1.5708 * sqrt(r3);
        way = n * cos(t) + round * sin(t);
    } else {
        vec2 xz = vec2(cos(an), sin(an)) * b.w * sqrt(mix((1.0 - c.w) * (1.0 - c.w), 1.0, r2));
        float y = land(b.xz + xz);
        p = vec3(xz.x, (y > -3000.0 ? y - b.y : 0.0) + 0.1 + r1 * 0.6, xz.y);
        round = vec3(cos(an), 0.0, sin(an));
        way = round + vec3(0.0, r5 * r5 * 0.85, 0.0);
        p.y += r3 * r3 * b.w * 0.10;
        n = vec3(0, 1, 0);
    }
    vec3 out1 = length(p) > 0.001 ? normalize(p) : dir;
    vec3 v = way * mix(d.x, d.y, r4 * r4 * 0.5 + r4 * 0.5) + out1 * d.z + cross(n, out1) * d.w + g.xyz;
    oP = vec4(b.xyz + p, -(h.y + g.w * r5));
    oV = vec4(v, mix(f.x, f.y, r6));
    oM = vec4(a.w, mix(f.z, f.w, r7 * r7), r3, r7);
}

void main() {
    oP = P;
    oV = V;
    oM = M;
    int since = gl_VertexID - Fresh.x;
    if (since < 0) since += Size;
    if (since < Fresh.y) {
        for (int e = EmitCount - 1; e >= 0; e--) {
            vec2 a = texelFetch(Emits, e * 7).xy;
            int k = gl_VertexID - int(a.x);
            if (k < 0) k += Size;
            if (k < int(a.y)) {
                make(e);
                return;
            }
        }
    }
    if (P.w >= V.w) return;
    float age = P.w + Dt;
    oP.w = age;
    if (age <= 0.0) return;
    vec4 m = texelFetch(Looks, int(M.x + 0.5) * 4 + 2), k = texelFetch(Looks, int(M.x + 0.5) * 4 + 3);
    vec3 v = V.xyz * exp(-m.x * Dt);
    v.y -= m.y * Dt;
    if (m.z > 0.0) v += toss(P.xyz + M.z * 9.0, Time * 0.8) * m.z * Dt;
    if (!drift(P.xyz, v, k.w, true, Dt)) {
        oP.w = V.w + 1.0; // eaten
        return;
    }
    vec3 p = P.xyz + v * Dt;
    if (k.z != 0.0) {
        float g = land(p.xz);
        if (g > -3000.0 && p.y < g && P.y > g - 4.0) {
            if (k.z < 0.0) oP.w = V.w + 1.0;
            else {
                p.y = g + 0.02;
                v = vec3(v.x * 0.72, abs(v.y) * k.z, v.z * 0.72);
            }
        }
    }
    oP.xyz = p;
    oV.xyz = v;
}
