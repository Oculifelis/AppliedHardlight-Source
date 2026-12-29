#version 330

// Even fills of painted bridges, only where water, ice or stained glass is in front of them. Improved transparency
// draws those to a layer of their own, and that layer's depth tells where they are.

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D WaterDepth;
#ifdef STRENGTH_FROM_MARK
uniform sampler2D Mark;
#endif

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    // smaller is nearer
    if (texelFetch(WaterDepth, pixel, 0).r >= gl_FragCoord.z) {
        discard;
    }
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a < 0.1) {
        discard;
    }
#ifdef STRENGTH_FROM_MARK
    color.a = 1.0 - texelFetch(Mark, pixel, 0).a;
#endif
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
