#version 150

// Asterian Astral: cut out like the entity shaders cut it. The alpha packs two amounts of 0..15 each: how strongly
// light shines around the shape (high half), and how deeply the shape itself is steeped in the astral look (low half).
// The colour is stored multiplied by the first, so the blur that follows can average it.

uniform sampler2D Sampler0;
uniform sampler2D Sampler1; // the world's depth: what stands in front of a body keeps its own colours

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    if (texture(Sampler0, texCoord0).a < 0.1) discard;
    float code = floor(vertexColor.a * 255.0 + 0.5);
    float shine = floor(code / 16.0);
    float steep = code - shine * 16.0;
    // 1 - depth falls off as one over the distance, so this is "nearer than the body by more than a fiftieth"
    float scene = texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r;
    if (1.0 - scene > (1.0 - gl_FragCoord.z) * 1.02 + 1.0e-6) steep = 0.0;
    fragColor = vec4(vertexColor.rgb * shine / 15.0, (shine * 16.0 + steep) / 255.0);
}
