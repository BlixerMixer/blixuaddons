package com.blixu.blixuaddons.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/** The real, slowly turning model of the mob a name stands for, with an ESP glow behind it (menu previews). */
public final class MobModelPreview {
	private MobModelPreview() {}

	private static @Nullable String cachedName;
	private static @Nullable LivingEntity cached;

	/**
	 * Draws it in the box with the world's own glow ({@code outline} encoded like the world's: colour, opacity,
	 * look id); false when there's no world to make the mob in (the caller draws its fallback).
	 */
	public static boolean draw(GuiGraphicsExtractor g, String name, int outline, float auraScale, float time, float x, float y, float w, float h) {
		LivingEntity mob = mob(name);
		if (mob == null) return false;
		drawEntity(g, mob, outline, auraScale, time, x, y, w, h);
		return true;
	}

	/** Any living entity (your own player too) turning slowly, with the world's glow in {@code outline}'s colour and look. */
	public static void drawEntity(GuiGraphicsExtractor g, LivingEntity mob, int outline, float auraScale, float time, float x, float y, float w, float h) {
		EntityRenderState rs = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob).createRenderState(mob, 1f);
		rs.shadowPieces.clear();
		if (rs instanceof LivingEntityRenderState l) {
			l.bodyRot = 180f + time * 40f % 360f;
			l.yRot = 0;
			l.xRot = 0;
			l.boundingBoxWidth /= l.scale;
			l.boundingBoxHeight /= l.scale;
			l.scale = 1f;
		}
		float bbW = Math.max(rs.boundingBoxWidth, 0.6f), bbH = Math.max(rs.boundingBoxHeight, 0.5f);
		float unit = Math.min(h * 0.68f / bbH, w * 0.5f / bbW); // GUI px per block; the rest of the box is room for the aura
		((com.blixu.blixuaddons.client.mixin.GuiGraphicsAccessor) g).blixuaddons$guiRenderState().addPicturesInPictureState(
			com.blixu.blixuaddons.client.gui.preview.GlowModelState.of(rs, null, outline, 0, 0, x, y, w, h, unit,
				com.blixu.blixuaddons.client.feature.GlowStyle.AURA_BLOCKS * unit * auraScale, g.pose(), Ui.currentScissor()));
	}

	private static @Nullable LivingEntity mob(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		String key = name.toLowerCase(Locale.ROOT).trim();
		if (cached != null && key.equals(cachedName) && cached.level() == mc.level) return cached;
		Entity e = typeFor(key).create(mc.level, EntitySpawnReason.LOAD);
		if (e != null) e.setId(-42_000); // render hooks read the id; a negative one is never a real entity
		cached = e instanceof LivingEntity l ? l : null;
		cachedName = key;
		return cached;
	}

	/** Vanilla type whose name is in the mob's name ("Ranger Wolf" -> wolf), SkyBlock names mapped by hand, else a zombie. */
	static EntityType<?> typeFor(String name) {
		if (name.contains("zealot") || name.contains("voidling") || name.contains("voidgloom") || name.contains("seraph")) return net.minecraft.world.entity.EntityTypes.ENDERMAN;
		if (name.contains("sven") || name.contains("packmaster")) return net.minecraft.world.entity.EntityTypes.WOLF;
		if (name.contains("tarantula") || name.contains("broodfather")) return net.minecraft.world.entity.EntityTypes.SPIDER;
		if (name.contains("revenant") || name.contains("atoned")) return net.minecraft.world.entity.EntityTypes.ZOMBIE;
		if (name.contains("demonlord") || name.contains("inferno")) return net.minecraft.world.entity.EntityTypes.BLAZE;
		EntityType<?> best = net.minecraft.world.entity.EntityTypes.ZOMBIE;
		int bestLen = 0;
		for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
			String n = t.getDescription().getString().toLowerCase(Locale.ROOT);
			if (n.length() > bestLen && name.contains(n) && t != net.minecraft.world.entity.EntityTypes.PLAYER) {
				best = t;
				bestLen = n.length();
			}
		}
		return best;
	}

	public static void selfCheck() {
		if (typeFor("ranger wolf") != net.minecraft.world.entity.EntityTypes.WOLF || typeFor("zealot") != net.minecraft.world.entity.EntityTypes.ENDERMAN || typeFor("cave spider") != net.minecraft.world.entity.EntityTypes.CAVE_SPIDER)
			throw new IllegalStateException("Mob preview types");
	}
}
