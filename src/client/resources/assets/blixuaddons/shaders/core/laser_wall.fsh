#version 330

// Voidgloom laser wall styles (designed on the Claude · Design Lab page in Figma):
//   1 Void Runes          - dark slab, rim in the laser colour, End glyphs scrolling along it
//   2 Nebula Rift         - the slab torn open onto a drifting nebula full of stars
//   3 Constellation Runes - the glyphs drawn as star constellations over a nebula wash
//   4 Flame               - tongues of fire rising off a white-hot base line
// Coordinates are in blocks, so the patterns keep their size on short and long walls alike.

#moj_import <minecraft:globals.glsl>
#moj_import <blixuaddons:noise.glsl>

in vec2 vUV;          // x: blocks along the wall, y: 0 at the top .. 1 at the bottom
flat in vec4 vColA;   // laser colour (yellow when the server lags), a = opacity
flat in vec3 vColB;   // second colour
flat in vec3 vSize;   // length, height, low-end
flat in int vStyle;

out vec4 fragColor;

float segDist(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h);
}

// 7 End glyphs x 4 segments (x0, y0, x1, y1) in a unit box, y down; unused segments repeat a point
const vec4 GLYPH[28] = vec4[28](
    vec4(0, 0, 1, 0), vec4(1, 0, 1, 1), vec4(1, 1, 0.3, 1), vec4(0.3, 1, 0.3, 1),
    vec4(0.5, 0, 0.5, 1), vec4(0.5, 1, 0, 0.5), vec4(0, 0.5, 1, 0.5), vec4(1, 0.5, 1, 0.5),
    vec4(0, 1, 0.5, 0), vec4(0.5, 0, 1, 1), vec4(1, 1, 0.2, 0.6), vec4(0.2, 0.6, 0.8, 0.6),
    vec4(0, 0, 0, 1), vec4(0, 1, 1, 1), vec4(1, 1, 1, 0.4), vec4(1, 0.4, 0.4, 0.4),
    vec4(0, 0.2, 1, 0.2), vec4(1, 0.2, 0.5, 0.2), vec4(0.5, 0.2, 0.5, 1), vec4(0.5, 1, 0, 0.8),
    vec4(0.2, 0, 1, 0.5), vec4(1, 0.5, 0.2, 1), vec4(0.2, 1, 0.2, 1), vec4(0.2, 1, 0.2, 1),
    vec4(0, 0, 1, 1), vec4(1, 1, 0.5, 0.5), vec4(0.5, 0.5, 1, 0), vec4(1, 0, 0, 1)
);

/** Glyphs along the wall: x = distance to the nearest stroke, y = to the nearest stroke end (stars),
 *  z = this glyph's pulse 0..1, w = position along the nearest stroke 0..1 (for dashes). In blocks. */
vec4 glyphs(vec2 pos, float H, float t, float scroll) {
    float cw = max(0.9, H * 0.42);
    float gh = min(H * 0.44, cw * 0.95), gw = gh * 0.6;
    float x = pos.x - t * scroll;
    float cell = floor(x / cw);
    vec2 local = vec2((x - cell * cw - (cw - gw) * 0.5) / gw, (pos.y - (H - gh) * 0.5) / gh);
    vec4 r = vec4(1e3, 1e3, 0.0, 0.0);
    if (local.x < -0.3 || local.x > 1.3 || local.y < -0.3 || local.y > 1.3) return r;
    int g = int(hash12(vec2(cell, 7.0)) * 7.0) % 7;
    for (int i = 0; i < 4; i++) {
        vec4 s = GLYPH[g * 4 + i];
        vec2 a = s.xy * vec2(gw, gh), b = s.zw * vec2(gw, gh), p = local * vec2(gw, gh);
        float d = segDist(p, a, b);
        if (d < r.x) {
            vec2 ba = b - a;
            r.x = d;
            r.w = clamp(dot(p - a, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0) * length(ba);
        }
        r.y = min(r.y, min(length(p - a), length(p - b)));
    }
    r.z = pow(0.5 + 0.5 * sin(t * 1.6 + cell * 2.3), 8.0);
    return r;
}

float stars(vec2 pos, float cell, float density, float t) {
    vec2 c = floor(pos / cell);
    float h = hash12(c + 3.7);
    if (h > density) return 0.0;
    vec2 at = (c + 0.2 + 0.6 * vec2(hash12(c + 1.3), hash12(c + 8.1))) * cell;
    float d = length(pos - at);
    float tw = 0.6 + 0.4 * sin(t * (1.5 + 2.0 * hash12(c + 4.4)) + h * 40.0);
    return smoothstep(cell * 0.12, 0.0, d) * tw;
}

/** Glow of the wall's outline (0 on the edge, falling off inward), in blocks. */
float rim(vec2 pos, float L, float H, float w) {
    float e = min(min(pos.y, H - pos.y), min(pos.x, L - pos.x));
    return exp(-e / w);
}

vec3 nebula(vec2 pos, float t, vec3 a, vec3 b, bool low, out float dens) {
    vec2 q = pos * 0.55 + vec2(t * 0.06, t * 0.02);
    int oct = low ? 3 : 5;
    float w = fbm2(q + 3.1, oct);
    float n = fbm2(q + w * 1.8, oct);
    dens = smoothstep(0.3, 0.75, n);
    vec3 col = mix(vec3(0.45, 0.2, 0.9), b, smoothstep(0.35, 0.7, n));
    col = mix(col, a, smoothstep(0.55, 0.85, w) * 0.65);
    return col + mix(b, vec3(1.0), 0.5) * pow(n, 5.0) * 1.5;
}

void main() {
    float L = max(vSize.x, 0.5), H = max(vSize.y, 0.3);
    bool low = vSize.z > 0.5;
    float t = GameTime * 1200.0;
    vec2 pos = vec2(vUV.x, vUV.y * H);      // blocks: x along, y down from the top
    vec3 A = vColA.rgb, Bc = vColB;
    vec4 c;

    if (vStyle == 4) {
        // Flame: heat from the base, shaped by rising noise
        float hb = H - pos.y;
        float n = fbm2(vec2(pos.x * 1.8, hb * 1.2 - t * 2.6), low ? 2 : 4);
        float top = H * (0.22 + 0.62 * n);
        float heat = clamp(1.0 - hb / top, 0.0, 1.0);
        if (!low) heat *= 0.55 + 0.45 * fbm2(vec2(pos.x * 4.0, hb * 3.0 - t * 4.0), 3);
        vec3 col = mix(A, Bc, smoothstep(0.2, 0.6, heat));
        col = mix(col, vec3(1.0, 0.97, 0.92), smoothstep(0.72, 1.0, heat));
        float a = smoothstep(0.04, 0.35, heat);
        float base = exp(-hb / 0.05);
        c = vec4(mix(col, vec3(1.0), base), max(a, base));
    } else {
        // the three slab styles share a dark body and a rim in the laser colour
        vec3 col = vec3(0.04, 0.015, 0.08);
        float alpha = 0.86;
        float r = rim(pos, L, H, 0.05) + 0.35 * rim(pos, L, H, 0.3);
        if (vStyle == 2) {
            float dens;
            vec3 neb = nebula(pos, t, A, Bc, low, dens);
            col = mix(col, neb, dens * 0.9);
            col += vec3(1.0) * stars(pos, 0.22, 0.25, t) + vec3(0.85, 0.9, 1.0) * stars(pos + 7.0, 0.5, 0.35, t * 0.7) * 0.8;
        } else if (vStyle == 3) {
            float dens;
            vec3 neb = nebula(pos, t * 0.6, A, Bc, low, dens);
            col = mix(col, neb * 0.55, dens * 0.6);
            col += vec3(0.85, 0.85, 1.0) * stars(pos + 3.0, 0.3, 0.2, t) * 0.6;
            vec4 g = glyphs(pos, H, t, 0.12);
            // dotted lines between the stars, then the stars themselves (one lights up at a time)
            float dash = step(0.5, fract(g.w / 0.12));
            col += mix(Bc, vec3(1.0), 0.4) * smoothstep(0.022, 0.0, g.x) * dash * 0.55;
            float star = smoothstep(0.07, 0.0, g.y), halo = smoothstep(0.25, 0.0, g.y);
            col += vec3(1.0) * star * (0.7 + 0.8 * g.z) + Bc * halo * (0.25 + 0.5 * g.z);
        } else {
            // Void Runes: an inner border and glowing glyphs that drift along the slab
            float inner = rim(pos - vec2(0.0, 0.0), L, H, 0.02);
            float ib = smoothstep(0.03, 0.0, abs(min(min(pos.y, H - pos.y), min(pos.x, L - pos.x)) - min(0.12, H * 0.08)));
            col += Bc * ib * 0.45;
            vec4 g = glyphs(pos, H, t, 0.35);
            float stroke = smoothstep(0.05, 0.015, g.x), glow = smoothstep(0.22, 0.0, g.x);
            vec3 gc = mix(Bc, vec3(1.0), 0.35);
            col += gc * stroke * (0.75 + 0.6 * g.z) + Bc * glow * (0.25 + 0.4 * g.z);
        }
        col = mix(col, mix(A, vec3(1.0), 0.25), clamp(r, 0.0, 1.0));
        c = vec4(col, max(alpha, clamp(r, 0.0, 1.0)));
    }
    fragColor = vec4(c.rgb, c.a * vColA.a);
}
