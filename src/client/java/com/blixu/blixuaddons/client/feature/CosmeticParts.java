package com.blixu.blixuaddons.client.feature;

import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.ModuleManager;
import com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics;
import com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics;
import com.blixu.blixuaddons.client.module.impl.cosmetic.PlayerTrails;
import com.blixu.blixuaddons.client.module.impl.player.SelfAura;
import com.blixu.blixuaddons.client.module.setting.Setting;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The Player Customizer's clickable parts. {@link Def} says what a part is (its module, the settings its
 * callout card shows, how to put it on and take it off); while the customizer is open the cosmetics
 * report where each drawn part is this frame ({@link #report}), so the screen can hit-test clicks and
 * aim the camera at it. Positions are world coordinates; render thread only.
 */
public final class CosmeticParts {
	private CosmeticParts() {}

	public record Def(String id, String label, Class<? extends Module> module, String @Nullable [] settings,
					  Predicate<Module> equipped, Consumer<Module> equip, Consumer<Module> unequip) {
		public Module mod() {
			return ModuleManager.get(module);
		}

		/** The settings shown on this part's card, in the module's own order (null list = all of them). */
		public List<Setting<?>> settingList() {
			List<Setting<?>> out = new ArrayList<>();
			for (Setting<?> s : mod().settings()) {
				if (settings == null) { out.add(s); continue; }
				for (String id : settings) if (id.equals(s.id())) { out.add(s); break; }
			}
			return out;
		}

		public boolean isEquipped() {
			Module m = mod();
			return m.isEnabled() && equipped.test(m);
		}
	}

	/** A part as drawn this frame: where it is (world), how big, and the point the camera should look at. */
	public record Part(Def def, String label, double x, double y, double z, float radius, double fx, double fy, double fz) {}

	private static Cosmetics co(Module m) { return (Cosmetics) m; }

	private static Def flag(String id, String label, String flag, String... settings) {
		return new Def(id, label, Cosmetics.class, settings,
			m -> settingBool(m, flag), m -> { m.setEnabled(true); setBool(m, flag, true); }, m -> setBool(m, flag, false));
	}

	public static final List<Def> DEFS = List.of(
		new Def("hat", "Hat", Cosmetics.class,
			new String[] {"hat", "hat_scale", "hat_offset", "hat_tilt", "primary", "secondary", "material", "opacity", "glow", "emissive"},
			m -> co(m).hat.get() != Cosmetics.Hat.NONE,
			m -> { m.setEnabled(true); if (co(m).hat.get() == Cosmetics.Hat.NONE) co(m).hat.set(Cosmetics.Hat.CLASSIC); },
			m -> co(m).hat.set(Cosmetics.Hat.NONE)),
		flag("ears", "Cat Ears", "cat_ears", "cat_color", "cat_fur", "cat_inner", "fur_amount", "fur_density", "fur_length", "ear_size", "ear_offset", "idle", "opacity"),
		flag("tail", "Cat Tail", "cat_tail", "cat_color", "cat_fur", "fur_amount", "fur_density", "fur_length", "tail_length", "tail_width", "tail_wiggle", "tail_wiggle_speed", "opacity"),
		new Def("wings", "Wings", Cosmetics.class,
			new String[] {"wings", "wing_scale", "wing_offset_y", "wing_offset_z", "wing_spread", "flap", "primary", "secondary", "accent", "material", "opacity", "anim_speed"},
			m -> co(m).wings.get() != Cosmetics.Wings.NONE,
			m -> { m.setEnabled(true); if (co(m).wings.get() == Cosmetics.Wings.NONE) co(m).wings.set(Cosmetics.Wings.values()[1]); },
			m -> co(m).wings.set(Cosmetics.Wings.NONE)),
		flag("halo", "Halo", "halo", "halo_offset", "accessory_scale", "accent", "glow", "opacity", "anim_speed", "idle"),
		flag("crown", "Crown", "crown", "accessory_scale", "primary", "secondary", "accent", "crown_offset", "opacity"),
		flag("rings", "Floating Rings", "rings", "accessory_scale", "accent", "primary", "opacity", "anim_speed", "idle"),
		flag("shoulders", "Shoulder Crystals", "shoulders", "accessory_scale", "accent", "secondary", "material", "opacity", "anim_speed"),
		flag("back", "Back Ornament", "back", "accessory_scale", "accent", "primary", "glow", "material", "opacity", "anim_speed"),
		new Def("relics", "Floating Relics", FloatingRelics.class, null, m -> true, m -> m.setEnabled(true), m -> m.setEnabled(false)),
		new Def("trails", "Player Trail", PlayerTrails.class, null, m -> true, m -> m.setEnabled(true), m -> m.setEnabled(false)),
		new Def("aura", "Self Aura", SelfAura.class, null, m -> true, m -> m.setEnabled(true), m -> m.setEnabled(false))
	);

	public static @Nullable Def def(String id) {
		for (Def d : DEFS) if (d.id.equals(id)) return d;
		return null;
	}

	// ---- per-frame positions

	private static final List<Part> building = new ArrayList<>(), shown = new ArrayList<>();

	/** True while the customizer is open (cosmetics only report then, so normal play costs nothing). */
	public static boolean collecting() {
		return PlayerEditorCamera.active();
	}

	public static void report(String defId, String label, double x, double y, double z, float radius) {
		report(defId, label, x, y, z, radius, x, y, z);
	}

	/** {@code fx/fy/fz}: where the camera looks when this part is picked (e.g. a relic's orbit centre). */
	public static void report(String defId, String label, double x, double y, double z, float radius, double fx, double fy, double fz) {
		if (!collecting()) return;
		Def d = def(defId);
		if (d != null) building.add(new Part(d, label, x, y, z, radius, fx, fy, fz));
	}

	/** End of the world frame: the reports become this frame's parts; aura is your whole body. */
	public static void endFrame(double px, double py, double pz) {
		if (!collecting()) {
			building.clear();
			shown.clear();
			return;
		}
		Def aura = def("aura");
		if (aura != null && aura.isEquipped()) building.add(new Part(aura, aura.label, px, py + 1.0, pz, 0.55f, px, py + 1.0, pz));
		shown.clear();
		shown.addAll(building);
		building.clear();
	}

	public static List<Part> parts() {
		return shown;
	}

	private static boolean settingBool(Module m, String id) {
		for (Setting<?> s : m.settings()) if (s.id().equals(id) && s.get() instanceof Boolean b) return b;
		return false;
	}

	@SuppressWarnings("unchecked")
	private static void setBool(Module m, String id, boolean v) {
		for (Setting<?> s : m.settings()) if (s.id().equals(id) && s.get() instanceof Boolean) ((Setting<Boolean>) s).set(v);
	}
}
