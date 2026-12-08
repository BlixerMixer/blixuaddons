package com.blixu.blixuaddons.client.module.impl.camera;

import com.blixu.blixuaddons.client.module.Category;
import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.setting.BoolSetting;
import com.blixu.blixuaddons.client.module.setting.ColorSetting;
import com.blixu.blixuaddons.client.module.setting.EnumSetting;
import com.blixu.blixuaddons.client.module.setting.NumberSetting;
import com.blixu.blixuaddons.client.render.ScreenProjector;
import com.blixu.blixuaddons.client.render.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Third-person play: shrinks your own model (only on your screen, only in third person) and draws a
 * crosshair where you're really aiming. The game hides the crosshair in third person, and the screen
 * centre isn't your aim there (the camera sits behind you), so the crosshair is placed at the point
 * your eye ray hits, projected onto the screen. Visual only.
 */
public class ThirdPersonAim extends Module {
	public final NumberSetting playerScale = add(new NumberSetting("player_scale", "Your size in third person", 0.6, 0.2, 1, 0.05));
	public enum CrosshairStyle { VANILLA("Vanilla cross"), CUSTOM("Custom");
		public final String label;
		CrosshairStyle(String l) { label = l; }
	}

	public final BoolSetting crosshair = add(new BoolSetting("crosshair", "Aim crosshair", true));
	public final EnumSetting<CrosshairStyle> crosshairStyle = add(new EnumSetting<CrosshairStyle>("crosshair_style", "Crosshair style", CrosshairStyle.VANILLA, c -> c.label).visibleWhen(crosshair::get));
	public final NumberSetting size = add(new NumberSetting("size", "Crosshair size", 5, 2, 12, 0.5).visibleWhen(this::custom));
	public final NumberSetting gap = add(new NumberSetting("gap", "Crosshair gap", 2, 0, 6, 0.5).visibleWhen(this::custom));
	public final ColorSetting color = add(new ColorSetting("color", "Crosshair colour", 0xFFFFFF).visibleWhen(this::custom));
	public final BoolSetting entityColorOn = add(new BoolSetting("entity_color_on", "Different colour on a mob or player", true).visibleWhen(this::custom));
	public final ColorSetting entityColor = add(new ColorSetting("entity_color", "On a mob or player", 0xFF4D5E).visibleWhen(() -> custom() && entityColorOn.get()));

	private static final net.minecraft.resources.Identifier VANILLA_CROSSHAIR = net.minecraft.resources.Identifier.withDefaultNamespace("hud/crosshair");

	private boolean custom() {
		return crosshair.get() && crosshairStyle.get() == CrosshairStyle.CUSTOM;
	}
	public final NumberSetting range = add(new NumberSetting("range", "Aim distance when nothing is hit (blocks)", 64, 8, 256, 4).visibleWhen(crosshair::get));

	public ThirdPersonAim() {
		super("third_person_aim", "Third Person Aim",
			"Shrink yourself in third person and see a crosshair where you're really aiming.",
			Category.CAMERA, "target", false);
	}

	/** Your current model size for cosmetics drawn around you: the player size while shrinking, else 1. */
	public static float selfScale() {
		ThirdPersonAim a = com.blixu.blixuaddons.client.module.ModuleManager.active(ThirdPersonAim.class);
		return a != null && a.shrinking() ? a.playerScale.getF() : 1f;
	}

	/** True while your own model should be shrunk: third person, in the world (not inventory previews). */
	public boolean shrinking() {
		Minecraft mc = Minecraft.getInstance();
		return !mc.options.getCameraType().isFirstPerson() && mc.gui.screen() == null;
	}

	@Override
	public void onHud(GuiGraphicsExtractor g, float dt) {
		Minecraft mc = Minecraft.getInstance();
		if (!crosshair.get() || mc.player == null || mc.options.getCameraType().isFirstPerson()) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		HitResult hit = mc.hitResult;
		Vec3 aim;
		if (hit != null && hit.getType() != HitResult.Type.MISS) {
			aim = hit.getLocation();
		} else {
			// nothing within reach: aim far along your look (where a bow shot would head)
			aim = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(range.get()));
		}
		ScreenProjector.begin(g.guiWidth(), g.guiHeight());
		if (!ScreenProjector.project(aim.x, aim.y, aim.z)) return; // behind the camera (front view)
		float cx = ScreenProjector.x, cy = ScreenProjector.y;
		if (crosshairStyle.get() == CrosshairStyle.VANILLA) {
			// the game's own crosshair (same sprite and colour-inverting blend), just moved to your aim
			g.nextStratum();
			g.blitSprite(net.minecraft.client.renderer.RenderPipelines.CROSSHAIR, VANILLA_CROSSHAIR, Math.round(cx - 7.5f), Math.round(cy - 7.5f), 15, 15);
			return;
		}
		boolean onEntity = hit != null && hit.getType() == HitResult.Type.ENTITY;
		int c = (onEntity && entityColorOn.get() ? entityColor.argb() : color.argb()) | 0xFF000000;
		float s = size.getF(), gp = gap.getF(), t = 1f;
		int outline = 0xB0000000;
		// a dark outline first so it reads on bright and dark backgrounds
		cross(g, cx, cy, s + 0.5f, gp - 0.5f, t + 1f, outline);
		cross(g, cx, cy, s, gp, t, c);
		Ui.rect(g, cx - 0.5f, cy - 0.5f, 1f, 1f, 0, c);
	}

	private static void cross(GuiGraphicsExtractor g, float cx, float cy, float s, float gp, float t, int c) {
		float h = t / 2f;
		Ui.rect(g, cx - gp - s, cy - h, s, t, 0, c);
		Ui.rect(g, cx + gp, cy - h, s, t, 0, c);
		Ui.rect(g, cx - h, cy - gp - s, t, s, 0, c);
		Ui.rect(g, cx - h, cy + gp, t, s, 0, c);
	}
}
