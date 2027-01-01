uniform sampler2D Land;
uniform vec3 Origin; // of these coordinates, in the world (x and z modulo 65536)
// how high the land stands here, in these coordinates
float land(vec2 xz) {
    ivec2 b = ivec2(floor(xz + Origin.xz)) & 511;
    return texelFetch(Land, b, 0).r - Origin.y;
}
