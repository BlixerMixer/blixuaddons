package com.blixu.blixuaddons.client.feature.slayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.Entity;

/**
 * Extra evidence for which Voidgloom is yours: where sounds and particles happened (a boss spawns with
 * an effect burst at its feet, right when your quest flips to "Slay the boss!"), and the tab list's
 * area line. Sounds and particles come from the packet hooks; both are kept in a small ring.
 */
public final class SlayerSignals {
	private SlayerSignals() {}

	private static final int N = 256;
	private static final double[] X = new double[N], Y = new double[N], Z = new double[N];
	private static final long[] AT = new long[N];
	private static int head;

	/** From ClientPacketListenerMixin (main thread): a sound or particle burst at a position. */
	public static void record(double x, double y, double z) {
		X[head] = x; Y[head] = y; Z[head] = z;
		AT[head] = System.currentTimeMillis();
		head = (head + 1) % N;
	}

	/** How many sound/particle events happened within 3 blocks of the entity between from and to (ms). */
	public static int near(Entity e, long from, long to) {
		int n = 0;
		for (int i = 0; i < N; i++) {
			if (AT[i] < from || AT[i] > to) continue;
			double dx = X[i] - e.getX(), dy = Y[i] - e.getY() - 1, dz = Z[i] - e.getZ();
			if (dx * dx + dy * dy + dz * dz < 9) n++;
		}
		return n;
	}

	public static void clear() {
		java.util.Arrays.fill(AT, 0);
	}

	private static long tabTick = -1;
	private static String tab = "";

	/** All tab list entries joined with newlines, colour codes stripped. Cached per game tick. */
	public static String tabText() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.getConnection() == null) return "";
		long t = mc.level.getGameTime();
		if (t == tabTick) return tab;
		tabTick = t;
		StringBuilder out = new StringBuilder();
		for (PlayerInfo p : mc.getConnection().getListedOnlinePlayers()) {
			var name = p.getTabListDisplayName();
			if (name != null) out.append(Sidebar.strip(name.getString())).append('\n');
		}
		return tab = out.toString();
	}

	/**
	 * False only when the tab list clearly says you're somewhere other than The End (SkyBlock shows an
	 * "Area: ..." line). If the tab has no area line we can't tell, so it doesn't block tracking.
	 */
	public static boolean mayBeInEnd() {
		String area = area();
		return area == null || area.contains("End");
	}

	/** The island from the tab list ("Area: The Park" -> "The Park"), or null when the tab doesn't show it. */
	public static @org.jspecify.annotations.Nullable String area() {
		return areaOf(tabText());
	}

	static @org.jspecify.annotations.Nullable String areaOf(String tab) {
		int i = tab.indexOf("Area:");
		if (i < 0) return null;
		int nl = tab.indexOf('\n', i);
		return tab.substring(i + 5, nl < 0 ? tab.length() : nl).trim();
	}
}
