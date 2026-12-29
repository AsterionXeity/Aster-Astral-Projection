#version 150

// Asterian Astral: a rift gate's opening, onto its far side.

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 oval;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    oval = UV0 * 2.0 - 1.0;
    vertexColor = Color;
}
