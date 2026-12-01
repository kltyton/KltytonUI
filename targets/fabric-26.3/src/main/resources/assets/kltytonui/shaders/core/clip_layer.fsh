#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) out vec4 fragColor;

void main() {
    // The mask geometry is rasterised in the parent target's screen space, so
    // the clip layer is sampled at the fragment's own pixel using texelFetch
    // (consistent across both OpenGL and Vulkan in Renderpearl 26.3).
    ivec2 pixelCoords = ivec2(gl_FragCoord.xy);
    fragColor = texelFetch(Sampler0, pixelCoords, 0);
    gl_FragDepth = texelFetch(Sampler1, pixelCoords, 0).r;
}
