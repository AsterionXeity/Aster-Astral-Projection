#version 150

// The heavens (asterian_astral): the first of the two screen passes, done to the world before anything bends it.
// When a constellation is called down or a black hole opens, the world lies in deep night: a galaxy, auroras and falling
// stars fill the sky, what shines throws its light over the ground and into the air, and waves run out over the land.
// A black hole winds that sky up around itself. While projecting, a quieter astral sky shows through the ordinary one.
// Everything here is worked out from the depth of the picture, so it is the same with and without a shader pack.

uniform sampler2D DiffuseSampler;
uniform sampler2D KeepDepth;   // the world's depth, kept from before the hand was drawn
uniform sampler2D HandDepth;   // the depth after it: nearer than nothing only where the hand is
uniform vec2 InSize;
uniform vec2 OutSize;
uniform float AstralTime;
uniform mat4 InvProjView;
uniform vec3 CamPos;           // the eye's place in the world, wrapped
uniform vec4 Night;            // x: how deep the night is, y: how much of it is a black hole's, z: how much the shader must darken by itself, w: whether there is a sky to fill
uniform vec4 Well;             // xyz: the way to the black hole, w: how strongly it winds up the sky
uniform vec2 WellAt;           // x: how far away it is, y: how far its whirlpool has turned
uniform vec4 Gate;             // the opened sky of a constellation: xyz from the eye, w how wide; the galaxy keeps quiet inside it
uniform float Spirit;          // 0..1 while projecting: the astral sky
uniform vec4 Lamp0;            // lights: xyz from the eye, w reach
uniform vec4 Lamp1;
uniform vec4 Lamp2;
uniform vec4 Lamp3;
uniform vec4 LampCol0;         // rgb, and how much it hangs in the air
uniform vec4 LampCol1;
uniform vec4 LampCol2;
uniform vec4 LampCol3;
uniform vec4 Wave0;            // waves over the land: xyz from the eye, w how far out
uniform vec4 Wave1;
uniform vec4 WaveCol0;         // rgb, strength
uniform vec4 WaveCol1;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

const float PI = 3.14159265;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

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

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash13(i), hash13(i + vec3(1.0, 0.0, 0.0)), f.x), mix(hash13(i + vec3(0.0, 1.0, 0.0)), hash13(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
               mix(mix(hash13(i + vec3(0.0, 0.0, 1.0)), hash13(i + vec3(1.0, 0.0, 1.0)), f.x), mix(hash13(i + vec3(0.0, 1.0, 1.0)), hash13(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 5; i++) {
        v += amp * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        amp *= 0.5;
    }
    return v;
}

// ---------------------------------------------------------------- where things are

vec3 unproject(vec2 uv, float depth) {
    vec4 p = InvProjView * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

vec3 rotateAbout(vec3 v, vec3 axis, float a) {
    float c = cos(a);
    float s = sin(a);
    return v * c + cross(axis, v) * s + axis * dot(axis, v) * (1.0 - c);
}

// ---------------------------------------------------------------- the sky

// one layer of stars; px is a pixel's width in this layer's cells, so no star is ever thinner than a pixel
vec3 stars(vec3 d, float scale, float share, float px) {
    vec3 p = d * scale;
    vec3 cell = floor(p);
    vec3 h = hash33(cell);
    if (h.x > share) return vec3(0.0);
    vec3 q = p - (cell + 0.25 + 0.5 * hash33(cell + 7.31));
    float dist = length(q);
    float big = 0.05 + 0.11 * h.y * h.y;
    float w = max(big, px * 0.9);
    float core = exp(-dist * dist / (w * w)) * min(1.0, (big * big) / (px * px * 0.81) + 0.35);
    float tw = 0.65 + 0.35 * sin(AstralTime * (1.1 + h.y * 4.0) + h.z * 6.283);
    vec3 tint = mix(vec3(0.62, 0.74, 1.0), mix(vec3(1.0, 0.82, 0.95), vec3(0.86, 0.70, 1.0), fract(h.z * 7.0)), smoothstep(0.45, 0.9, h.z));
    // the great ones carry a four-pointed gleam
    float flare = 0.0;
    if (h.y > 0.78) {
        vec3 east = normalize(cross(vec3(0.0, 1.0, 0.0), d) + vec3(1.0e-4, 0.0, 0.0));
        vec3 north = cross(d, east);
        float qx = abs(dot(q, east));
        float qy = abs(dot(q, north));
        float thin = max(0.012, px * 0.6);
        flare = (exp(-qx / thin) * exp(-qy * 13.0) + exp(-qy / thin) * exp(-qx * 13.0)) * 0.7;
    }
    return tint * (core * (0.55 + 1.3 * h.y) + flare) * tw;
}

// curtains of light hanging over the horizon
vec3 aurora(vec3 d) {
    if (d.y < 0.03) return vec3(0.0);
    vec3 sum = vec3(0.0);
    float jitter = hash13(vec3(gl_FragCoord.xy, 1.0)) * 0.7;
    for (int i = 0; i < 14; i++) {
        float f = (float(i) + jitter) / 14.0;
        vec2 q = d.xz * (0.9 + f * 0.75) / (d.y * 1.6 + 0.32);
        float bend = noise(vec3(q * 0.55, AstralTime * 0.05)) * 2.6;
        float n = noise(vec3(q.x * 1.1 + bend, q.y * 1.1 - bend * 0.7, AstralTime * 0.07));
        float fold = 1.0 - abs(n - 0.5) * 2.0;
        fold = pow(fold, 14.0);
        float along = 0.35 + 0.65 * noise(vec3(q * 5.0 + bend, AstralTime * 0.5));
        vec3 c = mix(vec3(0.16, 0.62, 1.0), vec3(0.62, 0.22, 1.0), smoothstep(0.0, 0.55, f));
        c = mix(c, vec3(1.0, 0.34, 0.78), smoothstep(0.6, 1.0, f));
        sum += c * fold * along * exp(-f * 2.2);
    }
    return sum * 0.30 * smoothstep(0.03, 0.22, d.y) * (1.0 - 0.45 * smoothstep(0.6, 1.0, d.y));
}

// stars that fall by themselves while the heavens are open
vec3 shooting(vec3 d) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        float t = AstralTime * (0.55 + fi * 0.07) + fi * 0.37;
        float id = floor(t);
        float f = fract(t);
        vec3 h = hash33(vec3(id, fi * 3.7, 5.1));
        float lon = h.x * 2.0 * PI;
        float lat = 0.35 + h.y * 0.9;
        vec3 a = vec3(cos(lon) * cos(lat), sin(lat), sin(lon) * cos(lat));
        vec3 side = normalize(cross(a, vec3(0.0, 1.0, 0.0)));
        vec3 dir = normalize(side * (h.z * 2.0 - 1.0) - cross(side, a) * 0.8 - a * 0.1);
        float run = smoothstep(0.0, 1.0, min(1.0, f * 2.2)) * 0.75;
        vec3 head = normalize(a + dir * run);
        vec3 n = normalize(cross(a, head + dir * 1.0e-3));
        float off = abs(dot(d, n));
        float ahead = dot(d - head, dir);
        float tail = smoothstep(-0.34, 0.0, ahead) * (1.0 - step(0.004, ahead)) * step(0.0, dot(d, head));
        float life = smoothstep(0.0, 0.08, f) * (1.0 - smoothstep(0.38, 0.62, f));
        sum += (vec3(0.9, 0.95, 1.0) * exp(-off * 900.0) + vec3(0.45, 0.5, 1.0) * exp(-off * 170.0) * 0.4) * tail * tail * life;
    }
    return sum * 1.6;
}

vec3 galaxy(vec3 d, float px, float grand) {
    // the river of stars, with its dark lanes and its burning heart
    vec3 pole = normalize(vec3(0.62, 0.34, -0.70));
    float b = dot(d, pole);
    float n = fbm(d * 3.1 + vec3(0.0, AstralTime * 0.006, 0.0));
    float n2 = fbm(d * 7.0 + vec3(5.2, 1.3, AstralTime * 0.01));
    float band = exp(-pow((b + (n - 0.5) * 0.22) * 3.4, 2.0));
    float lane = smoothstep(0.40, 0.66, n2 + exp(-b * b * 160.0) * 0.12);
    float heart = pow(max(dot(d, normalize(vec3(-0.52, 0.62, -0.16))), 0.0), 7.0);
    vec3 river = mix(vec3(0.16, 0.24, 0.72), vec3(0.62, 0.30, 0.86), n);
    river = mix(river, vec3(1.0, 0.74, 0.90), heart * 0.75);
    vec3 col = river * band * (0.22 + 0.9 * n * n2 * 2.0) * (1.0 - 0.78 * lane) * (0.55 + 0.9 * heart);
    // clouds of colour away from it
    vec3 neb = mix(vec3(0.30, 0.08, 0.55), vec3(0.06, 0.24, 0.66), n2);
    col += neb * pow(smoothstep(0.46, 0.86, n), 1.4) * 0.55;
    col += vec3(0.85, 0.22, 0.62) * pow(smoothstep(0.52, 0.9, n2 * (0.55 + n)), 2.0) * 0.28;
    if (grand > 0.01) col += aurora(d) * grand;
    // clouds of light never burn out to white; only stars may
    col = 0.66 * (1.0 - exp(-col * 1.45));
    col += stars(d, 34.0, 0.10, px * 34.0) * 1.7;
    col += stars(d, 85.0, 0.10 + 0.05 * band, px * 85.0) * 1.0;
    col += stars(d, 170.0, 0.07 + 0.20 * band, px * 170.0) * (0.45 + 0.4 * band);
    if (grand > 0.01) col += shooting(d) * (1.0 - Night.y) * grand;
    return col;
}

// ---------------------------------------------------------------- light on the land

vec3 lampOn(vec3 p, vec3 n, float flatness, vec3 base, vec3 dir, float dist, vec4 lamp, vec4 lc) {
    if (lamp.w < 0.01) return vec3(0.0);
    vec3 to = lamp.xyz - p;
    float d = length(to);
    float x = clamp(1.0 - d / lamp.w, 0.0, 1.0);
    float fall = x * x / (1.0 + pow(d / lamp.w * 3.2, 2.0)) * smoothstep(0.05, 0.11, d / lamp.w);
    float facing = mix(0.22 + 0.78 * max(dot(n, to / max(d, 1.0e-3)), 0.0), 0.6, flatness);
    vec3 lit = base * lc.rgb * fall * facing * 2.6;
    // light hanging in the air between the eye and what is behind it
    float along = dot(dir, lamp.xyz);
    float s = 1.0 / sqrt(max(dot(lamp.xyz, lamp.xyz) - along * along, 0.0) + 1.2 + lamp.w * 0.05);
    float air = s * (atan((dist - along) * s) + atan(along * s));
    return lit + lc.rgb * lc.w * air * 0.11;
}

vec3 wave(vec3 p, vec3 n, vec4 w, vec4 wc) {
    if (wc.w < 0.002) return vec3(0.0);
    float d = length(p - w.xyz);
    float behind = w.w - d;
    float front = exp(-behind * behind * 1.6);
    float second = exp(-pow(behind - 3.0, 2.0) * 3.0) * 0.35;
    float wake = step(0.0, behind) * exp(-behind * 0.16);
    // the front lights the edges of the blocks it has just passed, and leaves glitter in them
    vec3 g = p + CamPos + n * 0.02;
    vec3 e = 0.5 - abs(fract(g) - 0.5);
    e += abs(n) * 10.0;
    float width = 0.02 + length(p) * 0.0016;
    float grid = 1.0 - smoothstep(width * 0.5, width * 1.6, min(e.x, min(e.y, e.z)));
    vec3 cell = floor(g * 4.0);
    float spark = step(0.965, hash13(cell)) * (0.5 + 0.5 * sin(AstralTime * 9.0 + hash13(cell + 3.0) * 6.283));
    float fadeOut = 1.0 - smoothstep(70.0, 150.0, length(p));
    return (wc.rgb * (front * 0.9 + second) + vec3(1.0) * front * front * 0.35 + wc.rgb * wake * (grid * 0.75 * fadeOut + spark * 0.8)) * wc.w;
}

void main() {
    vec3 raw = texture(DiffuseSampler, texCoord).rgb;
    float lamps = Lamp0.w + Lamp1.w + Lamp2.w + Lamp3.w;
    float depth = texture(KeepDepth, texCoord).r;
    float after = texture(HandDepth, texCoord).r;
    bool hand = after < 0.99999 && abs(after - depth) > 1.0e-6;
    // the alpha tells the next pass what this is: 0 the sky, a half your own arm, 1 the world
    if (Night.x < 0.002 && Spirit < 0.002 && lamps < 0.01 && WaveCol0.w < 0.002 && WaveCol1.w < 0.002) {
        fragColor = vec4(raw, hand ? 0.5 : 1.0);
        return;
    }
    bool sky = depth > 0.9999999 && !hand;
    vec3 eye = unproject(texCoord, 0.0);
    vec3 dir = normalize(unproject(texCoord, 0.6) - eye);
    float pixel = length(fwidth(dir));
    vec3 p = sky ? dir * 400.0 : unproject(texCoord, depth);
    if (hand) p = dir * 0.8;
    float dist = length(p);

    float N = Night.x;
    float hole = Night.y * N;
    float bright = smoothstep(0.55, 0.98, max(raw.r, max(raw.g, raw.b)));
    vec3 col = raw;
    if (N > 0.002) {
        // the land sinks into blue darkness; what shines by itself keeps its light
        float l = luma(raw);
        vec3 cool = mix(raw, vec3(l), 0.35 + 0.25 * Night.y);
        vec3 own = mix(vec3(0.46, 0.50, 0.86), vec3(0.13, 0.15, 0.34), Night.z);
        own = mix(own, own * vec3(0.72, 0.58, 0.86), Night.y);
        vec3 dark = cool * own;
        dark *= mix(1.0, 0.55, smoothstep(18.0, 130.0, dist) * (sky ? 0.4 : 1.0));
        float keep = bright * (sky ? 1.0 - 0.85 * Night.z : 1.0 - 0.55 * Night.z);
        col = mix(raw, mix(dark, raw, keep), N);
    }

    vec3 toHole = Well.xyz;
    float ang = acos(clamp(dot(dir, toHole), -1.0, 1.0));
    if (Well.w > 0.002) {
        // a black hole drinks the light: the further you look from it, the less is left
        col *= 1.0 - 0.42 * hole * smoothstep(0.25, 1.7, ang) * (1.0 - bright * 0.6);
    }

    if (sky && Night.w > 0.002 && (N > 0.002 || Spirit > 0.002)) {
        vec3 sd = dir;
        // the sky is drawn round the hole only near it, and keeps its place everywhere else: turned as a whole about a hole that moves, it would reel
        if (Well.w > 0.002) sd = normalize(rotateAbout(dir, toHole, Well.w * (0.34 / (ang + 0.22)) * (1.0 - smoothstep(0.5, 1.5, ang))));
        // and all of it wheels slowly about the zenith
        sd = normalize(rotateAbout(sd, vec3(0.0, 1.0, 0.0), WellAt.y));
        float px = pixel * (Well.w > 0.002 ? 1.6 : 1.0);
        vec3 g = galaxy(sd, px, N * (1.0 - 0.55 * Night.y));
        if (Gate.w > 0.1 && Gate.y > 0.5 && dir.y > 0.02) {
            vec2 at = dir.xz * (Gate.y / dir.y) - Gate.xz;
            g *= mix(1.0, 0.10, 1.0 - smoothstep(0.90, 1.04, length(at) / Gate.w));
        }
        float up = smoothstep(-0.03, 0.20, dir.y);
        float a = max(N, Spirit * 0.75) * up * Night.w;
        // by day the astral sky first quietens the blue it shows through
        col *= 1.0 - 0.55 * Spirit * (1.0 - N) * up * Night.w;
        float room = 1.0 - smoothstep(0.35, 0.95, luma(col));
        col += g * a * room * mix(0.85, 1.35, N);
    }

    // the lay of the land, from the depths around this pixel
    vec3 n = vec3(0.0, 1.0, 0.0);
    float flatness = 1.0;
    bool lit = lamps > 0.01 || WaveCol0.w > 0.002 || WaveCol1.w > 0.002;
    if (lit && !sky && !hand) {
        vec3 r1 = unproject(texCoord + vec2(oneTexel.x, 0.0), texture(KeepDepth, texCoord + vec2(oneTexel.x, 0.0)).r) - p;
        vec3 r0 = p - unproject(texCoord - vec2(oneTexel.x, 0.0), texture(KeepDepth, texCoord - vec2(oneTexel.x, 0.0)).r);
        vec3 u1 = unproject(texCoord + vec2(0.0, oneTexel.y), texture(KeepDepth, texCoord + vec2(0.0, oneTexel.y)).r) - p;
        vec3 u0 = p - unproject(texCoord - vec2(0.0, oneTexel.y), texture(KeepDepth, texCoord - vec2(0.0, oneTexel.y)).r);
        vec3 dx = dot(r1, r1) < dot(r0, r0) ? r1 : r0;
        vec3 dy = dot(u1, u1) < dot(u0, u0) ? u1 : u0;
        vec3 cr = cross(dx, dy);
        float cl = length(cr);
        if (cl > 1.0e-12) {
            n = cr / cl;
            if (dot(n, dir) > 0.0) n = -n;
            flatness = smoothstep(60.0, 140.0, dist);
        }
    }
    if (lamps > 0.01) {
        float l = luma(raw);
        vec3 base = mix(vec3(1.0), clamp(raw / max(l, 0.02), 0.0, 2.2), 0.6) * (0.16 + 0.84 * sqrt(clamp(l, 0.0, 1.0)));
        if (sky) base = vec3(0.0);
        vec3 light = lampOn(p, n, flatness, base, dir, dist, Lamp0, LampCol0) + lampOn(p, n, flatness, base, dir, dist, Lamp1, LampCol1)
                   + lampOn(p, n, flatness, base, dir, dist, Lamp2, LampCol2) + lampOn(p, n, flatness, base, dir, dist, Lamp3, LampCol3);
        light *= 0.22 + 0.78 * N;
        light /= 1.0 + luma(light) * 1.3;
        col += light * (1.0 - 0.6 * smoothstep(0.6, 1.0, luma(col)));
    }
    if (!sky && !hand) col += wave(p, n, Wave0, WaveCol0) + wave(p, n, Wave1, WaveCol1);

    // the eye strains at the dark
    vec2 c = (texCoord - 0.5) * 2.0;
    col *= 1.0 - N * (0.34 + 0.16 * Night.y) * smoothstep(0.55, 1.55, length(c));
    fragColor = vec4(max(col, 0.0), sky ? 0.0 : hand ? 0.5 : 1.0); // the next pass draws no outlines round stars
}
