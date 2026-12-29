#version 150

// Asterian Astral: the light in a player's eyes. Sampler0 is a small map made from that player's own skin (see EyeGlow):
// 8 x 8 for the face, and 8 x 8 beside it for the hat layer, with an eye's colour wherever the skin has one. The eyes
// themselves are lit from within, and a thin light follows their outline, whatever shape they are.
// It goes into a picture of its own (program/figure_over), and whatever stands before it in the finished world hides it;
// the colour comes multiplied by how much it covers.

uniform sampler2D Sampler0;
uniform sampler2D Sampler1; // the depth of the solid world
uniform float GameTime;

in vec2 texCoord0;   // across the face, 0 to 1
in vec4 vertexColor; // r: 1 for the hat layer; a: how strongly the eyes shine

out vec4 fragColor;

const float REACH = 1.6; // how far the light goes beyond an eye, in pixels of the skin

void main() {
    // the eyes lie right on the face: some leeway where it is seen at a slant, and its depth changes fast
    float away = 1.0 - gl_FragCoord.z;
    float depth = gl_FragCoord.z - min(fwidth(gl_FragCoord.z), away * 0.03);
    gl_FragDepth = depth;
    float world = texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r;
    if (1.0 - world > (1.0 - depth) * 1.0008 + 1.0e-7) discard;

    vec2 p = texCoord0 * 8.0;
    ivec2 cell = ivec2(clamp(floor(p), 0.0, 7.0));
    int side = vertexColor.r > 0.5 ? 8 : 0;
    vec4 own = texelFetch(Sampler0, cell + ivec2(side, 0), 0);
    if (own.a > 0.1 && own.a < 0.5) discard; // a brow: it stays dark
    float near = 0.0, total = 0.0;
    vec3 sum = vec3(0.0);
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            ivec2 c = cell + ivec2(x, y);
            if (c.x < 0 || c.y < 0 || c.x > 7 || c.y > 7) continue;
            vec4 eye = texelFetch(Sampler0, c + ivec2(side, 0), 0);
            if (eye.a < 0.5) continue;
            // the way to the edge of that pixel, measured so that its light keeps square shoulders
            vec2 d = max(abs(p - vec2(c) - 0.5) - 0.5, 0.0);
            d *= d;
            float w = max(0.0, 1.0 - sqrt(sqrt(dot(d, d))) / REACH);
            w *= w;
            near = max(near, w);
            sum += eye.rgb * w;
            total += w;
        }
    }
    if (total <= 0.0) discard;

    float time = GameTime * 1200.0; // seconds
    float breath = 0.9 + 0.1 * sin(time * 2.4);
    float k = vertexColor.a;
    if (own.a > 0.5) {
        // a slow gleam runs across the eyes
        float gleam = 0.5 + 0.5 * sin(p.x * 1.1 - p.y * 0.8 - time * 2.2);
        vec3 lit = mix(own.rgb, vec3(1.0), 0.18 + 0.32 * gleam * gleam) * (0.92 + 0.08 * breath);
        fragColor = vec4(lit, 0.92) * k;
    } else {
        float rim = near * breath * smoothstep(0.0, 0.7, min(p.x, 8.0 - p.x));
        if (rim * k < 0.01) discard;
        fragColor = vec4(sum / total * rim * 0.9, rim * 0.75) * k; // covers enough to keep its colour on a pale face
    }
}
