#version 330

// Depth of the bright lines only. The faint light between them is left out, so water behind it stays in sight.

uniform sampler2D Sampler0;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    if (color.a < 0.49) {
        discard;
    }
    fragColor = color;
}
