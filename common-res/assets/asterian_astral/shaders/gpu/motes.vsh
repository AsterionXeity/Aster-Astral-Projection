#version 150
uniform samplerBuffer State;
uniform samplerBuffer Looks;
uniform mat4 ProjView;
uniform vec3 Off;
uniform vec3 Right;
uniform vec3 Up;
uniform vec4 View; // width, height, pixels a block is at one block away
uniform float Time;
out vec2 at;
out vec4 light;
flat out vec2 kind; // which, seed
out float along;
flat out float size;
out vec3 spot; // where it is, seen from the eye

void main() {
    int i = gl_VertexID / 6, c = gl_VertexID % 6;
    vec4 P = texelFetch(State, i * 3), V = texelFetch(State, i * 3 + 1);
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    at = vec2(0.0);
    light = vec4(0.0);
    kind = vec2(0.0);
    along = 1.0;
    size = 1.0;
    spot = vec3(0.0);
    if (P.w <= 0.0 || P.w >= V.w) return;
    vec4 M = texelFetch(State, i * 3 + 2);
    int l = int(M.x + 0.5) * 4;
    vec4 a = texelFetch(Looks, l), b = texelFetch(Looks, l + 1), m = texelFetch(Looks, l + 2), k = texelFetch(Looks, l + 3);
    float t = P.w / V.w;
    vec3 p = P.xyz + Off;
    float dist = length(p);
    float s = M.y * mix(1.0, k.x, 1.0 - (1.0 - t) * (1.0 - t));
    float fade = smoothstep(0.0, 0.06, t) * (1.0 - smoothstep(a.w == 2.0 || a.w == 4.0 ? 0.3 : 0.55, 1.0, t));
    if (k.y > 0.0) fade *= 1.0 - k.y * (0.5 + 0.5 * sin(Time * (5.0 + 9.0 * M.z) + M.z * 90.0));
    // smaller than a pixel: drawn a pixel wide, and as much fainter
    float px = s * View.z / max(dist, 0.05);
    float least = 1.1;
    if (px < least) {
        float q = px / least;
        fade *= q * q;
        s *= least / max(px, 1.0e-4);
        if (fade < 0.004) return;
    }
    // close to the eye big ones would only be in the way
    fade *= smoothstep(0.15, 0.9 + s * 0.5, dist);
    bool soft = a.w == 2.0 || a.w == 4.0;
    // specks of light stay specks: one that would fill a good part of the view goes out as it comes
    if (!soft) fade *= 1.0 - smoothstep(0.012, 0.05, s / max(dist, 0.05)) * 0.97;
    // smoke you are inside of: the whole screen of it would be drawn for next to nothing
    else fade *= smoothstep(0.45 * s, 1.7 * s, dist);
    if (fade < 0.003) return;
    vec2 q = vec2(c == 1 || c == 2 || c == 4 ? 1.0 : -1.0, c == 2 || c == 4 || c == 5 ? 1.0 : -1.0);
    vec3 r = Right, u = Up;
    if (m.w > 0.0) {
        vec3 v = V.xyz;
        float sp = length(v);
        if (sp > 0.01) {
            vec3 look = p / max(dist, 0.001);
            vec3 dir = v / sp;
            vec3 across = cross(dir, look);
            float w = length(across);
            if (w > 0.02) {
                r = across / w;
                u = normalize(cross(look, r));
                if (dot(u, dir) < 0.0) u = -u;
                float len = min(min(sp * m.w, 60.0) * w, dist * 0.30);
                along = 1.0 + len / s;
                u *= along;
                fade *= inversesqrt(sqrt(along));
            }
        }
    } else if (a.w > 1.5 && a.w != 3.0) {
        float an = M.z * 40.0 + P.w * (M.z - 0.5) * 1.6;
        r = Right * cos(an) + Up * sin(an);
        u = Up * cos(an) - Right * sin(an);
    }
    p += (r * q.x + u * q.y) * s;
    gl_Position = ProjView * vec4(p, 1.0);
    spot = p;
    at = q;
    size = s;
    kind = vec2(a.w, M.z);
    vec3 col = mix(a.rgb, b.rgb, pow(t, 0.7));
    light = vec4(col * fade, b.w * fade);
}
