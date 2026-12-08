package com.blixu.blixuaddons.client.feature;

import com.blixu.blixuaddons.client.feature.slayer.Sidebar;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/**
 * Entity names as plain text, cached per entity by the name Component itself: Hypixel's name tags
 * rarely change, but several modules read every nearby tag each tick. A new Component (a renamed
 * entity) is a cache miss, so a stale name can never come back. Render/client thread only.
 */
public final class NameCache {
	private NameCache() {}

	private record Entry(Component source, String plain, String lower) {}

	private static final Int2ObjectOpenHashMap<Entry> CUSTOM = new Int2ObjectOpenHashMap<>();
	private static final Int2ObjectOpenHashMap<Entry> NAME = new Int2ObjectOpenHashMap<>();

	private static Entry entry(Int2ObjectOpenHashMap<Entry> map, int id, Component c) {
		Entry e = map.get(id);
		if (e != null && e.source == c) return e;
		if (map.size() > 4096) map.clear(); // bounded: entity ids keep growing over a session
		String plain = Sidebar.strip(c.getString());
		e = new Entry(c, plain, plain.toLowerCase(java.util.Locale.ROOT));
		map.put(id, e);
		return e;
	}

	/** The custom name (name tag) without colour codes, or "" if it has none. */
	public static String custom(Entity e) {
		Component c = e.getCustomName();
		return c == null ? "" : entry(CUSTOM, e.getId(), c).plain;
	}

	public static String customLower(Entity e) {
		Component c = e.getCustomName();
		return c == null ? "" : entry(CUSTOM, e.getId(), c).lower;
	}

	/** The display name (custom name or the type's name), lower case, without colour codes. */
	public static String nameLower(Entity e) {
		return entry(NAME, e.getId(), e.getName()).lower;
	}

	public static void clear() {
		CUSTOM.clear();
		NAME.clear();
	}
}
