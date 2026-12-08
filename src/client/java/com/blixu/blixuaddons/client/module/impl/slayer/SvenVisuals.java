package com.blixu.blixuaddons.client.module.impl.slayer;

import com.blixu.blixuaddons.client.feature.MobGlow;
import com.blixu.blixuaddons.client.feature.slayer.SvenTracker;
import com.blixu.blixuaddons.client.module.Category;
import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.setting.BoolSetting;
import com.blixu.blixuaddons.client.module.setting.ColorSetting;
import com.blixu.blixuaddons.client.module.setting.SectionSetting;
import com.blixu.blixuaddons.client.render.Ui;
import com.blixu.blixuaddons.client.render.UiFont;
import com.blixu.blixuaddons.client.render.WorldCtx;
import com.blixu.blixuaddons.client.style.Colors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;

import java.util.HashSet;
import java.util.Set;

/**
 * Sven Packmaster Tier V: always shows which wolf to hit. Normally that's the boss; once it turns invisible
 * and possesses one of its Alpha Chiefs, the possessed Chief glows instead (see {@link SvenTracker} for how
 * it's found). Other players' Sven wolves, and optionally your Chiefs that aren't possessed, are hidden.
 */
public class SvenVisuals extends Module {
	public final SectionSetting secTarget = add(new SectionSetting("sec_target", "Wolf to hit", "The boss, or the Alpha Chief it possessed"));
	public final BoolSetting glow = add(new BoolSetting("glow", "Glow the wolf to hit", true));
	public final ColorSetting bossColor = add(new ColorSetting("boss_color", "Boss colour", 0xE8F4FF).visibleWhen(glow::get));
	public final ColorSetting possessedColor = add(new ColorSetting("possessed_color", "Possessed Chief colour", 0xFF3355).visibleWhen(glow::get));
	public final BoolSetting tracer = add(new BoolSetting("tracer", "Line to the wolf to hit", true));
	public final BoolSetting label = add(new BoolSetting("label", "Show which Chief is possessed", true));
	public final SectionSetting secHide = add(new SectionSetting("sec_hide", "Hide wolves", "Less clutter in crowded caves"));
	public final BoolSetting hideOthers = add(new BoolSetting("hide_others", "Hide other players' Sven wolves", true));
	public final BoolSetting hideChiefs = add(new BoolSetting("hide_chiefs", "Hide your Chiefs you shouldn't hit (they still hit you)", true));

	/** Entity ids not to draw this tick (wolves and their name tags). */
	public static final Set<Integer> HIDE = new HashSet<>();

	public SvenVisuals() {
		super("sven", "Sven Packmaster",
			"Wolf slayer Tier V: finds the wolf the boss possessed, glows it, and hides the other wolves.",
			Category.SLAYERS, "target", true);
		// glow before the other slayer glows (chained, so Voidgloom keeps working)
		var prevGlow = MobGlow.featureGlow;
		var prevLook = MobGlow.featureLook;
		MobGlow.featureGlow = id -> {
			int c = glowColorOf(id);
			return c != 0 ? c : prevGlow.applyAsInt(id);
		};
		MobGlow.featureLook = id -> glowColorOf(id) != 0 ? com.blixu.blixuaddons.client.feature.GlowStyle.SLAYER_BOSS : prevLook.applyAsInt(id);
	}

	private int glowColorOf(int id) {
		if (!isEnabled() || !glow.get() || id < 0 || id != SvenTracker.targetId) return 0;
		return (SvenTracker.possessing ? possessedColor.argb() : bossColor.argb()) | 0xFF000000;
	}

	/** True when this entity should not be drawn (render hook). */
	public static boolean hidden(Entity e) {
		return !HIDE.isEmpty() && HIDE.contains(e.getId());
	}

	@Override
	public void onTick(Minecraft mc) {
		SvenTracker.tick(mc);
		HIDE.clear();
		if (hideOthers.get()) HIDE.addAll(SvenTracker.others);
		// only the wolf to hit stays: all your Chiefs while the boss is visible, all but the possessed one
		// once it possesses (while it's still being worked out, nothing of yours is hidden)
		if (hideChiefs.get() && (!SvenTracker.possessing || SvenTracker.targetId >= 0)) {
			for (int id : SvenTracker.chiefs.keySet()) {
				if (id == SvenTracker.targetId) continue;
				HIDE.add(id);
				HIDE.addAll(SvenTracker.chiefTags.getOrDefault(id, java.util.List.of()));
			}
		}
	}

	@Override
	public void onWorldRender(WorldCtx ctx) {
		if (!tracer.get() || SvenTracker.targetId < 0 || ctx.mc.level == null) return;
		Entity t = ctx.mc.level.getEntity(SvenTracker.targetId);
		if (t == null) return;
		int c = (SvenTracker.possessing ? possessedColor.argb() : bossColor.argb()) | 0xFF000000;
		double x = t.getX(), y = t.getY() + t.getBbHeight() / 2, z = t.getZ();
		double sx = ctx.cam.x + ctx.forward.x, sy = ctx.cam.y + ctx.forward.y, sz = ctx.cam.z + ctx.forward.z;
		ctx.xrayLine(sx, sy, sz, x, y, z, Colors.withAlpha(c, 0.3f), Colors.withAlpha(c, 0.3f), 7);
		ctx.xrayLine(sx, sy, sz, x, y, z, c, c, 2.5f);
	}

	@Override
	public void onHud(GuiGraphicsExtractor g, float dt) {
		if (!label.get() || !SvenTracker.possessing) return;
		String type = SvenTracker.targetType();
		String text = type != null ? "POSSESSED: " + type + " Wolf" : "POSSESSED: finding it...";
		float w = Ui.width(text, UiFont.SEMIBOLD) + 16, x = (g.guiWidth() - w) / 2f, y = g.guiHeight() * 0.22f;
		Ui.rect(g, x, y, w, 16, 4, 0xE0101218);
		Ui.outline(g, x, y, w, 16, 4, 1, (possessedColor.argb() | 0xFF000000));
		Ui.text(g, text, x + 8, y + 4, type != null ? (possessedColor.argb() | 0xFF000000) : 0xFF9097AB, UiFont.SEMIBOLD);
	}

	@Override
	protected void onDisable() {
		SvenTracker.reset();
		HIDE.clear();
	}

	@Override
	public void onWorldChange() {
		SvenTracker.reset();
		HIDE.clear();
	}
}
