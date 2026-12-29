#version 150

// Asterian Astral: a thread spun from specks of light. Countless small motes, scattered a little to either side of the
// line and twinkling, crowd together so closely that they read as one glowing thread; now and then a brighter star
// rides along it. Drawn additively, so where nothing is lit nothing shows.

uniform float GameTime;

in vec2 along;
in vec4 tint;

out vec4 fragColor;

float hash(float n) {
    return fract(sin(n * 91.3458) * 47453.5453);
}

// one layer of motes: density per block along the thread, their radius along it (blocks) and across it (of the half-width)
float motes(float s, float y, float density, float rAlong, float rAcross, float seed, float t) {
    float cell = floor(s * density);
    float sum = 0.0;
    for (int k = -1; k <= 1; k++) {
        float c = cell + float(k);
        float h1 = hash(c + seed);
        float h2 = hash(c * 1.7 + seed + 13.1);
        float h3 = hash(c * 2.3 + seed + 37.7);
        vec2 d = vec2((s - (c + h1) / density) / rAlong, (y - (h2 * 2.0 - 1.0) * 0.55) / rAcross);
        float twinkle = 0.55 + 0.45 * sin(t * (3.0 + 5.0 * h3) + h3 * 50.0);
        sum += exp(-dot(d, d)) * twinkle * (0.5 + h3);
    }
    return sum;
}

void main() {
    float s = along.x;
    float y = along.y;
    float t = GameTime * 1200.0;
    float dust = motes(s, y, 18.0, 0.028, 0.34, 0.0, t) + motes(s, y, 11.0, 0.035, 0.4, 7.3, t * 1.3);
    float stars = motes(s, y * 0.8, 2.5, 0.05, 0.5, 71.0, t);
    float thread = exp(-y * y * 10.0) * 0.22;
    float edge = 1.0 - smoothstep(0.75, 1.0, abs(y));
    float glow = (dust * 0.75 + stars * 1.6 + thread) * edge;
    float a = clamp(glow * tint.a, 0.0, 1.0);
    if (a < 0.003) discard;
    vec3 col = mix(tint.rgb, vec3(1.0), clamp(stars * 0.8 + dust * 0.25, 0.0, 1.0));
    fragColor = vec4(col, a);
}
