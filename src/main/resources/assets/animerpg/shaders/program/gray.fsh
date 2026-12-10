#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 color = texture(DiffuseSampler, texCoord);
    // Яркость по восприятию, с подъёмом теней, чтобы мир был серым, а не тёмным
    float gray = pow(dot(color.rgb, vec3(0.299, 0.587, 0.114)), 0.7);
    fragColor = vec4(vec3(gray), color.a);
}
