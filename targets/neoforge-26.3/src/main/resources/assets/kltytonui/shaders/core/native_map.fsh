#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
layout(std140) uniform MapParams { vec4 Region; };
layout(location = 0) in vec3 localPosition;
layout(location = 1) in vec2 texCoord;
layout(location = 2) in vec3 tint;
layout(location = 3) in vec2 light;
layout(location = 4) in float opacity;
layout(location = 5) flat in int cutoff;
layout(location = 0) out vec4 fragColor;
void main() {
    ivec2 cell = ivec2(clamp(floor(localPosition.xz / 16.0), vec2(0.0), vec2(1.0)));
    if ((int(Region.x) & (1 << (cell.x + cell.y * 2))) == 0) discard;
    vec4 pixel = texture(Sampler0, texCoord) * vec4(tint, opacity);
    float threshold = cutoff == 128 ? 0.5 : cutoff == 26 ? 0.1 : 0.0;
    if (pixel.a < threshold) discard;
    float level = mix(light.x, max(light.y, light.x), Region.y);
    fragColor = vec4(pixel.rgb * (level / 15.0), pixel.a);
}
