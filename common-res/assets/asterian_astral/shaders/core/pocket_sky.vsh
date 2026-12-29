#version 150

// Asterian Astral: the pocket realm's sky sphere. The vertex colour carries the direction on the sky (rgb, 0..1 for
// -1..1), so the sky is the same whichever way the game hands over its matrices; alpha is the realm's fade.

in vec3 Position;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 skyDir;
out float fade;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    skyDir = Color.rgb * 2.0 - 1.0;
    fade = Color.a;
}
