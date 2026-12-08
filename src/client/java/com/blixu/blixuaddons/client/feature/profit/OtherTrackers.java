package com.blixu.blixuaddons.client.feature.profit;

import com.blixu.blixuaddons.BlixuAddons;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * Other mods' profit trackers for the same things ours tracks, so they can be switched off from our menu.
 * Only SkyHanni has them (Slayer Profit Tracker, Diana Profit Tracker); Skyblocker's trackers are mining /
 * dungeon only. Done live through SkyHanni's config object (by reflection: it's an optional mod), then its
 * features file is saved the way SkyHanni saves it.
 */
public final class OtherTrackers {
	private OtherTrackers() {}

	private static final String[][] SKYHANNI = {
		{"Slayer", "getSlayer", "getItemProfitTracker"},
		{"Diana", "getEvent", "getDiana", "getDianaProfitTracker"},
	};

	/** "SkyHanni: Slayer on, Diana off", or why it can't tell. */
	public static String state() {
		if (!FabricLoader.getInstance().isModLoaded("skyhanni")) return "SkyHanni not installed";
		StringBuilder sb = new StringBuilder();
		for (String[] path : SKYHANNI) {
			Object cfg = skyHanni(path);
			Boolean on = cfg == null ? null : (Boolean) call(cfg, "getEnabled");
			if (on == null) return "SkyHanni version not supported";
			sb.append(sb.isEmpty() ? "SkyHanni: " : ", ").append(path[0]).append(on ? " on" : " off");
		}
		return sb.toString();
	}

	/** Switches SkyHanni's slayer and Diana profit trackers off and saves its config; returns a status line. */
	public static String disable() {
		if (!FabricLoader.getInstance().isModLoaded("skyhanni")) return "SkyHanni not installed";
		int changed = 0;
		for (String[] path : SKYHANNI) {
			Object cfg = skyHanni(path);
			if (cfg == null) return "SkyHanni version not supported";
			if (Boolean.TRUE.equals(call(cfg, "getEnabled"))) {
				try {
					cfg.getClass().getMethod("setEnabled", boolean.class).invoke(cfg, false);
					changed++;
				} catch (ReflectiveOperationException e) {
					return "SkyHanni version not supported";
				}
			}
		}
		if (changed > 0) save();
		return changed > 0 ? "Turned off " + changed + " SkyHanni tracker" + (changed > 1 ? "s" : "") : "SkyHanni's are already off";
	}

	private static @Nullable Object skyHanni(String[] path) {
		try {
			Object o = Class.forName("at.hannibal2.skyhanni.SkyHanniMod").getField("feature").get(null);
			for (int i = 1; i < path.length && o != null; i++) o = call(o, path[i]);
			return o;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			return null;
		}
	}

	private static void save() {
		try {
			Object manager = Class.forName("at.hannibal2.skyhanni.SkyHanniMod").getField("configManager").get(null);
			Class<?> type = Class.forName("at.hannibal2.skyhanni.config.ConfigFileType");
			@SuppressWarnings({"unchecked", "rawtypes"})
			Object features = Enum.valueOf((Class) type, "FEATURES");
			manager.getClass().getMethod("saveConfig", type, String.class).invoke(manager, features, "blixuAddons turned off profit trackers");
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			// SkyHanni saves its config on its own (and on exit) anyway
			BlixuAddons.LOGGER.info("SkyHanni config save not available: {}", e.toString());
		}
	}

	private static @Nullable Object call(Object o, String method) {
		try {
			return o.getClass().getMethod(method).invoke(o);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}
}
