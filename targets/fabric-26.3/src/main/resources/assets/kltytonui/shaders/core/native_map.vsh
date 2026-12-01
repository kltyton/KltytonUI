#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV2;
layout(location = 4) in vec4 Normal;
layout(location = 0) out vec3 localPosition;
layout(location = 1) out vec2 texCoord;
layout(location = 2) out vec3 tint;
layout(location = 3) out vec2 light;
layout(location = 4) out float opacity;
layout(location = 5) flat out int cutoff;
void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    localPosition = Position;
    texCoord = UV0;
    tint = Color.rgb;
    light = vec2(UV2.x & 15, UV2.y & 15);
    opacity = float((UV2.x >> 4) & 255) / 255.0;
    cutoff = (UV2.y >> 4) & 255;
}
