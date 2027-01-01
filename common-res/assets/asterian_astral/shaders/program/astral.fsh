#version 150

// Astral Projection screen effect (asterian_astral).
// The second of two screen passes: heavens.fsh has already lit the sky and the land.
// Inside the rift: the world, desaturated and cooled, with faint edge outlines and haloed light sources.
// Outside: a see-through starry void (nebula, celestial grid, constellations) fixed to the sky.
// Between them: a ragged, glowing rim with chromatic fringing.

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform vec2 OutSize;
uniform float AstralTime;
uniform float Hole;       // rift radius; 0 = closed, ~1.1 = edges only, 3 = gone
uniform float VoidAlpha;  // how solid the void is
uniform float Mix;        // how astral the world looks (0 = normal)
uniform float Strain;     // 0..1 as the cord nears its limit
uniform vec3 Cam;         // yaw, pitch, vertical fov (radians)
uniform vec4 Danger;      // x: hostile nearby (0..1), yz: its direction on screen, w: threat to the body
uniform float Power;      // 0..1 while a telekinetic power is in use
uniform float Strength;   // how much of the astral look shows (a faint veil on the physical plane)
uniform float Warp;       // 0..1 while teleporting: the edges smear inward, and a flash at the peak
uniform vec4 Lens;        // a hole in view: xy its place on screen, z its horizon's radius (screen heights), w bending
uniform vec4 Kick;        // great effects: x a flash of KickCol, y colour split, z smear toward the middle, w unused
uniform vec3 KickCol;
uniform vec2 Flow;        // the point on screen the smear and the split run out of
uniform float Bloom;      // 0..1 while effects are in the air: bright things bleed light
uniform vec4 Shock;       // a ripple over the screen: xy where it began, z how far out it is (screen heights), w its strength
uniform vec4 Shock2;


in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

// where this pixel samples the world from, once a hole has bent the light; and how deep in a black hole's shadow it lies
vec2 tc;
float lensCore;
float shockLight;

// Your own arm is not part of the world behind it: nothing here bends or smears it, or the light on it would come off it.
bool arm;

vec4 pick(vec2 uv) {
    vec4 s = texture(DiffuseSampler, uv);
    return arm || abs(s.a - 0.5) < 0.2 ? texture(DiffuseSampler, texCoord) : s;
}

void applyShock(vec4 S) {
    if (S.w < 0.001 || arm) return;
    float aspect = OutSize.x / OutSize.y;
    vec2 p = (tc - S.xy) * vec2(aspect, 1.0);
    float d = length(p);
    float w = 0.035 + S.z * 0.09;
    float x = (d - S.z) / w;
    float bump = exp(-x * x);
    vec2 n = p / max(d, 1.0e-5);
    // the picture is pushed out ahead of the front and drawn back behind it, like a wave through glass
    tc = clamp(tc - n * (x * bump) * S.w * 0.05 / vec2(aspect, 1.0), vec2(0.001), vec2(0.999));
    shockLight += bump * S.w;
}

void applyLens() {
    tc = texCoord;
    lensCore = 0.0;
    if (arm || abs(Lens.w) < 0.001 || Lens.z < 1.0e-5) return;
    float aspect = OutSize.x / OutSize.y;
    vec2 p = (texCoord - Lens.xy) * vec2(aspect, 1.0);
    float d = length(p);
    float rs = Lens.z;
    float k = Lens.w;
    float e = rs * 1.35;
    float fall = 1.0 - smoothstep(e * 5.0, e * 11.0, d);
    vec2 n = p / max(d, 1.0e-5);
    // light grazing the hole is bent round it: the sky behind rings it, and inside its shadow nothing comes back
    float shift = -k * e * e / max(d, rs * 0.5) * fall;
    lensCore = k * (1.0 - smoothstep(e, e * 1.08, d));
    vec2 q = p + n * shift;
    tc = clamp(Lens.xy + q / vec2(aspect, 1.0), vec2(0.001), vec2(0.999));
}

const float PI = 3.14159265;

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
    float a = hash13(i);
    float b = hash13(i + vec3(1.0, 0.0, 0.0));
    float c = hash13(i + vec3(0.0, 1.0, 0.0));
    float d = hash13(i + vec3(1.0, 1.0, 0.0));
    float e = hash13(i + vec3(0.0, 0.0, 1.0));
    float g = hash13(i + vec3(1.0, 0.0, 1.0));
    float h = hash13(i + vec3(0.0, 1.0, 1.0));
    float k = hash13(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(a, b, f.x), mix(c, d, f.x), f.y), mix(mix(e, g, f.x), mix(h, k, f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 5; i++) {
        v += amp * noiseThree(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        amp *= 0.5;
    }
    return v;
}

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

// ---------------------------------------------------------------- the void

vec3 viewDir(vec2 uv) {
    float yaw = Cam.x;
    float pitch = Cam.y;
    vec3 f = vec3(-sin(yaw) * cos(pitch), -sin(pitch), cos(yaw) * cos(pitch));
    vec3 r = vec3(-cos(yaw), 0.0, -sin(yaw));
    vec3 u = cross(r, f);
    float t = tan(Cam.z * 0.5);
    float aspect = OutSize.x / OutSize.y;
    return normalize(f + r * (uv.x * 2.0 - 1.0) * t * aspect + u * (uv.y * 2.0 - 1.0) * t);
}

vec3 sph(float lonDeg, float latDeg) {
    float lo = radians(lonDeg);
    float la = radians(latDeg);
    return vec3(sin(lo) * cos(la), sin(la), cos(lo) * cos(la));
}

float segment(vec3 d, vec3 a, vec3 b, float w) {
    vec3 n = normalize(cross(a, b));
    if (dot(cross(a, d), n) < 0.0 || dot(cross(d, b), n) < 0.0 || dot(d, a + b) < 0.0) return 0.0;
    return 1.0 - smoothstep(0.0, w, abs(dot(d, n)));
}

float node(vec3 d, vec3 a, float w) {
    float ang = sqrt(max(0.0, 2.0 - 2.0 * dot(d, a)));
    return 1.0 - smoothstep(0.0, w, ang);
}

float stars(vec3 d, float scale, float threshold) {
    vec3 p = d * scale;
    vec3 cell = floor(p);
    vec3 h = hash33(cell);
    if (h.x < threshold) return 0.0;
    vec3 c = cell + 0.25 + 0.5 * hash33(cell + 7.31);
    vec3 q = p - c;
    float tw = 0.55 + 0.45 * sin(AstralTime * (1.3 + h.y * 3.1) + h.z * 6.283);
    float core = smoothstep(0.32, 0.0, length(q));
    // the brightest get a four-point glint along the sky's east/north axes
    float flare = 0.0;
    if (h.x > threshold + (1.0 - threshold) * 0.6) {
        vec3 east = normalize(cross(vec3(0.0, 1.0, 0.0), d) + vec3(1e-4, 0.0, 0.0));
        vec3 north = cross(d, east);
        float qx = abs(dot(q, east));
        float qy = abs(dot(q, north));
        flare = (smoothstep(0.045, 0.0, qx) * smoothstep(0.24, 0.0, qy) + smoothstep(0.045, 0.0, qy) * smoothstep(0.24, 0.0, qx)) * 0.8;
    }
    return (core + flare) * tw;
}

vec3 constellations(vec3 d) {
    float lines = 0.0;
    float nodes = 0.0;
    const float W = 0.0022;
    const float N = 0.010;

    // the Crown, low in the south
    vec3 c0 = sph(18.0, 36.0), c1 = sph(24.0, 45.0), c2 = sph(30.0, 38.0), c3 = sph(36.0, 47.0), c4 = sph(42.0, 38.0), c5 = sph(48.0, 45.0), c6 = sph(54.0, 36.0);
    lines += segment(d, c0, c1, W) + segment(d, c1, c2, W) + segment(d, c2, c3, W) + segment(d, c3, c4, W) + segment(d, c4, c5, W) + segment(d, c5, c6, W) + segment(d, c6, c0, W);
    nodes += node(d, c0, N) + node(d, c1, N) + node(d, c2, N) + node(d, c3, N) + node(d, c4, N) + node(d, c5, N) + node(d, c6, N);
    vec3 crown = vec3(0.45, 1.0, 0.78) * lines + vec3(0.8, 1.0, 0.9) * nodes;

    // the Lantern, to the west
    lines = 0.0; nodes = 0.0;
    vec3 l0 = sph(150.0, 28.0), l1 = sph(158.0, 36.0), l2 = sph(166.0, 28.0), l3 = sph(158.0, 20.0), l4 = sph(158.0, 46.0), l5 = sph(171.0, 52.0);
    lines += segment(d, l0, l1, W) + segment(d, l1, l2, W) + segment(d, l2, l3, W) + segment(d, l3, l0, W) + segment(d, l1, l4, W) + segment(d, l4, l5, W);
    nodes += node(d, l0, N) + node(d, l1, N) + node(d, l2, N) + node(d, l3, N) + node(d, l4, N) + node(d, l5, N);
    vec3 lantern = vec3(1.0, 0.55, 0.85) * lines + vec3(1.0, 0.85, 0.95) * nodes;

    // the Wanderer, high in the north-east
    lines = 0.0; nodes = 0.0;
    vec3 w0 = sph(262.0, 30.0), w1 = sph(270.0, 34.0), w2 = sph(279.0, 33.0), w3 = sph(287.0, 38.0), w4 = sph(286.0, 48.0), w5 = sph(296.0, 50.0), w6 = sph(297.0, 40.0);
    lines += segment(d, w0, w1, W) + segment(d, w1, w2, W) + segment(d, w2, w3, W) + segment(d, w3, w4, W) + segment(d, w4, w5, W) + segment(d, w5, w6, W) + segment(d, w6, w3, W);
    nodes += node(d, w0, N) + node(d, w1, N) + node(d, w2, N) + node(d, w3, N) + node(d, w4, N) + node(d, w5, N) + node(d, w6, N);
    vec3 wanderer = vec3(0.55, 0.75, 1.0) * lines + vec3(0.9, 0.95, 1.0) * nodes;

    return (crown + lantern + wanderer) * (0.75 + 0.25 * sin(AstralTime * 0.8));
}

vec3 astralVoid(vec3 d) {
    vec3 col = mix(vec3(0.010, 0.008, 0.035), vec3(0.035, 0.022, 0.085), 0.5 + 0.5 * d.y);
    float n = fbm(d * 2.2 + vec3(0.0, AstralTime * 0.01, 0.0));
    float n2 = fbm(d * 4.5 + vec3(5.2, 1.3, AstralTime * 0.015));
    vec3 neb = mix(vec3(0.20, 0.08, 0.40), vec3(0.10, 0.22, 0.58), n2);
    col += neb * smoothstep(0.45, 0.85, n) * 0.9;
    col += vec3(0.38, 0.20, 0.65) * pow(smoothstep(0.5, 0.95, n2 * n * 1.6), 2.0) * 0.6;

    float lon = atan(d.x, d.z);
    float lat = asin(clamp(d.y, -1.0, 1.0));
    float gstep = PI / 12.0;
    float gl = abs(fract(lon / gstep + 0.5) - 0.5) * gstep * cos(lat);
    float gt = abs(fract(lat / gstep + 0.5) - 0.5) * gstep;
    float grid = max(1.0 - smoothstep(0.0, 0.0028, gl), 1.0 - smoothstep(0.0, 0.0028, gt));
    col += vec3(0.30, 0.38, 0.75) * grid * 0.22;

    col += stars(d, 110.0, 0.90) * vec3(0.80, 0.86, 1.0) * 0.8;
    col += stars(d, 45.0, 0.95) * vec3(0.75, 0.85, 1.0) * 1.5;
    col += constellations(d);
    return col;
}

// ---------------------------------------------------------------- the world, seen astrally

vec3 scene(vec2 uv, float ca) {
    vec2 dir = uv - 0.5;
    return vec3(pick(uv + dir * ca).r,
                pick(uv).g,
                pick(uv - dir * ca).b);
}

vec3 astralWorld(vec3 world, vec2 uv) {
    float l = luma(world);
    vec3 graded = mix(world, vec3(l) * vec3(0.80, 0.86, 1.10), 0.75) * 0.92;

    // faint, eerie outlines
    vec2 o = oneTexel * 1.5;
    float tl = luma(texture(DiffuseSampler, uv + vec2(-o.x, o.y)).rgb);
    float tr = luma(texture(DiffuseSampler, uv + vec2(o.x, o.y)).rgb);
    float bl = luma(texture(DiffuseSampler, uv + vec2(-o.x, -o.y)).rgb);
    float br = luma(texture(DiffuseSampler, uv + vec2(o.x, -o.y)).rgb);
    float gx = (tr + br) - (tl + bl);
    float gy = (tl + tr) - (bl + br);
    float edge = smoothstep(0.06, 0.3, length(vec2(gx, gy)));
    graded += vec3(0.45, 0.36, 0.95) * edge * 0.3 * step(0.25, texture(DiffuseSampler, uv).a);

    // light sources bleed a soft violet halo
    vec3 bloom = vec3(0.0);
    for (int i = 0; i < 12; i++) {
        float a = float(i) * (PI / 6.0);
        float rad = (i % 2 == 0) ? 7.0 : 14.0;
        vec3 s = texture(DiffuseSampler, uv + vec2(cos(a), sin(a)) * oneTexel * rad).rgb;
        bloom += max(s - 0.7, 0.0);
    }
    graded += bloom * vec3(0.75, 0.62, 1.0) * 0.45;
    return graded;
}

// bright things bleed a soft light, tinted toward the mod's violet
vec3 bleed(vec2 uv) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float a = float(i) * (PI / 8.0) + 0.3;
        float rad = (i % 3 == 0) ? 5.0 : (i % 3 == 1) ? 11.0 : 19.0;
        vec3 s = texture(DiffuseSampler, uv + vec2(cos(a), sin(a)) * oneTexel * rad).rgb;
        sum += s * smoothstep(0.78, 1.0, luma(s));
    }
    return sum * vec3(0.82, 0.78, 1.0) * (1.0 / 16.0);
}

// what great effects do to the finished picture
vec3 kicks(vec3 col) {
    if (Kick.z > 0.001) {
        vec2 d = tc - Flow;
        float ew = smoothstep(0.1, 1.0, length(d) * 2.0);
        vec3 smear = vec3(0.0);
        for (int i = 0; i < 10; i++) smear += pick(tc - d * 0.16 * Kick.z * ew * (float(i) / 9.0)).rgb;
        col = mix(col, smear / 10.0, clamp(ew * 1.3 * Kick.z, 0.0, 1.0));
    }
    if (Kick.y > 0.001) {
        vec2 d = tc - Flow;
        float amt = Kick.y * 0.045 * (0.3 + 1.4 * dot(d, d) * 4.0);
        float keep = clamp(Kick.y * 3.0, 0.0, 0.9);
        col.r = mix(col.r, pick(tc + d * amt).r, keep);
        col.b = mix(col.b, pick(tc - d * amt).b, keep);
    }
    if (Bloom > 0.001) col += bleed(tc) * Bloom * 0.9;
    col += vec3(0.72, 0.82, 1.0) * shockLight * 0.22;
    if (Kick.x > 0.001) col = mix(col, KickCol, clamp(Kick.x, 0.0, 1.0) * 0.8) + KickCol * Kick.x * 0.3;
    return col;
}

void main() {
    arm = abs(texture(DiffuseSampler, texCoord).a - 0.5) < 0.2;
    applyLens();
    shockLight = 0.0;
    applyShock(Shock);
    applyShock(Shock2);
    if (Hole > 2.9 && Mix < 0.001 && Warp < 0.001) {
        fragColor = vec4(kicks(pick(tc).rgb * (1.0 - lensCore)), 1.0);
        return;
    }

    // (by where this pixel is, not by what a hole has bent into it, or the border would slide off the screen beside one)
    vec2 c = (texCoord - 0.5) * 2.0;
    vec2 ac = abs(c);
    // the rift is a rounded rectangle hugging the screen border, its band the same width on every side:
    // r runs from 0 deep inside to 1 at the border, measured in half screen heights from the nearest edge
    float aspect = OutSize.x / OutSize.y;
    float toSide = (1.0 - ac.x) * aspect;
    float toTop = 1.0 - ac.y;
    const float CORNER = 0.25;
    float hk = clamp(0.5 + 0.5 * (toTop - toSide) / CORNER, 0.0, 1.0);
    float rFrame = 1.0 - (mix(toTop, toSide, hk) - CORNER * hk * (1.0 - hk));
    // while it is small (closing in, opening out) it is a rounded square in screen proportions, shrinking to a point
    vec2 a6 = ac * ac * ac;
    a6 *= a6;
    float rSquare = pow(a6.x + a6.y, 1.0 / 6.0);
    float frame = smoothstep(0.35, 0.75, Hole);
    float r = mix(rSquare, rFrame, frame);

    float ang = atan(c.y, c.x);
    vec2 ad = vec2(cos(ang), sin(ang));
    float wob = fbm(vec3(ad * 1.7, AstralTime * 0.35)) - 0.5;
    float wisp = fbm(vec3(c * 3.0, AstralTime * 0.6 + 4.0)) - 0.5;
    float jitter = Strain * 0.06 * sin(AstralTime * 23.0 + ang * 7.0);
    // ragged, but gentler along the border so the band never vanishes
    float edgeR = Hole * (1.0 + mix(0.38, 0.1, frame) * wob) + mix(0.14, 0.06, frame) * wisp + jitter;
    float inside = 1.0 - smoothstep(edgeR - 0.02, edgeR + 0.02, r);
    float fadeR = max(edgeR, 0.02); // the ragged edge can dip below nothing while the rift is almost shut
    float rimD = abs(r - edgeR);
    float rim = exp(-rimD * 20.0) * step(0.001, Hole + 0.2);

    float ca = 0.004 * Mix + 0.035 * rim;
    vec3 world = scene(tc, ca) * (1.0 - lensCore);
    vec3 worldOut = world;
    if (Mix > 0.001) {
        vec3 graded = astralWorld(world, tc);
        // the vignette hugs the border; as the cord nears its end it reaches further in and goes all the way to black
        graded *= mix(1.0, mix(0.6, 0.0, Strain), smoothstep(fadeR * mix(0.4, 0.15, Strain), fadeR, r) * Mix);
        worldOut = mix(world, graded, Mix);
    }

    float outside = (1.0 - inside) * VoidAlpha;
    // near the end of the cord the stars seep in ahead of the border, so the world fades out into them
    float seep = smoothstep(fadeR * 0.3, fadeR, r);
    outside = max(outside, seep * seep * Strain * Mix * 0.9);
    vec3 col = worldOut;
    if (outside > 0.001) {
        vec3 v = astralVoid(viewDir(tc));
        col = worldOut * (1.0 - outside * mix(0.75, 1.0, Strain)) + v * outside;
    }

    // by day the world under the rim would drown its colours in white: it steps back there
    col *= 1.0 - 0.72 * max(rim, smoothstep(edgeR - 0.03, edgeR + 0.05, r)) * smoothstep(0.25, 0.75, luma(col));
    // the rim: a blue-white wisp, flushing rose under strain, fringed red and cyan
    vec3 rimCol = mix(vec3(0.45, 0.62, 1.0), vec3(1.0, 0.45, 0.62), Strain);
    float wispy = 0.6 + 0.8 * fbm(vec3(c * 6.0, AstralTime * 0.9));
    col += rimCol * rim * wispy * 1.1;
    col += vec3(1.0) * pow(rim, 5.0) * 0.5;
    col.r += exp(-abs(r - edgeR - 0.025) * 30.0) * 0.18;
    col.b += exp(-abs(r - edgeR + 0.025) * 30.0) * 0.22;

    // on the physical plane the astral look is only a faint veil, until the projection is about to end
    if (Strength < 0.999) col = mix(pick(tc).rgb * (1.0 - lensCore), col, Strength);

    // a power in use: the rim flares and throws crackling arcs inward
    if (Power > 0.001) {
        float arcN = fbm(vec3(ad * 5.0 + c * 2.5, AstralTime * 3.0));
        float reach = exp(-max(edgeR - r, 0.0) * 5.0) * (1.0 - smoothstep(edgeR, edgeR + 0.06, r));
        float arcs = (1.0 - smoothstep(0.0, 0.03, abs(arcN - 0.5))) * reach;
        float flick = 0.6 + 0.4 * sin(AstralTime * 37.0 + ang * 5.0);
        col += vec3(0.62, 0.8, 1.0) * arcs * Power * flick;
        col += rimCol * rim * Power * 0.8 + vec3(1.0) * pow(rim, 4.0) * Power * 0.4;
    }

    // danger: the edges flush red toward a hostile creature, and throb like a heartbeat when the body is threatened
    if (Danger.x > 0.001 || Danger.w > 0.001) {
        float edgeM = smoothstep(0.4, 1.1, r);
        vec2 dd = Danger.yz;
        float facing = length(dd) > 0.01 ? max(dot(c / max(length(c), 1e-4), normalize(dd)), 0.0) : 0.5;
        float lobe = 0.3 + 0.7 * facing * facing;
        float pulse = 0.75 + 0.25 * sin(AstralTime * (4.0 + 6.0 * Danger.x));
        float veins = 0.7 + 0.6 * fbm(vec3(c * 4.0, AstralTime * 0.5));
        float a = clamp(edgeM * lobe * Danger.x * pulse * veins, 0.0, 0.85);
        vec3 crimson = vec3(0.95, 0.12, 0.22);
        col = mix(col, col * vec3(1.0, 0.45, 0.5) + crimson * 0.35, a);
        float beat = pow(max(sin(AstralTime * 5.2), 0.0), 16.0) + 0.6 * pow(max(sin(AstralTime * 5.2 - 0.9), 0.0), 16.0);
        col += crimson * edgeM * edgeM * Danger.w * beat * 0.55;
    }

    // teleporting: the edges smear toward the middle with split colour, and at the peak a flash hides the jump
    if (Warp > 0.001) {
        vec2 d = tc - 0.5;
        float ew = smoothstep(0.2, 1.15, length(c));
        float amt = 0.18 * Warp * ew;
        float split = 0.014 * Warp * ew;
        vec3 smear = vec3(0.0);
        for (int i = 0; i < 10; i++) {
            vec2 uv = tc - d * amt * (float(i) / 9.0);
            smear += vec3(pick(uv + d * split).r, pick(uv).g, pick(uv - d * split).b);
        }
        col = mix(col, smear / 10.0, clamp(ew * 1.4 * Warp, 0.0, 1.0));
        col += vec3(0.55, 0.42, 1.0) * ew * ew * Warp * 0.35;
        col = mix(col, vec3(0.86, 0.8, 1.0), smoothstep(0.82, 1.0, Warp) * 0.85);
    }

    fragColor = vec4(kicks(col), 1.0);
}
