#version 150
uniform sampler2D Depth;
uniform vec2 Lens;
uniform vec4 View;
in vec2 at;
in vec4 light;
flat in vec2 kind;
in float along;
flat in float size;
in vec3 spot;
uniform int Darks;
uniform vec4 Dark[4];  // black holes: the middle seen from the eye, and the horizon
uniform vec4 DarkAxis[4];
out vec4 color;
//#include noise.glsl

float far(float d) {
    return Lens.y / (d * 2.0 - 1.0 + Lens.x);
}

// Nothing that winds about a hole shines across its shadow, and nothing behind it does; only a jet coming this way may.
float unlit() {
    float shown = 1.0, far = length(spot);
    vec3 rd = spot / max(far, 1.0e-3);
    for (int i = 0; i < Darks; i++) {
        vec3 c = Dark[i].xyz, o = spot - c;
        float r = Dark[i].w, d = length(c), b = dot(c, rd);
        if (b <= 0.0 || d < r * 1.5) continue;
        float shadow = r * (2.57 - 0.25 * r / d), miss = sqrt(max(d * d - b * b, 0.0));
        if (miss > shadow * 1.03) continue;
        float h = abs(dot(o, DarkAxis[i].xyz)), out1 = sqrt(max(dot(o, o) - h * h, 0.0));
        if (far < b && (dot(o, o) > r * r * 900.0 || DarkAxis[i].w < 0.5 && h > r && out1 < h * 0.35)) continue;
        shown *= smoothstep(shadow * 0.96, shadow * 1.03, miss);
    }
    return shown;
}

void main() {
    float d = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
    float room = far(d) - far(gl_FragCoord.z);
    if (d < 1.0 && room < 0.0) discard;
    float soft = d >= 1.0 ? 1.0 : clamp(room / clamp(size * 3.0, 0.5, 3.0), 0.0, 1.0);
    float seen = Darks > 0 ? unlit() : 1.0;
    if (seen <= 0.0) discard;
    vec2 p = at;
    float r2 = dot(p, p), g = 0.0, cover = 0.0;
    vec3 c = light.rgb;
    if (kind.x < 0.5) { // a soft glow round a bright heart
        if (r2 > 1.0) discard;
        float e = 1.0 - r2;
        g = e * e * e * 0.55 + exp(-r2 * 22.0) * 2.2;
        c = mix(c, vec3(dot(c, vec3(0.34)) * 1.2), exp(-r2 * 30.0) * 0.6);
    } else if (kind.x < 1.5) { // a spark: a needle with a bright head
        float y = p.y * 0.5 + 0.5, cap = min(0.5, 1.0 / along);
        float head = clamp((1.0 - y) / cap, 0.0, 1.0), w = p.x / (mix(0.22, 1.0, y * y) * sqrt(head * (2.0 - head)) + 1.0e-3);
        float heart = exp(-w * w * 26.0), run = y * sqrt(y);
        g = (heart * 2.1 + exp(-w * w * 5.0) * (1.0 - p.x * p.x) * 0.30) * run;
        // white only where it is hottest, at the very tip
        c = mix(c, vec3(max(c.r, max(c.g, c.b))), heart * smoothstep(0.86, 1.0, y) * 0.45);
        soft = d >= 1.0 ? 1.0 : clamp(room / 0.3, 0.0, 1.0);
    } else if (kind.x < 2.5) { // a wisp of glowing cloud
        if (r2 > 1.0) discard;
        float n = fbm2(p * 1.9 + kind.y * 71.0);
        g = smoothstep(0.25, 0.85, n + 0.35 * (1.0 - r2)) * (1.0 - r2) * (1.0 - r2) * 0.8;
        cover = g;
    } else if (kind.x < 3.5) { // a star with its cross of light
        vec2 a = abs(p);
        float e = max(0.0, 1.0 - r2);
        g = exp(-r2 * 60.0) * 3.0 + e * e * e * 0.12;
        g += (exp(-a.x * 42.0) * (1.0 - a.y) * (1.0 - a.y) + exp(-a.y * 42.0) * (1.0 - a.x) * (1.0 - a.x)) * 0.9;
        vec2 q = abs(vec2(p.x + p.y, p.x - p.y)) * 0.7071;
        g += (exp(-q.x * 60.0) * max(0.0, 0.5 - q.y) + exp(-q.y * 60.0) * max(0.0, 0.5 - q.x)) * 0.5;
    } else if (kind.x < 4.5) { // smoke and dust: covers more than it shines
        if (r2 > 1.0) discard;
        float n = fbm2(p * 2.3 + kind.y * 53.0);
        g = smoothstep(0.3, 0.8, n + 0.4 * (1.0 - r2)) * (1.0 - r2);
        cover = g;
        c *= 0.55 + 0.7 * n + 0.25 * p.y;
    } else { // a splinter of crystal
        vec2 q = vec2(p.x * 2.4 + p.y * 0.5, p.y);
        float e = 1.0 - abs(q.x) - abs(q.y);
        if (e < 0.0) discard;
        g = 0.35 + 1.4 * step(0.0, q.x) * e + pow(e, 4.0) * 2.0;
        cover = 0.6;
    }
    float a = clamp(cover * light.a * soft * seen, 0.0, 1.0);
    color = vec4(c * g * soft * seen, a);
}
