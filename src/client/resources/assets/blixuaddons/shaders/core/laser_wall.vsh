#version 330

// Voidgloom laser walls: one quad per wall, painted by laser_wall.fsh. Settings ride on the vertices:
//   Color = laser colour (rgb) + opacity (a)
//   UV0   = (blocks along the wall, 0 top .. 1 bottom + style * 2)
//   UV1   = second colour red, green (0..255)
//   UV2   = (second colour blue + wall length in blocks * 256, wall height in blocks * 100)
//   Normal.x = Low-End Mode

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec2 vUV;
flat out vec4 vColA;
flat out vec3 vColB;
flat out vec3 vSize; // x = length, y = height (blocks), z = Low-End Mode
flat out int vStyle;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vStyle = int(floor(UV0.y / 2.0));
    vUV = vec2(UV0.x, UV0.y - float(vStyle) * 2.0);
    vColA = Color;
    float b = mod(float(UV2.x), 256.0);
    vColB = vec3(float(UV1.x), float(UV1.y), b) / 255.0;
    vSize = vec3(floor(float(UV2.x) / 256.0), float(UV2.y) / 100.0, Normal.x > 0.5 ? 1.0 : 0.0);
}
