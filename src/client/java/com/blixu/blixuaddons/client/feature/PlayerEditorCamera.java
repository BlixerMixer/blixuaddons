package com.blixu.blixuaddons.client.feature;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * Camera for the Player Customizer: it starts in front of you, facing you, and only moves when you
 * drag (spin / tilt) or scroll (zoom). Picking a cosmetic eases the camera in onto it; dropping the
 * pick eases back out to the whole body. The focus point is stored relative to your feet, so it stays
 * on you even if you're moving. Camera only: your rotation stays put.
 */
public final class PlayerEditorCamera {
	private PlayerEditorCamera() {}

	private static boolean active;
	private static @Nullable CameraType previous;

	private static boolean worldMode;
	private static boolean hideGuiBefore;

	// orbit: yaw relative to "in front of the player", pitch, zoom (1 = whole body)
	private static float baseYaw, userYaw, userPitch = 8f, zoom = 1f;
	// eased focus (offset from the player's feet) and distance
	private static double fx, fy = 1.05, fz;
	private static double tfx, tfy = 1.05, tfz;
	private static float dist = 3.4f, targetDist = 3.4f;
	private static long lastNanos;
	/** Yaw the camera is swinging to (a picked part's side), or NaN when it stays put. */
	private static float targetYaw = Float.NaN;

	/** Default camera distance to see the whole player. */
	public static final float BODY_DISTANCE = 3.4f;

	public static void begin() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		lookForward(mc);
		active = true;
		worldMode = false;
		baseYaw = mc.player.getYRot() + 180f; // in front of the player, looking at them
		userYaw = 0f;
		userPitch = 8f;
		focusBody();
		fx = tfx; fy = tfy; fz = tfz;
		dist = targetDist;
		lastNanos = System.nanoTime();
		targetYaw = Float.NaN;
		previous = mc.options.getCameraType();
		mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		// a clean stage: no HUD while customizing (like F1)
		hideGuiBefore = mc.gui.hud.isHidden();
		if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
	}

	/** World editor: first person, level view straight ahead, HUD hidden like F1. */
	public static void beginWorld() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		lookForward(mc);
		worldMode = true;
		hideGuiBefore = mc.gui.hud.isHidden();
		if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
		previous = mc.options.getCameraType();
		mc.options.setCameraType(CameraType.FIRST_PERSON);
	}

	/** Level the view (pitch 0) and line the body up with it, so you face straight ahead. */
	private static void lookForward(Minecraft mc) {
		var p = mc.player;
		p.setXRot(0f);
		p.xRotO = 0f;
		p.setYHeadRot(p.getYRot());
		p.setYBodyRot(p.getYRot());
	}

	public static void end() {
		Minecraft mc = Minecraft.getInstance();
		if (worldMode || active) {
			worldMode = false;
			if (mc.gui.hud.isHidden() != hideGuiBefore) mc.gui.hud.toggle();
		}
		active = false;
		if (previous != null) mc.options.setCameraType(previous);
		previous = null;
	}

	public static boolean active() {
		return active && Minecraft.getInstance().player != null;
	}

	// ---- controls

	/** Drag: spin around you and tilt up/down. */
	public static void drag(double dx, double dy) {
		targetYaw = Float.NaN; // your drag wins over any swing in progress
		userYaw += (float) dx * 0.55f;
		userPitch = Mth.clamp(userPitch + (float) dy * 0.35f, -35f, 70f);
	}

	/** Scroll: zoom in/out around the current focus. */
	public static void scroll(double amount) {
		zoom = Mth.clamp(zoom * (amount > 0 ? 0.88f : 1.12f), 0.35f, 1.8f);
	}

	/** Look at the whole body. */
	public static void focusBody() {
		tfx = 0; tfy = 1.05; tfz = 0;
		targetDist = BODY_DISTANCE;
		targetYaw = Float.NaN;
		zoom = 1f;
	}

	/** Ease in onto a world point (a picked cosmetic) at a distance fitted to its size. */
	public static void focusOn(double wx, double wy, double wz, float radius) {
		var p = Minecraft.getInstance().player;
		if (p == null) return;
		tfx = wx - p.getX();
		tfy = wy - p.getY();
		tfz = wz - p.getZ();
		targetDist = Mth.clamp(0.9f + radius * 3f, 1.1f, 2.6f);
		zoom = 1f;
		// a part off to one side (tail, wings, a shoulder): swing round so the camera looks at it from
		// that side instead of through your body; parts on top (hat, halo) keep the current angle
		double ox = tfx, oz = tfz, len = Math.sqrt(ox * ox + oz * oz);
		targetYaw = len > 0.15 ? (float) Math.toDegrees(Math.atan2(ox, -oz)) : Float.NaN;
	}

	/** Called every frame by the screen: eases focus and distance toward their targets. */
	public static void update() {
		long now = System.nanoTime();
		float dt = Math.min((now - lastNanos) / 1e9f, 0.1f);
		lastNanos = now;
		double k = 1 - Math.exp(-dt * 7.0);
		fx += (tfx - fx) * k;
		fy += (tfy - fy) * k;
		fz += (tfz - fz) * k;
		dist += (targetDist * zoom - dist) * (float) k;
		if (!Float.isNaN(targetYaw)) {
			float delta = Mth.wrapDegrees(targetYaw - (baseYaw + userYaw));
			userYaw += delta * (float) k;
			if (Math.abs(delta) < 0.3f) targetYaw = Float.NaN;
		}
	}

	// ---- read by CameraMixin

	public static float yaw() {
		return baseYaw + userYaw;
	}

	public static float pitch() {
		return userPitch;
	}

	public static float distance() {
		return dist;
	}

	public static double focusX() { return fx; }
	public static double focusY() { return fy; }
	public static double focusZ() { return fz; }
}
