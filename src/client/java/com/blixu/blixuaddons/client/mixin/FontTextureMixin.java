package com.blixu.blixuaddons.client.mixin;

import com.blixu.blixuaddons.BlixuAddons;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

/**
 * Remembers the glyph sheets of our own UI fonts ("blixuaddons:ui/0", ...) when they are created, the only
 * place their name is known (the GPU texture's label is just a number). GlyphRenderStateMixin then
 * draws glyphs from these sheets with smooth sampling.
 */
@Mixin(FontTexture.class)
public abstract class FontTextureMixin extends AbstractTexture {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void blixuaddons$rememberOurSheets(Supplier<String> label, GlyphRenderTypes renderTypes, boolean colored, CallbackInfo ci) {
		if (this.texture != null && label.get().startsWith(BlixuAddons.MOD_ID + ":")) com.blixu.blixuaddons.client.render.FontSheets.OURS.add(this.texture);
	}
}
