#version 150

// Asterian Astral: the pocket realm's wall, a sphere about its middle. The vertex colour carries the direction from the
// middle (rgb, 0..1 for -1..1); alpha is the wall's opacity times the realm's fade.

in vec3 Position;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 wallDir;
out float opacity;
out float dist;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    wallDir = Color.rgb * 2.0 - 1.0;
    opacity = Color.a;
    dist = length(view.xyz);
}
