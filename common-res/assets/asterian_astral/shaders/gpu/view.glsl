uniform sampler2D Scene;
uniform sampler2D Depth;
uniform sampler2D Hand;  // nearer than Arm where your own arm is drawn over the world
uniform float Arm;
uniform mat4 InvProjView;
uniform mat4 ProjView;
uniform vec3 At;   // the middle, seen from the eye, in blocks
uniform float Time;
vec3 through(vec2 uv, float d) {
    vec4 p = InvProjView * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}
vec3 look(vec2 uv) {
    return normalize(through(uv, 1.0) - through(uv, 0.0));
}
// how far away what stands behind this pixel is: past everything for the sky
float room(vec2 uv) {
    float d = texture(Depth, uv).r;
    return d >= 1.0 ? 1.0e7 : length(through(uv, d));
}
// the picture at another place, for bending it; never your own arm, which stands in front of all this
vec3 beyond(vec2 s, vec2 here) {
    return texture(Scene, texture(Hand, s).r < Arm ? here : s).rgb;
}
float grain(vec2 px) {
    return fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))) + Time * 0.618);
}
