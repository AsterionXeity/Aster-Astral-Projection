#version 150

// Asterian Astral: the pocket realm's sky. Deep blue night, a band of blue and violet nebula across it with dark lanes
// of dust, and a field of fine stars that thickens along the band and twinkles. The bright stars, the constellations and
// the realm's wall are drawn over this from the mod.

in vec3 skyDir;
in float fade;

uniform float GameTime;

out vec4 fragColor;

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float noiseThree(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash13(i), b = hash13(i + vec3(1, 0, 0)), c = hash13(i + vec3(0, 1, 0)), d = hash13(i + vec3(1, 1, 0));
    float e = hash13(i + vec3(0, 0, 1)), g = hash13(i + vec3(1, 0, 1)), h = hash13(i + vec3(0, 1, 1)), k = hash13(i + vec3(1, 1, 1));
    return mix(mix(mix(a, b, f.x), mix(c, d, f.x), f.y), mix(mix(e, g, f.x), mix(h, k, f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0, amp = 0.5;
    for (int i = 0; i < 5; i++) {
        v += amp * noiseThree(p);
        p = p * 2.03 + vec3(3.1, 7.7, 1.3);
        amp *= 0.5;
    }
    return v;
}

// one layer of stars: a few cells of a 3D grid hold a star, seen where the sky passes near it
vec3 stars(vec3 d, float scale, float keep, float size, float t) {
    vec3 p = d * scale;
    vec3 base = floor(p - 0.5); // the 2x2x2 cells nearest the point
    vec3 col = vec3(0.0);
    for (int x = 0; x <= 1; x++)
    for (int y = 0; y <= 1; y++)
    for (int z = 0; z <= 1; z++) {
        vec3 c = base + vec3(x, y, z);
        float h = hash13(c);
        if (h < keep) continue;
        vec3 at = c + 0.5 + (hash33(c) - 0.5) * 0.7;
        float dist = length(p - at);
        float glow = smoothstep(size, 0.0, dist);
        if (glow <= 0.0) continue;
        float k = fract(h * 97.13);
        vec3 tint = k < 0.55 ? vec3(0.85, 0.9, 1.0) : k < 0.78 ? vec3(0.6, 0.75, 1.0) : k < 0.93 ? vec3(0.78, 0.58, 1.0) : vec3(1.0, 0.68, 0.92);
        float tw = 0.55 + 0.45 * sin(t * (1.5 + 4.0 * fract(h * 31.7)) + h * 80.0);
        col += tint * glow * glow * tw * (0.6 + 1.4 * fract(h * 13.1));
    }
    return col;
}

void main() {
    vec3 d = normalize(skyDir);
    float t = GameTime * 1200.0; // seconds

    // deep navy, a little lighter overhead
    vec3 col = mix(vec3(0.014, 0.020, 0.095), vec3(0.024, 0.040, 0.165), d.y * 0.5 + 0.5);

    // the band: the same great circle the brighter stars gather along
    vec3 pole = normalize(vec3(0.35, 1.0, 0.45));
    float off = dot(d, pole);
    float band = exp(-off * off / 0.06);
    float wide = exp(-off * off / 0.45);

    // nebula: billowing clouds, folded by a second noise, blue drifting into violet and a little rose, cut by dark lanes
    vec3 q = d * 1.9 + vec3(0.0, 0.0, t * 0.0015);
    vec3 warp = vec3(fbm(q + 3.7), fbm(q + 11.3), fbm(q + 23.9)) - 0.5;
    float n = fbm(q + warp * 1.5);
    float n2 = fbm(d * 3.4 + warp * 1.1 + vec3(7.0, 1.0, 3.0));
    float lanes = smoothstep(0.50, 0.68, fbm(d * 6.0 + warp * 2.0 + vec3(2.0, 9.0, 4.0)));
    float cloud = smoothstep(0.32, 0.72, n) * (0.55 + 0.65 * wide);
    vec3 neb = mix(vec3(0.07, 0.19, 0.78), vec3(0.42, 0.12, 0.82), smoothstep(0.38, 0.60, n2));
    neb = mix(neb, vec3(0.86, 0.30, 0.86), smoothstep(0.58, 0.74, n2) * 0.6);
    neb = mix(neb, vec3(0.50, 0.58, 1.0), smoothstep(0.62, 0.82, n) * 0.55);
    col += neb * cloud * 0.62 * (1.0 - 0.7 * lanes);
    col += vec3(0.16, 0.20, 0.60) * band * 0.22 * (1.0 - 0.8 * lanes); // the band's faint glow

    // stars: a dense fine layer (thicker in the band), a sparser brighter one, and a few large ones
    col += stars(d, 230.0, 0.980 - band * 0.03, 0.17, t) * 1.1;
    col += stars(d, 90.0, 0.970 - band * 0.02, 0.15, t) * 1.5;
    col += stars(d, 38.0, 0.965, 0.09, t) * 1.8;

    fragColor = vec4(min(col, vec3(1.0)), fade);
}
