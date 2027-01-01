uniform int Fields;
uniform vec4 FieldA[16]; // place, kind
uniform vec4 FieldB[16]; // reach, pull, round, core
uniform vec4 FieldC[16]; // axis, and 1 where light pours out of a hole (blocks still fall into it)
// what moves through them speeds up; answers false when something ate it
bool drift(vec3 p, inout vec3 v, float much, bool lit, float dt) {
    for (int i = 0; i < Fields; i++) {
        vec3 d = FieldA[i].xyz - p;
        float l = max(length(d), 0.001);
        vec4 b = FieldB[i];
        if (FieldA[i].w < 1.5) {
            if (l > b.x) continue;
            bool pours = lit && FieldC[i].w > 0.5;
            if (l < b.w && !pours) {
                if (much > 0.0) return false;
                continue; // what it does not pull, a jet, it does not eat either
            }
            vec3 n = d / l;
            float edge = 1.0 - l / b.x;
            float q = b.x * 0.25 / l;
            float a = b.y * min(q * q, 40.0) * smoothstep(0.0, 0.25, edge) * much;
            if (pours) {
                // driven off and carried round, hard at the edge and hardly at all further out
                a = min(a, 46.0 + b.y * 0.4);
                v += (cross(FieldC[i].xyz, -n) * 0.35 - n * 0.22) * a * dt;
                continue;
            }
            v += (n * a + cross(FieldC[i].xyz, -n) * a * b.z) * dt;
            // what orbits is slowly brought into the plane of the disc
            float off = dot(-d, FieldC[i].xyz);
            v -= FieldC[i].xyz * off * min(q, 4.0) * b.z * 0.8 * much * dt;
        } else {
            float near = 1.0 - abs(l - b.x) / b.w;
            if (near <= 0.0) continue;
            vec3 want = -d / l * b.y;
            v += (want - v) * min(1.0, near * much * dt * 9.0);
        }
    }
    return true;
}
