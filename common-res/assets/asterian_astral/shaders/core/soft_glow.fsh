#version 150

// Asterian Astral: the glow's strength is in the texture's alpha. Nothing is cut off, so it fades out to nothing.

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, texCoord0) * vertexColor;
    // the halo is not quite dark at the texture's border: ease it out there, or it would end in a square
    vec2 cell = vec2(fract(texCoord0.x * 2.0), texCoord0.y);
    vec2 edge = min(cell, 1.0 - cell);
    fragColor = vec4(c.rgb, c.a * smoothstep(0.0, 0.12, min(edge.x, edge.y)));
}
