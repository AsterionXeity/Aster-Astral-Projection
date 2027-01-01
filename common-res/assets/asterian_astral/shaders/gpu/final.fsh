#version 150
// Light brighter than white brought back to the screen: air bent by shock fronts, bleeding light, shafts, split colour, grading
uniform sampler2D Bloom;
uniform vec4 Shock[8];  // middle, radius
uniform vec4 ShockB[8]; // width, strength, light, spare
uniform int Shocks;
uniform vec4 Sun;       // where on screen the greatest light is, how strong its shafts are, aspect
uniform vec3 SunCol;
uniform float Glow;
uniform float Split;
uniform vec2 Flow;     // the point on screen the split runs out of
uniform float Expose;
uniform vec4 Tint;      // colour of the shadows, how much
uniform vec4 Flood;     // a flash of colour, how much
uniform vec2 Haze;      // how much the air over what burns wavers
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl

vec3 shine(vec3 c) {
    // the world as it is up to four fifths; from there bright light bends over, and goes white as it does
    float l = max(c.r, max(c.g, c.b));
    if (l <= 0.8) return c;
    float t = 0.8 + 0.2 * (1.0 - exp(-(l - 0.8) * 1.1));
    vec3 k = c * (t / l);
    float w = 1.0 - exp(-(l - 0.8) * 0.16);
    return mix(k, vec3(t), w * 0.92);
}

void main() {
    if (texture(Hand, uv).r < Arm) discard;
    vec3 rd = look(uv);
    float far = room(uv);
    vec2 off = vec2(0.0);
    vec3 rim = vec3(0.0);
    float split = Split;
    for (int i = 0; i < Shocks; i++) {
        vec3 c = Shock[i].xyz;
        float b = dot(c, rd), r = Shock[i].w, d2 = dot(c, c) - b * b, w = ShockB[i].x;
        float near = sqrt(max(d2, 0.0));
        float inside = length(c) < r ? 1.0 : 0.0;
        if (near > r + w) continue;
        float x = (near - r) / w;
        float t = b - sqrt(max(r * r - d2, 0.0));
        if (inside > 0.5) t = b + sqrt(max(r * r - d2, 0.0));
        float seen = smoothstep(0.0, w * 2.0, far - max(t, 0.0));
        if (t < 0.0) seen = 0.0;
        // bent where the front is seen edge on, and a little all over it
        float e = exp(-x * x * 2.5), k = ShockB[i].y * seen;
        vec4 q = ProjView * vec4(c, 1.0);
        vec2 mid = q.w > 0.0 ? q.xy / q.w * 0.5 + 0.5 : uv - vec2(0.0, 0.1);
        vec2 way = (uv - mid) * vec2(Sun.w, 1.0);
        way = normalize(way + 1.0e-5) / vec2(Sun.w, 1.0);
        off -= way * (e * x * 1.6 + e * 0.5 + 0.08 * step(near, r)) * k * 0.05;
        rim += (vec3(0.55, 0.6, 1.0) * e * 0.55 + vec3(0.3, 0.2, 0.6) * 0.06 * step(near, r)) * ShockB[i].z * seen;
        split += e * k * 0.5;
    }
    if (Haze.x > 0.0) off += (vec2(n2(uv * vec2(38.0, 22.0) + vec2(0.0, -Time * 2.2)), n2(uv * vec2(33.0, 26.0) + vec2(9.0, -Time * 1.9))) - 0.5) * 0.006 * Haze.x;
    vec2 at = uv + off, out1 = uv - Flow;
    vec2 s = out1 * dot(out1, out1) * split * 0.09 + off * 0.25;
    vec3 c = vec3(beyond(at + s, uv).r, beyond(at, uv).g, beyond(at - s, uv).b) * Expose;
    vec3 glow = vec3(texture(Bloom, at + s * 1.5).r, texture(Bloom, at).g, texture(Bloom, at - s * 1.5).b);
    c += glow * Glow + rim;
    if (Sun.z > 0.0) {
        vec2 step1 = (Sun.xy - uv) / 26.0, p = uv + step1 * grain(gl_FragCoord.xy);
        vec3 sum = vec3(0.0);
        float k = 1.0;
        for (int i = 0; i < 26; i++) {
            if (p.x > 0.0 && p.x < 1.0 && p.y > 0.0 && p.y < 1.0) sum += min(texture(Bloom, p).rgb, vec3(6.0)) * k;
            k *= 0.965;
            p += step1;
        }
        c += sum / 26.0 * Sun.z * SunCol * 0.55;
        // the lens: a wide thin streak across the light
        vec2 a = (uv - Sun.xy) * vec2(Sun.w, 1.0);
        c += SunCol * Sun.z * exp(-abs(a.y) * 130.0) * exp(-abs(a.x) * 1.9) * 0.55 * (1.0 - Haze.y);
    }
    float l = dot(c, vec3(0.3, 0.59, 0.11));
    c = mix(c, mix(c, l * Tint.rgb * 1.6, 0.55) + Tint.rgb * 0.02, Tint.a * (1.0 - smoothstep(0.2, 1.0, l)));
    c = shine(max(c, vec3(0.0)));
    c = mix(c, Flood.rgb, Flood.a * (0.75 + 0.25 * smoothstep(0.9, 0.1, length(out1))));
    color = vec4(c + (grain(gl_FragCoord.xy) - 0.5) / 255.0, 1.0);
}
