package com.blixu.blixuaddons.client.render;

import com.blixu.blixuaddons.BlixuAddons;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.util.Arrays;

/**
 * Textured fur (the cat tail): quads collected while the frame's cosmetics run, drawn with our fur
 * texture through vanilla's translucent entity type (texture × vertex colour, both sides), in one draw.
 * textures/misc/fur.png holds two 64×64 tiles side by side: the opaque streaky body (left) and the
 * see-through strands of the outer coat (right). Entity textures don't repeat, so callers give each
 * quad UVs inside one tile (0..1) and {@link #tileU} moves them onto the right half.
 * Positions are camera-relative.
 */
public final class FurRenderer {
	private FurRenderer() {}

	public static final int BODY = 0, COAT = 1;
	private static final Identifier TEX = BlixuAddons.id("textures/misc/fur.png");
	/** Full brightness: the colours already carry our own lighting. */
	private static final int LIGHT = 0xF000F0;
	private static final int STRIDE = 8; // x y z u v nx ny nz

	private static float[] buf = new float[STRIDE * 4 * 1536];
	private static int[] col = new int[4 * 1536];
	private static int count;

	public static void clear() {
		count = 0;
	}

	/** u (0..1 within a tile) on the atlas, for the body or the coat tile. */
	public static float tileU(int layer, float u) {
		return (layer == COAT ? 0.5f : 0f) + Math.min(1f, Math.max(0f, u)) * 0.5f;
	}

	public static void vertex(float x, float y, float z, float u, float v, int argb, float nx, float ny, float nz) {
		if ((count + 1) * STRIDE > buf.length) {
			buf = Arrays.copyOf(buf, buf.length * 2);
			col = Arrays.copyOf(col, col.length * 2);
		}
		int i = count * STRIDE;
		buf[i] = x; buf[i + 1] = y; buf[i + 2] = z; buf[i + 3] = u; buf[i + 4] = v;
		buf[i + 5] = nx; buf[i + 6] = ny; buf[i + 7] = nz;
		col[count++] = argb;
	}

	public static void submit(OrderedSubmitNodeCollector out, PoseStack pose) {
		int n = count - count % 4; // whole quads only
		if (n == 0) return;
		float[] b = buf;
		int[] c = col;
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(TEX), (p, vc) -> {
			for (int i = 0; i < n; i++) {
				int o = i * STRIDE;
				vc.addVertex(p, b[o], b[o + 1], b[o + 2]).setColor(c[i]).setUv(b[o + 3], b[o + 4])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(p, b[o + 5], b[o + 6], b[o + 7]);
			}
		});
	}
}
