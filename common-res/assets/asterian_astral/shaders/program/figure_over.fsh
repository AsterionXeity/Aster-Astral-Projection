#version 150

// Asterian Astral: what of the spirits shows in the finished world. Solid things in front already cut them; here ice,
// water and glass in front only dim them, and your own hand hides them.

uniform sampler2D DiffuseSampler;
uniform sampler2D FigureDepth;
uniform sampler2D WorldDepth;
uniform float Hand; // 1: whatever is right at the eye is your hand
uniform float Through; // how much is still seen behind something
uniform float Slack; // how much nearer that has to be, for its distance

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 figure = texture(DiffuseSampler, texCoord);
    float at = texture(FigureDepth, texCoord).r;
    float world = texture(WorldDepth, texCoord).r;
    float shows = 1.0;
    if (1.0 - world > (1.0 - at) * (1.0 + Slack) + 1.0e-6) shows = Hand > 0.5 && world < 0.6 ? 0.0 : Through;
    fragColor = figure * shows;
}
