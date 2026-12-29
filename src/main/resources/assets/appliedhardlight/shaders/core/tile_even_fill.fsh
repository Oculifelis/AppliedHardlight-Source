#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

// Color of the even fill of a painted Classic bridge with Improved Transparency.
uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexPerFaceColorBack;
layout(location = 3) in vec4 vertexPerFaceColorFront;
layout(location = 4) in vec4 lightMapColor;
layout(location = 5) in vec4 overlayColor;
layout(location = 6) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

// Weight of a fill behind water or stained glass. A fill with nothing in front has a weight of 1.
const float COVERED_WEIGHT = 1.5;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < ALPHA_CUTOUT) discard;
    color *= (gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack) * ColorModulator;
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;
    color = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);

    vec4 weighed = sampleColorForAccumulation(color);
    // How much of the fill the layers in front let through. Stained glass leaves about 0.6, one other face of the same bridge 0.7.
    float seen = weighed.a / max(color.a, 0.0001);
    float weight = mix(COVERED_WEIGHT, seen, smoothstep(0.61, 0.69, seen));
    fragColor = weighed * (weight / max(seen, 0.0001));
}
