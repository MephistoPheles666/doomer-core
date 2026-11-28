#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(std140) uniform SamplerInfo { vec2 OutSize; vec2 InSize; };
layout(std140) uniform DoomerConfig { float Strength; };
layout(location = 0) out vec4 fragColor;
void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    vec3 gray = mix(vec3(l), c, 0.14) * vec3(0.76, 0.80, 0.83);
    gray = gray * 0.9 + vec3(0.025, 0.030, 0.035);
    vec2 p = texCoord * 2.0 - 1.0;
    float vignette = 1.0 - 0.27 * dot(p, p);
    fragColor = vec4(mix(c, max(vec3(0.0), gray * vignette), Strength), 1.0);
}
