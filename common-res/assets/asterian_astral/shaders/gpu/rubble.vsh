#version 150
uniform samplerBuffer State;
uniform samplerBuffer Kinds; // four vec4 each: the picture on top, on the sides, below; its tint and what it shines
uniform mat4 ProjView;
uniform vec3 Off;
uniform vec3 Sun;
uniform vec4 Glow;
out vec2 uv;
out vec4 tint;
out vec3 hot;

mat3 turn(vec3 n, float a) {
    float c = cos(a), s = sin(a), k = 1.0 - c;
    return mat3(c + n.x * n.x * k, n.y * n.x * k + n.z * s, n.z * n.x * k - n.y * s,
                n.x * n.y * k - n.z * s, c + n.y * n.y * k, n.z * n.y * k + n.x * s,
                n.x * n.z * k + n.y * s, n.y * n.z * k - n.x * s, c + n.z * n.z * k);
}

void main() {
    int i = gl_VertexID / 36, c = gl_VertexID % 36, f = c / 6, k = c % 6;
    vec4 P = texelFetch(State, i * 3), V = texelFetch(State, i * 3 + 1);
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    uv = vec2(0.0);
    tint = vec4(0.0);
    hot = vec3(0.0);
    if (P.w <= 0.0 || P.w >= V.w) return;
    vec4 M = texelFetch(State, i * 3 + 2);
    vec2 q = vec2(k == 1 || k == 2 || k == 4 ? 1.0 : -1.0, k == 2 || k == 4 || k == 5 ? 1.0 : -1.0);
    vec3 n, p;
    if (f == 0) { n = vec3(0, 1, 0); p = vec3(q.x, 1, q.y); }
    else if (f == 1) { n = vec3(0, -1, 0); p = vec3(q.x, -1, q.y); }
    else if (f == 2) { n = vec3(1, 0, 0); p = vec3(1, q.y, q.x); }
    else if (f == 3) { n = vec3(-1, 0, 0); p = vec3(-1, q.y, q.x); }
    else if (f == 4) { n = vec3(0, 0, 1); p = vec3(q.x, q.y, 1); }
    else { n = vec3(0, 0, -1); p = vec3(q.x, q.y, -1); }
    float sd = fract(M.z);
    vec3 ax = normalize(vec3(sin(sd * 77.0), cos(sd * 131.0) * 0.8, sin(sd * 211.0 + 1.0)));
    mat3 r = turn(ax, M.w);
    float s = M.y * 0.5 * (1.0 - smoothstep(V.w - 1.4, V.w, P.w)) * smoothstep(0.0, 0.05, P.w);
    int kind = int(M.x) * 4;
    vec4 t = texelFetch(Kinds, kind + (f == 0 ? 0 : f == 1 ? 2 : 1)), col = texelFetch(Kinds, kind + 3);
    n = r * n;
    vec3 at = P.xyz + Off + r * p * s;
    gl_Position = ProjView * vec4(at, 1.0);
    uv = mix(t.xy, t.zw, vec2(q.x, -q.y) * 0.5 + 0.5);
    float day = fract(M.x) / 0.95;
    float lit = 0.42 + 0.22 * n.y + 0.36 * max(0.0, dot(n, Sun));
    bool tinted = col.w > 2.5 || (col.w > 0.5 && f == 0 && col.w < 1.5);
    tint = vec4((tinted ? col.rgb : vec3(1.0)) * lit * day, 1.0);
    float heat = floor(M.z) * 0.01 * exp(-P.w * 0.9);
    hot = Glow.rgb * heat * (0.6 + 0.4 * n.y);
}
