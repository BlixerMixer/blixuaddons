package com.blixu.blixuaddons.client.render;

import com.blixu.blixuaddons.BlixuAddons;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Voidgloom laser walls in the GLSL designs (shaders/core/laser_wall): one quad per wall, collected
 * while the frame's visuals run and submitted in one draw. Walls are depth tested against the world
 * (hidden behind blocks) and blended over it; nothing is written to depth.
 */
public final class LaserWallRenderer {
	private LaserWallRenderer() {}

	private static final RenderPipeline PIPELINE = RenderPipeline.builder()
		.withBindGroupLayout(BindGroupLayouts.GLOBALS)
		.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
		.withLocation(BlixuAddons.id("pipeline/laser_wall"))
		.withVertexShader(BlixuAddons.id("core/laser_wall"))
		.withFragmentShader(BlixuAddons.id("core/laser_wall"))
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
		.withCull(false)
		.withVertexBinding(0, DefaultVertexFormat.ENTITY)
		.withPrimitiveTopology(PrimitiveTopology.QUADS)
		.build();
	private static final RenderType TYPE = RenderType.create("blixuaddons_laser_wall", RenderSetup.builder(PIPELINE).createRenderSetup());

	private static final int MAX = 32;
	/** Per wall: near-bottom corner (camera-relative), direction along the wall per block (x, y, z), length, height. */
	private static final float[][] WALLS = new float[MAX][8];
	private static int count;
	private static int style, colorA, colorB;
	private static float low;

	/** Dev harness only: a test wall (style > 0) standing at a world position, drawn every frame. */
	public static int devStyle;
	public static double devX, devY, devZ;

	static void addDevWall(WorldCtx ctx) {
		if (devStyle <= 0) return;
		look(devStyle, 0xE66BE3FF, 0xE879F9, false);
		add(ctx.rx(devX), ctx.ry(devY), ctx.rz(devZ), 1f, 0.08f, 0.35f, 12f, 3.5f);
	}

	public static void clear() {
		count = 0;
	}

	/** Style (1..4, see laser_wall.fsh), laser colour (alpha = opacity), second colour, for this frame's walls. */
	public static void look(int styleIndex, int laserArgb, int secondRgb, boolean lowEnd) {
		style = styleIndex;
		colorA = laserArgb;
		colorB = secondRgb;
		low = lowEnd ? 1f : 0f;
	}

	public static void add(float x, float y, float z, float dx, float dy, float dz, float length, float height) {
		if (count >= MAX || length < 0.1f || height < 0.1f) return;
		float[] w = WALLS[count++];
		w[0] = x; w[1] = y; w[2] = z; w[3] = dx; w[4] = dy; w[5] = dz; w[6] = length; w[7] = height;
	}

	public static void submit(OrderedSubmitNodeCollector out, PoseStack pose) {
		if (count == 0) return;
		int n = count;
		int br = (colorB >> 16) & 255, bg = (colorB >> 8) & 255, bb = colorB & 255;
		float vOff = style * 2f;
		out.submitCustomGeometry(pose, TYPE, (p, vc) -> {
			for (int i = 0; i < n; i++) {
				float[] w = WALLS[i];
				float L = w[6], h = w[7];
				int sizeX = bb + 256 * Math.min(127, Math.round(L)), sizeY = Math.min(32767, Math.round(h * 100));
				float ex = w[0] + w[3] * L, ey = w[1] + w[4] * L, ez = w[2] + w[5] * L;
				vertex(vc, p, w[0], w[1] + h, w[2], 0, 0 + vOff, br, bg, sizeX, sizeY);
				vertex(vc, p, ex, ey + h, ez, L, 0 + vOff, br, bg, sizeX, sizeY);
				vertex(vc, p, ex, ey, ez, L, 1 + vOff, br, bg, sizeX, sizeY);
				vertex(vc, p, w[0], w[1], w[2], 0, 1 + vOff, br, bg, sizeX, sizeY);
			}
		});
	}

	private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, int br, int bg, int sx, int sy) {
		vc.addVertex(p, x, y, z).setColor(colorA).setUv(u, v).setUv1(br, bg).setUv2(sx, sy).setNormal(low, 1f - low, 0f);
	}
}
