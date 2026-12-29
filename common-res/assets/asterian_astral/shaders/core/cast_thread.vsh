#version 150

// Asterian Astral: the teleport cast's threads. A ribbon facing the camera; UV0.x runs along it in blocks (already
// scrolled, so the specks flow), UV0.y goes -1..1 across it.

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 along;
out vec4 tint;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    along = UV0;
    tint = Color;
}
