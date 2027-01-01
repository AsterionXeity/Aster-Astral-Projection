#version 150
// What the mind holds: a skin of bent, burning air about it
uniform vec4 From[16];  // w: how strong
uniform vec4 To[16];    // the thing, how large
uniform int Count;
uniform vec3 Hot;
uniform vec3 Warm;
in vec2 uv;
out vec4 color;
//#include noise.glsl
//#include view.glsl
void main() {
    vec3 rd = look(uv), sum = vec3(0.0);
    float far = room(uv);
    vec2 off = vec2(0.0);
    for (int i = 0; i < Count; i++) {
        vec3 c = To[i].xyz;
        float k = From[i].w, r = To[i].w;
        // the thing itself
        float b = dot(c, rd);
        if (b > 0.0 && far > b - r * 1.3) {
            float d = length(c - rd * b), x = d / r;
            if (x < 2.6) {
                vec3 n = (rd * b - c) / r;
                float f = fbm3(n * 2.4 + vec3(float(i) * 7.0, -Time * 1.5, Time * 0.6));
                float rim = exp(-(x - 1.0) * (x - 1.0) * 26.0) * smoothstep(0.32, 0.75, f) * 1.5 + exp(-abs(x - 1.02 - 0.12 * (f - 0.5)) * 26.0) * 0.9;
                sum += (mix(Warm, Hot, f) * rim + Warm * exp(-x * 2.6) * 0.09) * k;
                vec4 q = ProjView * vec4(c, 1.0);
                off += (uv - q.xy / q.w * 0.5 - 0.5) * exp(-(x - 0.9) * (x - 0.9) * 9.0) * 0.16 * k;
            }
        }
    }
    color = vec4(beyond(uv - clamp(off, -0.04, 0.04), uv) + sum, 1.0);
}
