#version 150

// Asterian Astral: a spirit, drawn into a picture of its own (see figure.fsh).

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out vec2 texCoord0;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    // the game's own shading of entities, by the way each side faces
    float light = min(1.0, (max(0.0, dot(Light0_Direction, Normal)) + max(0.0, dot(Light1_Direction, Normal))) * 0.6 + 0.4);
    vertexColor = vec4(Color.rgb * light, Color.a);
}
