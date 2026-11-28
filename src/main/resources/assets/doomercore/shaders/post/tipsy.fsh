#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(std140) uniform SamplerInfo { vec2 OutSize; vec2 InSize; };
layout(std140) uniform TipsyConfig { float Radius; float Ghost; };
layout(location = 0) out vec4 fragColor;
vec3 soft(vec2 uv) {
    // Radius is given in pixels of a 1080 line picture.
    vec2 reach = vec2(Radius * InSize.y / 1080.0) / InSize;
    vec3 sum = texture(InSampler, uv).rgb * 2.0;
    for (int i = 0; i < 8; i++) {
        float angle = float(i) * 0.785398;
        vec2 direction = vec2(cos(angle), sin(angle));
        sum += texture(InSampler, uv + direction * reach).rgb;
        sum += texture(InSampler, uv + direction * reach * 2.0).rgb * 0.5;
    }
    return sum / 14.0;
}
void main() {
    vec3 colour = soft(texCoord);
    if (Ghost > 0.0) {
        vec2 apart = vec2(Ghost * InSize.y / 1080.0, 0.0) / InSize;
        colour = mix(colour, 0.5 * (soft(texCoord + apart) + soft(texCoord - apart)), 0.45);
    }
    fragColor = vec4(colour, 1.0);
}
