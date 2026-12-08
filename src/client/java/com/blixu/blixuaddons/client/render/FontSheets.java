package com.blixu.blixuaddons.client.render;

import com.mojang.blaze3d.textures.GpuTexture;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Glyph sheets of our own UI fonts, drawn with smooth sampling (see FontTextureMixin, GlyphRenderStateMixin). */
public final class FontSheets {
	private FontSheets() {}

	public static final Set<GpuTexture> OURS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
}
