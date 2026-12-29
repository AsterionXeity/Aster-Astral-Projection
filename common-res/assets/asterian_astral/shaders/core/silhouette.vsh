#version 150

// Asterian Astral: the shape of whoever wears the astral light, drawn into the mod's own mask (never the screen, and
// never Minecraft's glowing layer). Color holds the light's colour; its alpha packs two amounts (see the .fsh).

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord0;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
}
