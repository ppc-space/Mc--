#version 150
#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 Rotor;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform int FogShape;

out vec2 panelUV;
out vec3 tint;
out float distanceToCamera;

void main() {
    vec4 eye = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * eye;
    distanceToCamera = fog_distance(ModelViewMat, Position, FogShape);
    panelUV = UV0;
    tint = Color.rgb;
    // The output glass, guides and console display use emissive color.
    if (UV2.x < 0) return;

    ivec2 levels = ivec2(round(texelFetch(Sampler1, UV2, 0).rg * 255.0));
    vec3 ambient = texelFetch(Sampler2, levels, 0).rgb;
    vec3 n = normalize(Normal);
    n.xz = mat2(Rotor.x, -Rotor.y, Rotor.y, Rotor.x) * n.xz;
    vec3 key = normalize(vec3(-0.54, 0.79, 0.31));
    float diffuse = 0.58 + 0.13 * n.y + 0.46 * max(dot(n, key), 0.0);
    float ao = Color.a;
    vec3 viewNormal = normalize(mat3(ModelViewMat) * Normal);
    float grazing = 1.0 - abs(dot(viewNormal, normalize(-eye.xyz)));
    float metal = smoothstep(0.30, 0.82, max(Color.r, Color.b));
    float sheen = 0.12 * metal * grazing * grazing;
    tint = (Color.rgb * diffuse + vec3(sheen)) * ao * ambient;
}
