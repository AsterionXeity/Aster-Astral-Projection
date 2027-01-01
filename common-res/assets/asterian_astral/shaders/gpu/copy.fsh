#version 150
uniform sampler2D Scene;
in vec2 uv;
out vec4 color;
void main() { color = vec4(texture(Scene, uv).rgb, 1.0); }
