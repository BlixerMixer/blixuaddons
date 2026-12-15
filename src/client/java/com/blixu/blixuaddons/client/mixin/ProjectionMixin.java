package com.blixu.blixuaddons.client.mixin;

import com.blixu.blixuaddons.client.module.ModuleManager;
import com.blixu.blixuaddons.client.module.impl.camera.StretchedResolution;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Projection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Stretched Resolution: the world (and first-person hand) perspective is set up with the window's
 * height but a narrower width, so the image is stretched sideways to fill the screen. Only
 * projections sized to the full window are touched, so menu previews keep their own aspect.
 */
@Mixin(Projection.class)
public abstract class ProjectionMixin {
	@ModifyVariable(method = "setupPerspective", at = @At("HEAD"), argsOnly = true, ordinal = 3)
	private float blixuaddons$stretchWidth(float width, @Local(argsOnly = true, ordinal = 4) float height) {
		StretchedResolution s = ModuleManager.active(StretchedResolution.class);
		if (s == null || height <= 0f) return width;
		Window window = Minecraft.getInstance().getWindow();
		if ((int) width != window.getWidth() || (int) height != window.getHeight()) return width;
		Float aspect = s.aspect();
		return aspect == null ? width : height * aspect;
	}
}
