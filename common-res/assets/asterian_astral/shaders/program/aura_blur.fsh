#version 150

// Asterian Astral: spreads the silhouette softly outward, one direction at a time. What reaches past the body's edge
// is the field the aura is grown from: about half at the edge, falling to nothing Reach pixels out (at 1080p).

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform vec2 BlurDir;
uniform float Reach;  // 30 around a body, a few pixels around what you hold
uniform float Packed; // 1 while reading the mask itself, whose alpha packs two amounts (core/silhouette.fsh)

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec2 stride = BlurDir * oneTexel * max(InSize.y / 1080.0, 0.4) * (Reach / 16.0);
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int i = -16; i <= 16; i++) {
        float x = float(i) / 16.0;
        float w = exp(-x * x * 2.6) * (1.0 - x * x * 0.9);
        vec4 s = texture(DiffuseSampler, texCoord + stride * float(i));
        if (Packed > 0.5) s.a = floor(floor(s.a * 255.0 + 0.5) / 16.0) / 15.0;
        sum += s * w;
        total += w;
    }
    fragColor = sum / total;
}
