#version 450

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(binding = 0) uniform UniformBufferObject {
    mat4 MVP;
    mat4 ModelViewMat;
    vec3 Light0_Direction;
    vec3 Light1_Direction;
    vec4 MtrLightParams;
};

layout(binding = 3) uniform sampler2D Sampler1;
layout(binding = 4) uniform sampler2D Sampler2;

layout(location = 0) out vec4 vertexColor;
layout(location = 1) out vec4 lightMapColor;
layout(location = 2) out vec4 overlayColor;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) out float vertexDistance;

const float MINECRAFT_LIGHT_POWER = 0.6;
const float MINECRAFT_AMBIENT_LIGHT = 0.4;

vec4 mtr_mix_light(vec3 lightDir0, vec3 lightDir1, vec3 normal, vec4 color) {
    vec3 d0 = length(lightDir0) > 1e-6 ? normalize(lightDir0) : vec3(0.0, 1.0, 0.0);
    vec3 d1 = length(lightDir1) > 1e-6 ? normalize(lightDir1) : vec3(0.0, 1.0, 0.0);
    float l0 = max(0.0, dot(d0, normal));
    float l1 = max(0.0, dot(d1, normal));
    float accum = min(1.0, (l0 + l1) * MINECRAFT_LIGHT_POWER + MINECRAFT_AMBIENT_LIGHT);
    return vec4(color.rgb * accum, color.a);
}

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = MVP * vec4(Position, 1.0);

    vertexDistance = length(viewPos.xyz);

    vec3 rawNormal = mat3(ModelViewMat) * Normal;
    float nLen = length(rawNormal);
    vec3 viewNormal = nLen > 1e-6 ? (rawNormal / nLen) : vec3(0.0, 1.0, 0.0);

    vertexColor = mtr_mix_light(Light0_Direction, Light1_Direction, viewNormal, Color);

    ivec2 lmUv = (MtrLightParams.x >= 0.0)
        ? ivec2(int(MtrLightParams.x + 0.5), int(MtrLightParams.y + 0.5))
        : UV2;
    ivec2 lmCoord = clamp(lmUv / 16, ivec2(0), ivec2(15));
    lightMapColor = texelFetch(Sampler2, lmCoord, 0);

    ivec2 ovUv = (MtrLightParams.z >= 0.0)
        ? ivec2(int(MtrLightParams.z + 0.5), int(MtrLightParams.w + 0.5))
        : UV1;
    overlayColor = texelFetch(Sampler1, clamp(ovUv, ivec2(0), ivec2(15)), 0);

    texCoord0 = UV0;
}
