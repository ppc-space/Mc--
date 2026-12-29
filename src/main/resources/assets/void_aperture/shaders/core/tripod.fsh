#version 150
#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec2 panelUV;
in vec3 tint;
in float distanceToCamera;

out vec4 fragColor;

void main() {
    vec3 surface = texture(Sampler0, panelUV).rgb * tint;
    fragColor = linear_fog(vec4(surface, 1.0), distanceToCamera, FogStart, FogEnd, FogColor);
}