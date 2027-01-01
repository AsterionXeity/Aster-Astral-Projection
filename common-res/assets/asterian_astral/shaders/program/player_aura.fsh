#version 150

// Asterian Astral: the light around anyone wielding a power, sensed by aura sight or by ESP. A veil of astral fire
// that rises off the body, threaded with crawling arcs and sparks, in the wearer's own colour: no drawn line.
//   DiffuseSampler  the silhouettes, spread softly outward (aura_blur)
//   MaskSampler     the silhouettes themselves
//   SceneSampler    the finished picture, for steeping whoever wields a power in the astral look

uniform sampler2D DiffuseSampler;
uniform sampler2D MaskSampler;
uniform sampler2D SceneSampler;
uniform vec2 InSize;
uniform float AuraTime; // seconds
uniform float Strength;
uniform float Edges;    // how brightly the details on a steeped body are edged
uniform float Inner;    // 1 on your own arm in first person: the light runs over it as well
uniform float Hue;      // 0 = astral blue, 1 = deep violet; in step with the light on the body

// how much of the astral look lies over a body: a tint its skin and armour show through
const float BODY = 0.15;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float valueNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash13(i), b = hash13(i + vec3(1, 0, 0)), c = hash13(i + vec3(0, 1, 0)), d = hash13(i + vec3(1, 1, 0));
    float e = hash13(i + vec3(0, 0, 1)), g = hash13(i + vec3(1, 0, 1)), h = hash13(i + vec3(0, 1, 1)), k = hash13(i + vec3(1, 1, 1));
    return mix(mix(mix(a, b, f.x), mix(c, d, f.x), f.y), mix(mix(e, g, f.x), mix(h, k, f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0, amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * valueNoise(p);
        p = p * 2.07 + vec3(3.1, 7.7, 1.3);
        amp *= 0.5;
    }
    return v;
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

// how deeply a pixel is steeped: the low half of the mask's alpha (core/silhouette.fsh)
float steep(vec2 uv) {
    float code = floor(texture(MaskSampler, uv).a * 255.0 + 0.5);
    return (code - floor(code / 16.0) * 16.0) / 15.0;
}

// brightness beside a pixel; past the body's own edge there is no detail to find
float beside(vec2 uv, float here) {
    return steep(uv) > 0.0 ? luma(texture(SceneSampler, uv).rgb) : here;
}

// the astral look on a body or your own arm: steeped in blue and violet, lit from within, its details edged in bright violet
vec3 astralBody(vec2 uv) {
    vec3 was = texture(SceneSampler, uv).rgb;
    float l = luma(was);
    vec3 tint = mix(vec3(0.32, 0.52, 1.0), vec3(0.66, 0.34, 1.0), clamp(Hue + (uv.y - 0.5) * 0.35, 0.0, 1.0));
    vec3 steeped = tint * (0.3 + 1.25 * l) + tint * tint * 0.22;
    vec2 o = oneTexel * 1.5;
    float tl = beside(uv + vec2(-o.x, o.y), l);
    float tr = beside(uv + vec2(o.x, o.y), l);
    float bl = beside(uv + vec2(-o.x, -o.y), l);
    float br = beside(uv + vec2(o.x, -o.y), l);
    float edge = smoothstep(0.04, 0.22, length(vec2((tr + br) - (tl + bl), (tl + tr) - (bl + br))));
    vec3 col = min(steeped + vec3(0.75, 0.6, 1.0) * edge * Edges, vec3(1.0));
    // glowing eyes stay the brightest thing on it, in their own cyan
    float eyes = smoothstep(0.12, 0.3, min(was.g, was.b) - was.r) * smoothstep(0.6, 0.85, was.g);
    return mix(col, was, eyes);
}

// the astral fire in one place: t is how strong it burns there. Its colour, and how much it covers
vec4 burn(vec3 tint, float t) {
    // pixels as they would be on a 1080p screen, so the aura has the same shape on any
    vec2 px = texCoord * InSize / max(InSize.y / 1080.0, 0.4);
    float rise = AuraTime * 26.0;

    // the veil: smoke of light drifting upward, reaching further where the noise is thick
    float n = fbm(vec3(px.x / 26.0, (px.y - rise) / 40.0, AuraTime * 0.35));
    float lick = clamp((n - 0.28) * 2.3, 0.0, 1.0);
    float veil = pow(t, 1.1) * (0.28 + 1.0 * lick) + pow(t, 4.0) * 0.45;

    // arcs: thin threads that crawl, fork and flicker through the veil
    float n2 = fbm(vec3(px.x / 15.0 + 9.0, (px.y - rise * 0.6) / 15.0, AuraTime * 0.9));
    float arc = 1.0 - smoothstep(0.0, 0.028, abs(n2 - 0.47));
    arc *= smoothstep(0.1, 0.7, t) * (0.6 + 0.4 * sin(AuraTime * 21.0 + n * 24.0));

    // sparks carried up with it, each fading in and out
    vec2 sp = vec2(px.x, px.y - rise * 1.3) / 11.0;
    vec2 cell = floor(sp);
    float seed = hash13(vec3(cell, 3.0));
    vec2 at = vec2(hash13(vec3(cell, 7.0)), hash13(vec3(cell, 11.0))) * 0.6 + 0.2;
    vec2 d = abs(fract(sp) - at) * 11.0;
    float spark = max(0.0, 1.0 - (d.x + d.y) / 2.6) + max(0.0, 1.0 - max(d.x, d.y) / 5.0) * exp(-min(d.x, d.y) * 1.7) * 0.7;
    spark *= step(0.62, seed) * smoothstep(0.03, 0.3, t) * pow(max(0.0, sin(AuraTime * (1.6 + seed * 2.0) + seed * 40.0)), 2.0);

    // the astral violet drifts between blue and purple along the smoke; other colours (a hostile's red) stay their own
    float astral = clamp(min(tint.b - tint.r, tint.b - tint.g) * 3.2, 0.0, 1.0);
    float drift = clamp(0.5 + (fbm(vec3(px / 70.0, AuraTime * 0.25 + 5.0)) - 0.47) * 3.4 + (Hue - 0.5) * 0.5, 0.0, 1.0);
    vec3 hue = mix(tint * tint, mix(vec3(0.16, 0.36, 1.0), vec3(0.56, 0.14, 1.0), drift), astral);
    vec3 pale = mix(hue, vec3(1.0), 0.45);

    vec3 light = hue * veil * 1.05 + pale * arc * 0.55 + mix(hue, vec3(1.0), 0.7) * spark * 0.9;
    // laid over the picture so its strongest channel always brightens it: the light never leaves a dark fringe
    float a = max(light.r, max(light.g, light.b));
    if (a <= 0.004) {
        return vec4(0.0);
    }
    return vec4(light / a, min(a, 1.0));
}

void main() {
    float worn = texture(MaskSampler, texCoord).a;
    if (worn > 0.0) {
        // a shape only sensed shows as it is; whoever wields a power is recoloured, where nothing stands before them
        float k = steep(texCoord);
        if (k <= 0.0) {
            fragColor = vec4(0.0);
            return;
        }
        vec3 body = astralBody(texCoord);
        float much = k * Strength * BODY * (1.0 + 0.6 * Inner);
        if (Inner <= 0.0) {
            fragColor = vec4(body, much);
            return;
        }
        // 1 at the arm's own edge, falling inward, but never to nothing: the fire crawls over all of it
        vec4 in_ = texture(DiffuseSampler, texCoord);
        float near = clamp((1.0 - in_.a) * 2.0, 0.0, 1.0);
        vec4 fire = burn(in_.rgb / max(in_.a, 0.01), 0.3 + 0.6 * near);
        float lit = fire.a * 0.75 * Inner * k * Strength, all = 1.0 - (1.0 - much) * (1.0 - lit);
        fragColor = vec4((body * much * (1.0 - lit) + fire.rgb * lit) / max(all, 0.001), all);
        return;
    }
    vec4 field = texture(DiffuseSampler, texCoord);
    if (field.a < 0.006) {
        fragColor = vec4(0.0);
        return;
    }
    vec4 fire = burn(field.rgb / field.a, clamp(field.a * 2.0, 0.0, 1.0)); // 1 against the body, 0 where the light ends
    fragColor = vec4(fire.rgb, fire.a * Strength);
}
