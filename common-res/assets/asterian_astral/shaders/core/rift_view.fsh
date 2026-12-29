#version 150

// Asterian Astral: the far side of a rift, a picture of the world drawn from beyond it. The picture was made for the
// whole screen, so each pixel shows what lies at its own place there: that is what makes it a window, not a poster.
//   Color.a  how clearly the far side shows (it fades in)
//   Color.r  1: over deep space of its own; 0: laid over the rift that is there already (shader packs)

uniform sampler2D Sampler0;
uniform float GameTime;

in vec2 oval; // -1..1 each way, the rim at length 1
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float r = length(oval);
    float t = GameTime * 1200.0;
    // space runs like water near the rim, and stands still in the middle
    float near = smoothstep(0.55, 1.0, r);
    float ang = atan(oval.y, oval.x);
    vec2 bend = oval * near * (0.010 * sin(r * 26.0 - t * 2.6) + 0.007 * sin(ang * 5.0 + t * 1.7));
    vec2 uv = clamp(gl_FragCoord.xy / vec2(textureSize(Sampler0, 0)) + bend, vec2(0.001), vec2(0.999));
    vec3 far = texture(Sampler0, uv).rgb;

    // the light of the rim falls a little way in over it
    vec3 glow = mix(vec3(0.22, 0.40, 1.0), vec3(0.56, 0.24, 1.0), 0.5 + 0.5 * sin(ang * 2.0 - t * 0.8));
    float fall = pow(clamp(r, 0.0, 1.0), 7.0);
    far = far * mix(vec3(1.0), vec3(0.93, 0.95, 1.06), near) + glow * fall * 0.45;

    float show = (1.0 - smoothstep(0.90, 1.0, r)) * vertexColor.a;
    vec3 deep = mix(vec3(0.012, 0.008, 0.045), vec3(0.05, 0.025, 0.14), r);
    if (vertexColor.r > 0.5) fragColor = vec4(mix(deep, far, show), 1.0);
    else fragColor = vec4(far, show);
}
