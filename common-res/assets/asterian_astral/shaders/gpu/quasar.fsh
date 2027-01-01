#version 150
// A hole in space with its burning disc and its jets. Light is followed step by step as it bends round it, so the far
// side of the disc is seen lifted over the top and under the bottom, and the land and stars behind run round its edge.
uniform float R;        // the horizon, in blocks
uniform vec3 Axis;
uniform vec4 Disc;      // inner and outer edge (in horizons), brightness, thickness
uniform vec4 Jet;       // brightness, half width (in horizons), length up, length down
uniform vec3 Hot;
uniform vec3 Warm;
uniform vec3 Cold;
uniform float Spin;     // how far the disc has turned
uniform float Pull;     // how strongly light bends (1: as it should)
uniform float Flare;    // 1: jets that flare off the edge of the shadow inside a wide cone of light, 0: a plain beam
uniform float Shine;    // light of the ring round the shadow
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl

// beyond this light runs straight; and how wide the shadow is, seen from d horizons off
const float FIELD = 18.0;
float shadowAt(float d) {
    return 2.57 - 0.25 / d;
}

// three octaves are enough for gas that streams past
float fbm3b(vec3 p) {
    return 0.55 * n3(p) + 0.28 * n3(p.yzx * 2.03 + 11.7) + 0.14 * n3(p.zxy * 4.1 + 5.3);
}

vec3 jets(vec3 o, vec3 rd, float far, float cut, bool dark, float jit) {
    if (Jet.x <= 0.0) return vec3(0.0);
    float oa = dot(o, Axis), da = dot(rd, Axis);
    vec3 op = o - Axis * oa, dp = rd - Axis * da;
    float a = dot(dp, dp), b = dot(op, dp), wide = Jet.y * 2.6, c = dot(op, op) - wide * wide;
    float q = b * b - a * c;
    if (q <= 0.0 || a < 1.0e-6) return vec3(0.0);
    q = sqrt(q);
    float t0 = max((-b - q) / a, 0.0), t1 = min((-b + q) / a, far);
    // only as long as the jets are
    float h0 = (-Jet.w - oa) / da, h1 = (Jet.z - oa) / da;
    if (abs(da) > 1.0e-4) {
        t0 = max(t0, min(h0, h1));
        t1 = min(t1, max(h0, h1));
    }
    if (dark) t1 = min(t1, cut);
    if (t1 <= t0) return vec3(0.0);
    vec3 sum = vec3(0.0);
    const int N = 30;
    float dt = (t1 - t0) / float(N);
    vec3 side = normalize(abs(Axis.y) < 0.95 ? cross(Axis, vec3(0, 1, 0)) : cross(Axis, vec3(1, 0, 0))), over = cross(Axis, side);
    for (int i = 0; i < N; i++) {
        vec3 p = o + rd * (t0 + (float(i) + jit) * dt);
        float h = dot(p, Axis), ah = abs(h);
        if (ah < 0.7) continue;
        vec3 r = p - Axis * h;
        float len = h > 0.0 ? Jet.z : Jet.w;
        float w = mix(0.3, Jet.y, smoothstep(0.5, 11.0, ah)), x = length(r) / w;
        float an = atan(dot(r, side), dot(r, over));
        float flow = ah * 0.55 - Time * 9.0, tw = an + ah * 0.25 - Time * 2.0;
        // hair-fine threads of plasma drawn out along the way it goes, in two sizes, and a thin haze between them
        vec3 q = vec3(cos(tw) * x, sin(tw) * x, 0.0);
        float a1 = 1.0 - abs(2.0 * n3(q * 4.2 + vec3(0.0, 0.0, flow * 0.30)) - 1.0), a2 = 1.0 - abs(2.0 * n3(q.yxz * 9.5 + vec3(7.0, 3.0, flow * 0.55)) - 1.0);
        float threads = pow(a1, 16.0) * 1.7 + pow(a2, 12.0) * 1.0;
        float knots = 0.45 + 1.1 * smoothstep(0.45, 0.8, n2(vec2(flow * 0.32, h > 0.0 ? 3.0 : 9.0)));
        float core = exp(-x * x * 150.0) * 4.2, haze = exp(-x * x * 3.2) * 0.05, veil = exp(-x * x * 1.5);
        // bright strands wound about it
        float wind = an - ah * 0.42 + Time * 5.0, back = an + ah * 0.31 - Time * 3.4;
        float thread = pow(0.5 + 0.5 * cos(wind * 2.0), 60.0) * exp(-(x - 0.8) * (x - 0.8) * 90.0) * 5.0
                     + pow(0.5 + 0.5 * cos(back * 3.0), 60.0) * exp(-(x - 0.5) * (x - 0.5) * 110.0) * 3.0;
        float end = 1.0 - smoothstep(len * 0.72, len, ah);
        sum += (mix(vec3(1.0), Hot, 0.55) * core * knots + Hot * thread + mix(Warm, Hot, a2 * 0.8) * threads * veil * 0.9 + mix(Cold, Warm, 0.7) * haze) * end * dt / w;
    }
    return sum * Jet.x;
}

// The jets of a hole that stands by itself: each leaves the edge of the shadow like the mouth of a trumpet, draws together
// into a white-hot thread, and frays into crackling light further out, all inside a hollow cone of violet wind.
vec3 plume(vec3 o, vec3 rd, float far, float miss, float back) {
    // it is laid out for a shadow four wide
    float shadow = shadowAt(length(o)) * 1.5;
    o *= 1.5;
    far *= 1.5;
    miss *= 1.5;
    float over = miss - shadow;
    if (Jet.x <= 0.0 || over <= 0.0) return vec3(0.0);
    vec3 sum = vec3(0.0);
    float oa = dot(o, Axis), da = dot(rd, Axis), e = dot(rd, o), den = max(1.0 - da * da, 1.0e-4);
    float rim = smoothstep(0.0, 0.10, over);

    // the thread: where the look passes the axis nearest
    float t = (da * oa - e) / den, h = (oa - da * e) / den, ah = abs(h), len = h > 0.0 ? Jet.z : Jet.w;
    if (t > 0.0 && t < far && ah < len) {
        float x = dot(o, normalize(cross(rd, Axis))), wx = max(fwidth(x), 0.004);
        // over the land it meets it thins out, and far off it fades
        float on = clamp((far - t) * 1.5, 0.0, 1.0) * (1.0 - smoothstep(len * 0.35, len, ah)) * smoothstep(0.02, 0.10, den);
        float run = ah * 0.9 - Time * 9.0;
        // the mouth hugs the edge of the shadow; the throat is narrow, and it widens a little on its way
        float mouth = exp(-over * 1.25), throat = 0.12 + 0.016 * ah + 0.16 * exp(-over * 0.30), w = throat + 2.1 * mouth * mouth * mouth + 0.45 * mouth;
        float body = exp(-pow(abs(x) / w, 2.4)), heart = exp(-x * x / (throat * throat * 0.16 + wx * wx));
        float pulse = 0.65 + 0.7 * smoothstep(0.35, 0.85, n2(vec2(run * 0.35, h > 0.0 ? 3.0 : 9.0)));
        float young = exp(-ah * 0.075);
        sum += mix(Hot, vec3(1.0), 0.75) * body * (0.60 + 3.2 * mouth) * mix(0.35, 1.0, young) * on;
        sum += vec3(1.0) * heart * 2.6 * pulse * (0.25 + 0.75 * young) * on;
        // a soft glow about it, drawn out along the way it goes
        float veil = exp(-abs(x) / (0.55 + 0.05 * ah));
        sum += mix(Warm, Hot, 0.25) * veil * (0.30 + 0.45 * n2(vec2(x * 5.0, run * 0.22))) * 0.55 * on;
        // it frays: arcs that jump about the thread, wilder the further out
        float wild = smoothstep(5.0, 15.0, ah);
        if (wild > 0.0) for (int i = 0; i < 6; i++) {
            float k = float(i), at = ah * (0.55 + 0.13 * k) - Time * (7.0 + 1.3 * k) + k * 31.0;
            float path = (n2(vec2(at * 0.55, k * 7.0)) - 0.5) * 1.7 + (n2(vec2(at * 2.3, k * 7.0 + 3.0)) - 0.5) * 0.55 + (n2(vec2(at * 7.1, k * 7.0 + 5.0)) - 0.5) * 0.34 + (n2(vec2(at * 17.0, k * 7.0 + 8.0)) - 0.5) * 0.16;
            float q = abs(x - path * (0.35 + 0.030 * ah) * wild), fine = 0.030 + wx * 0.9;
            float lit = smoothstep(0.35, 0.7, n2(vec2(ah * 0.35 - Time * 5.0, k * 13.0 + floor(Time * 9.0) * 1.7)));
            sum += (mix(Hot, vec3(1.0), 0.5) * exp(-q * q / (fine * fine)) * 1.25 + Warm * exp(-q * 7.0) * 0.28) * lit * wild * on;
        }
    }

    // the cone: a wall of wind, seen edge-on at its sides and so brightest there
    vec3 op = o - Axis * oa, dp = rd - Axis * da;
    vec3 side = normalize(abs(Axis.y) < 0.95 ? cross(Axis, vec3(0, 1, 0)) : cross(Axis, vec3(1, 0, 0))), over1 = cross(Axis, side);
    for (int s = 0; s < 2; s++) {
        float sg = s == 0 ? 1.0 : -1.0, a0 = 2.3, b0 = 0.30, reach = (s == 0 ? Jet.z : Jet.w) * 0.8;
        float ha = a0 + b0 * sg * oa, hb = b0 * sg * da;
        float A = dot(dp, dp) - hb * hb, B = dot(op, dp) - ha * hb, C = dot(op, op) - ha * ha, D = B * B - A * C;
        if (D <= 0.0 || abs(A) < 1.0e-5) continue;
        D = sqrt(D);
        // the mist it holds in, thickest along its heart
        float m0 = max(min((-B - D) / A, (-B + D) / A), 0.0), m1 = min(max((-B - D) / A, (-B + D) / A), far);
        if (A > 0.0 && m1 > m0) {
            float tm = 0.5 * (m0 + m1), ym = sg * (oa + da * tm);
            if (ym > 0.5 && ym < reach) {
                vec3 rm = op + dp * tm;
                float wide = a0 + b0 * ym, cloud = fbm3b(vec3(dot(rm, side), dot(rm, over1), 0.0) / wide * 2.4 + vec3(0.0, 0.0, ym * 0.10 - Time * 1.4));
                sum += mix(Warm, vec3(0.62, 0.16, 1.0), cloud) * smoothstep(0.25, 0.75, cloud) * min((m1 - m0) / wide, 2.5) * smoothstep(0.5, 5.0, ym) * pow(1.0 - ym / reach, 1.6) * 0.16;
            }
        }
        for (int j = 0; j < 2; j++) {
            float tt = (-B + (j == 0 ? -D : D)) / A;
            if (tt <= 0.3 || tt >= far) continue;
            float y = sg * (oa + da * tt);
            if (y < 0.5 || y > reach) continue;
            vec3 r = op + dp * tt, n = normalize(r - sg * Axis * b0 * length(r));
            float thin = 1.0 / (abs(dot(n, rd)) + 0.24), an = atan(dot(r, side), dot(r, over1)) + y * 0.035 * sg;
            vec2 c = vec2(cos(an), sin(an));
            float go = y * 0.16 - Time * 2.1;
            // streaks drawn out along it
            float st = n3(vec3(c * 5.0, go)) * 0.6 + n3(vec3(c * 15.0, go * 1.5 + 9.0)) * 0.4, fine = n3(vec3(c * 46.0, go * 2.0 + 20.0));
            float wall = (smoothstep(0.34, 0.80, st) + 0.10) * (0.55 + 0.9 * fine * fine);
            // rings that run up it, close to the hole
            wall += pow(0.5 + 0.5 * cos(y * 5.0 - Time * 6.0), 14.0) * exp(-y * 0.24) * 0.35;
            float fade = smoothstep(0.5, 4.0, y) * pow(1.0 - y / reach, 1.4) * clamp((far - tt) * 0.8, 0.0, 1.0) * smoothstep(0.3, 4.0, tt);
            vec3 col = mix(mix(Hot, Warm, smoothstep(1.0, 7.0, y)), mix(Warm, vec3(0.62, 0.12, 0.95), 0.5), smoothstep(0.2, 0.9, st));
            sum += col * wall * thin * fade * 0.52;
        }
    }
    return sum * Jet.x * rim * back;
}

vec4 disc(vec3 p, vec3 v, float r, float h, vec3 side, vec3 over) {
    float inner = Disc.x, outer = Disc.y;
    float thick = Disc.w * r * (0.5 + 0.5 * smoothstep(inner, outer, r));
    float y = h / thick;
    if (y * y > 6.0 || r < inner * 0.8 || r > outer) return vec4(0.0);
    vec3 q = p - Axis * h;
    float an = atan(dot(q, side), dot(q, over));
    float om = 7.0 * pow(r, -1.5);
    // it turns faster further in; two copies of the pattern take turns, so it never winds up
    float cyc = Spin * 0.12, f = fract(cyc), g = fract(cyc + 0.5);
    float lr = log(r) * 5.5;
    float a1 = an + om * (f - 0.5) * 8.0 + Spin * 0.25, a2 = an + om * (g - 0.5) * 8.0 + Spin * 0.25;
    float n1 = fbm3b(vec3(cos(a1) * 2.2 + lr * 0.35, sin(a1) * 2.2, lr + floor(cyc) * 3.0)), n2a = fbm3b(vec3(cos(a2) * 2.2 + lr * 0.35, sin(a2) * 2.2, lr + 40.0 + floor(cyc + 0.5) * 3.0));
    float n = mix(n1, n2a, abs(f * 2.0 - 1.0));
    float streak = mix(n3(vec3(lr * 7.0, cos(a1) * 1.3, sin(a1) * 1.3)), n3(vec3(lr * 7.0, cos(a2) * 1.3, sin(a2) * 1.3)), abs(f * 2.0 - 1.0));
    // only the glow of the gas between the specks that make up the disc: what there is to see in it, they draw
    float dens = (0.30 + 0.34 * smoothstep(0.25, 0.80, n * 0.78 + streak * 0.34)) * exp(-y * y) * smoothstep(inner * 0.8, inner * 1.15, r) * (1.0 - smoothstep(outer * 0.45, outer, r));
    float hot = pow(inner / r, 0.9);
    // what comes toward the eye is brighter and bluer
    vec3 go = normalize(cross(Axis, q));
    // (less than it would be: the whole ring is to shine, not one side of it)
    float beta = min(0.18, 0.30 / sqrt(r)), dop = 1.0 / (1.0 + beta * dot(go, v));
    dop = clamp(dop, 0.7, 1.32);
    vec3 c = mix(Cold, Warm, smoothstep(0.12, 0.45, hot));
    c = mix(c, Hot, smoothstep(0.4, 0.85, hot * dop));
    c = mix(c, vec3(1.0), smoothstep(0.75, 1.3, hot * dop) * 0.6);
    // rings of gas a little denser than the gaps between them
    dens *= 0.75 + 0.35 * smoothstep(0.25, 0.75, n2(vec2(r * 2.1, 4.0)));
    return vec4(c * (0.6 + 2.5 * hot * hot) * dop * dop * dop * dens, dens);
}

uniform float Border; // how much of the glowing edge of the screen is up: it is already in the picture, and is not part of the sky to be bent

void main() {
    vec3 scene = texture(Scene, uv).rgb;
    vec2 size = vec2(textureSize(Scene, 0)), rimmed = vec2(size.y / size.x, 1.0) * 0.07 * Border, toEdge = min(uv, 1.0 - uv) * vec2(size.x / size.y, 1.0);
    float hold = Border * (1.0 - smoothstep(0.03, 0.14, min(toEdge.x, toEdge.y)));
    vec3 rd = look(uv), o = -At / R;
    float far = room(uv) / R, jit = grain(gl_FragCoord.xy);
    float b = -dot(o, rd);
    vec3 near = o + rd * b;
    // how near the look comes to it: with the hole behind the eye, no nearer than the eye itself is
    float miss = b > 0.0 ? length(near) : length(o);
    vec3 light = vec3(0.0), back = scene;
    float left = 1.0;
    bool eaten = false;
    if (miss < FIELD && (b > -FIELD) && b - sqrt(FIELD * FIELD - miss * miss) < far) {
        float in0 = max(0.0, b - sqrt(FIELD * FIELD - miss * miss));
        vec3 p = o + rd * in0, v = rd;
        vec3 side = normalize(abs(Axis.y) < 0.95 ? cross(Axis, vec3(0, 1, 0)) : cross(Axis, vec3(1, 0, 0))), over = cross(Axis, side);
        float h2 = dot(cross(p, v), cross(p, v)), gone = in0, closest = 1.0e3;
        bool land = false;
        for (int i = 0; i < 110; i++) {
            float r = length(p);
            closest = min(closest, r);
            if (r < 1.0) { eaten = true; break; }
            if (r > FIELD * 1.02 && dot(p, v) > 0.0) break;
            float h = dot(p, Axis);
            float dt = clamp(r * 0.13, 0.05, 2.4);
            if (r < Disc.y * 1.05) dt = min(dt, max(Disc.w * r * 0.8, abs(h) * 0.5));
            if (i == 0) dt *= jit;
            // light is not slowed to one pace here: to do that would bend it far too much
            float pace = length(v), dl = dt / pace;
            float edge = 1.0 - smoothstep(FIELD * 0.55, FIELD, r);
            v -= 1.5 * h2 * p / (r * r * r * r * r) * dl * Pull * edge;
            if (Disc.z > 0.0 && r < Disc.y) {
                // it thins out over the last blocks before land it touches, and is not cut off there
                vec4 d = disc(p, v / pace, r, h, side, over) * clamp((far - gone) / (0.25 + 1.5 / R), 0.0, 1.0);
                float k = dt / (Disc.w * r);
                light += left * d.rgb * k * Disc.z;
                left *= exp(-d.a * k * 0.85 * min(1.0, Disc.z));
            }
            p += v * dl;
            gone += dt;
            if (gone > far) { land = true; break; }
        }
        // the shadow is black and nothing else: the near side of the disc is not drawn across it
        if (eaten) back = light = vec3(0.0);
        else if (!land) {
            // where the bent light came from: that part of the picture, if it lies behind
            vec4 q = ProjView * vec4((p + normalize(v) * 400.0) * R + At, 1.0);
            vec2 s = q.xy / max(q.w, 1.0e-4) * 0.5 + 0.5;
            if (q.w > 0.0) {
                s = 1.0 - abs(1.0 - mod(s, 2.0));
                float bent = 1.0 - smoothstep(FIELD * 0.6, FIELD * 0.98, miss);
                s = mix(uv, clamp(s, rimmed, 1.0 - rimmed), bent * (1.0 - hold));
                if (texture(Depth, s).r >= 1.0 || room(s) > length(At) * 0.6) back = beyond(s, uv);
            } else back = scene * 0.3;
        }
        // light that went round it more than once
        if (!eaten && !land) light += mix(Hot, vec3(1.0), 0.5) * Shine * exp(-max(0.0, closest - 1.5) * 9.0) * 2.6 * left;
        // the innermost of the disc, wound round so often that it stands about the shadow as an even ring from wherever it is seen
        float gap = miss - shadowAt(length(o));
        if (!eaten && gap > 0.0) light += (mix(Warm, Hot, exp(-gap * 2.2)) * exp(-gap * 1.9) * 1.15 + vec3(1.0) * exp(-gap * 9.0) * 0.8) * min(Disc.z, 1.5) * clamp(far - b + 1.0, 0.0, 1.0) * smoothstep(-1.0, 1.5, b);
    }
    vec3 c = back * left + light;
    if (Flare > 0.5) c += eaten ? vec3(0.0) : plume(o, rd, far, miss, 1.0);
    else c += jets(o, rd, far, b, eaten, jit);
    c = mix(c, max(c, scene), hold);
    color = vec4(max(c, vec3(0.0)), 1.0);
}
