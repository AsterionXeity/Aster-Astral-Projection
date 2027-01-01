#version 150
// Moves one flying block on: P place and age, V speed and life, M what it is (and how much daylight it had), size, seed (whole part: heat), turn
in vec4 P;
in vec4 V;
in vec4 M;
out vec4 oP;
out vec4 oV;
out vec4 oM;
uniform float Dt;
//#include fields.glsl
//#include land.glsl

void main() {
    oP = P;
    oV = V;
    oM = M;
    if (P.w >= V.w) return;
    oP.w = P.w + Dt;
    if (oP.w <= 0.0) return;
    vec3 v = V.xyz * exp(-0.12 * Dt);
    v.y -= 24.0 * Dt;
    if (!drift(P.xyz, v, 1.0, false, Dt)) {
        oP.w = V.w + 1.0;
        return;
    }
    vec3 p = P.xyz + v * Dt;
    float half1 = M.y * 0.5, g = land(p.xz) + half1;
    float sd = fract(M.z);
    if (g > -3000.0 && p.y < g) {
        float was = land(P.xz) + half1;
        if (P.y >= g - 0.6 - max(0.0, -v.y) * Dt) { // from above: it lands
            float hit = -v.y;
            p.y = g;
            v.y = hit > 2.5 ? hit * (0.22 + 0.2 * sd) : 0.0;
            v.xz *= hit > 2.5 ? 0.66 : exp(-7.0 * Dt);
        } else if (was < g - 0.6 && P.y > g - 12.0) { // into a wall: off it again
            v.xz *= -0.35;
            p.xz = P.xz;
        }
    }
    oP.xyz = p;
    oV.xyz = v;
    // it turns as fast as it flies, and lies still when it does
    oM.w = M.w + min(length(v), 40.0) * (0.12 + 0.3 * sd) * Dt;
}
