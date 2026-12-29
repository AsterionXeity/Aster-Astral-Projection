#version 150

// Asterian Astral: the pocket realm's wall. A thin veil of red at the set opacity, a fine lattice of brighter lines so
// its curve reads (on the blue grid of the realm), a slow shimmer, and the stretch nearest you glowing brighter as you come close.

in vec3 wallDir;
in float opacity;
in float dist;

uniform float GameTime;

out vec4 fragColor;

float gridLine(float v, float cells) {
    float x = v * cells;
    float d = 0.5 - abs(fract(x) - 0.5); // how far from the nearest line, in cells
    return 1.0 - smoothstep(0.0, fwidth(x) * 1.8, d);
}

void main() {
    vec3 d = normalize(wallDir);
    float t = GameTime * 1200.0;
    float lon = atan(d.z, d.x) / 6.2831853 + 0.5;
    float lat = asin(clamp(d.y, -1.0, 1.0)) / 3.1415927 + 0.5;
    // meridians thin out toward the poles so they do not bunch into a knot
    float line = max(gridLine(lat, 12.0), gridLine(lon, 24.0) * smoothstep(0.98, 0.85, abs(d.y)));
    float shimmer = 0.5 + 0.5 * sin(t * 0.04 + d.x * 9.0 + d.y * 7.0 - d.z * 8.0);
    float near = clamp(1.0 - (dist - 1.0) / 14.0, 0.0, 1.0);
    near *= near;
    // full strength on the stretch near you, thinning out to a hint far across the realm, so the sky behind stays blue
    float reach = mix(1.0, 0.04, smoothstep(8.0, 28.0, dist));
    float a = reach * opacity * (0.9 + 0.1 * shimmer + 1.2 * line) + opacity * 1.25 * near * (0.4 + 0.6 * line);
    vec3 col = vec3(1.0, 0.16, 0.2) * (1.0 + 0.5 * line + 0.4 * near);
    fragColor = vec4(min(col, vec3(1.0)), clamp(a, 0.0, 0.9));
}
