#version 150

// Asterian Astral: a spirit's skin. The colour comes ready multiplied by how solid the spirit is, which is the alpha.
// It is laid over the world once that is finished (program/figure_over), so ice and water behind it are there too.

uniform sampler2D Sampler0;
uniform sampler2D Sampler1; // the depth of the solid world

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 skin = texture(Sampler0, texCoord0);
    if (skin.a < 0.1) discard;
    if (gl_FragCoord.z > texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r) discard;
    fragColor = vec4(skin.rgb * vertexColor.rgb, vertexColor.a);
}
