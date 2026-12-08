package com.blixu.blixuaddons.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Smooth glyphs for our own UI fonts only. Minecraft draws every GUI glyph nearest-pixel, which suits its
 * pixel font, but our TrueType fonts are rasterized larger than drawn (oversample) and look jagged when
 * shrunk that way. Glyphs from our sheets (FontSheets.OURS) sample linearly instead.
 */
@Mixin(GlyphRenderState.class)
public abstract class GlyphRenderStateMixin {
	@Shadow @Final private TextRenderable renderable;

	@Inject(method = "textureSetup", at = @At("HEAD"), cancellable = true)
	private void blixuaddons$smoothOurFonts(CallbackInfoReturnable<TextureSetup> cir) {
		var view = renderable.textureView();
		if (view != null && com.blixu.blixuaddons.client.render.FontSheets.OURS.contains(view.texture())) {
			cir.setReturnValue(TextureSetup.singleTextureWithLightmap(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
		}
	}
}
