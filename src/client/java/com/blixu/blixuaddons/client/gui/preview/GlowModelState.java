package com.blixu.blixuaddons.client.gui.preview;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * A real mob or block model with the in-game glow on it (menu previews): drawn by {@link GlowModelRenderer}
 * through the same glow post chain the world uses, so design, colours, animation and settings all match.
 *
 * @param outline   outline colour as the world encodes it (GlowStyle.encode: rgb, opacity, look id)
 * @param unit      GUI pixels per block
 * @param auraPx    aura radius in GUI pixels
 */
public record GlowModelState(
	@Nullable EntityRenderState entity, @Nullable ItemStack block, int outline, float yaw, float tilt,
	int x0, int y0, int x1, int y1, float unit, float auraPx,
	Matrix3x2fc pose,
	@Nullable ScreenRectangle scissorArea,
	@Nullable ScreenRectangle bounds
) implements PictureInPictureRenderState {
	@Override
	public float scale() {
		return unit;
	}

	public static GlowModelState of(@Nullable EntityRenderState entity, @Nullable ItemStack block, int outline, float yaw, float tilt,
									float x, float y, float w, float h, float unit, float auraPx, Matrix3x2fc pose, @Nullable ScreenRectangle scissor) {
		Matrix3x2f frozen = new Matrix3x2f(pose);
		int x0 = Math.round(x), y0 = Math.round(y), x1 = Math.round(x + w), y1 = Math.round(y + h);
		ScreenRectangle area = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformMaxBounds(frozen);
		if (scissor != null) area = area.intersection(scissor);
		float poseScale = (float) Math.hypot(frozen.m00(), frozen.m01());
		return new GlowModelState(entity, block, outline, yaw, tilt, x0, y0, x1, y1, unit * poseScale, auraPx * poseScale, frozen, scissor, area);
	}
}
