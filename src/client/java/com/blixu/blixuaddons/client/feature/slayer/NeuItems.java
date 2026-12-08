package com.blixu.blixuaddons.client.feature.slayer;

import com.blixu.blixuaddons.BlixuAddons;
import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SkyBlock item looks from the NEU repo (NotEnoughUpdates-REPO items/ID.json): the base item, the skull
 * texture for head items and the enchant glint. Read from the local copy (NeuRepo) when there is one,
 * else fetched once per id in the background. Every slayer rare drop is preloaded at launch, skins
 * included, so the drop animation shows the real model from its first frame; the ItemStack is built on
 * the render thread from the cached data.
 */
public final class NeuItems {
	private NeuItems() {}

	private static final String REPO = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/";
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final Pattern TEXTURE = Pattern.compile("Value:\\\\?\"([A-Za-z0-9+/=]+)\\\\?\"");
	private static final Pattern SKULL_ID = Pattern.compile("SkullOwner:\\{Id:\\\\?\"([0-9a-fA-F-]{36})\\\\?\"");

	private record Look(String itemId, @Nullable String texture, @Nullable String skullId, boolean glint) {}

	private static final Map<String, Look> LOOKS = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> PENDING = new ConcurrentHashMap<>();
	private static final Map<String, ItemStack> STACKS = new ConcurrentHashMap<>();

	/** The item as it looks in SkyBlock, or null while it's still being fetched (or the repo doesn't have it). */
	public static @Nullable ItemStack stack(String skyblockId) {
		String id = repoId(skyblockId);
		ItemStack cached = STACKS.get(id);
		if (cached != null) return cached;
		Look look = LOOKS.get(id);
		if (look == null) {
			fetch(id);
			return null;
		}
		ItemStack s = build(look);
		STACKS.put(id, s);
		return s;
	}

	/** NEU names runes / enchanted books like ENDERSNAKE_RUNE;1 → ENDERSNAKE_RUNE-1. */
	private static String repoId(String id) {
		return id.replace(';', '-').replace(':', '-');
	}

	/** Ids to keep loaded (every slayer rare drop), and when their skins were last touched. */
	private static final java.util.Set<String> PRELOAD = ConcurrentHashMap.newKeySet();
	private static long lastWarm, lastTry;

	/** At launch: use the local repo (downloading/updating it in the background), then load every drop's look. */
	public static void preloadAtLaunch(java.util.Collection<String> skyblockIds) {
		for (String id : skyblockIds) PRELOAD.add(repoId(id));
		NeuRepo.updateAsync(() -> {
			for (String id : PRELOAD) {
				PENDING.remove(id); // a network lookup that failed before the repo was ready may retry
				fetch(id);
			}
		});
	}

	/**
	 * Client tick: builds the preloaded stacks and asks the skin cache for their head skins, so the
	 * textures are downloaded before anything drops. Re-touched every 4 minutes because the game's
	 * render cache forgets a skin 5 minutes after its last use.
	 */
	public static void warmTick(net.minecraft.client.Minecraft mc) {
		long now = System.currentTimeMillis();
		if (now - lastTry < 1000) return; // at most once a second (an id the repo lacks never completes)
		lastTry = now;
		if (now - lastWarm < 4 * 60_000 && STACKS.keySet().containsAll(PRELOAD)) return;
		boolean all = true;
		for (String id : PRELOAD) {
			ItemStack s = stack(id);
			if (s == null) { all = false; continue; }
			var profile = s.get(DataComponents.PROFILE);
			if (profile != null) mc.playerSkinRenderCache().lookup(profile);
		}
		if (all) lastWarm = now;
	}

	/** True when the stack can be drawn as it really looks: not a head, or a head whose skin is loaded. */
	public static boolean skinReady(ItemStack s) {
		var profile = s.get(DataComponents.PROFILE);
		if (profile == null) return true;
		var f = net.minecraft.client.Minecraft.getInstance().playerSkinRenderCache().lookup(profile);
		return f.isDone() && !f.isCompletedExceptionally() && f.getNow(java.util.Optional.empty()).isPresent();
	}

	private static void fetch(String id) {
		if (PENDING.putIfAbsent(id, true) != null) return;
		Thread t = new Thread(() -> {
			try {
				String body = NeuRepo.read(id);
				if (body == null) {
					HttpRequest req = HttpRequest.newBuilder(URI.create(REPO + id + ".json")).timeout(Duration.ofSeconds(15))
						.header("User-Agent", "blixuAddons").GET().build();
					HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
					if (res.statusCode() != 200) {
						if (!NeuRepo.ready()) PENDING.remove(id); // try the local copy once it's there
						return;
					}
					body = res.body();
				}
				JsonObject o = JsonParser.parseString(body).getAsJsonObject();
				String nbt = o.has("nbttag") ? o.get("nbttag").getAsString() : "";
				Matcher tex = TEXTURE.matcher(nbt), uid = SKULL_ID.matcher(nbt);
				LOOKS.put(id, new Look(o.has("itemid") ? o.get("itemid").getAsString() : "minecraft:paper",
					tex.find() ? tex.group(1) : null, uid.find() ? uid.group(1) : null, nbt.contains("ench:")));
			} catch (Exception e) {
				BlixuAddons.LOGGER.warn("NEU repo lookup for {} failed: {}", id, e.toString());
				if (!NeuRepo.ready()) PENDING.remove(id);
			}
		}, "blixuaddons-neu");
		t.setDaemon(true);
		t.start();
	}

	private static ItemStack build(Look look) {
		Item item;
		if (look.itemId.equals("minecraft:skull") || look.texture != null) item = Items.PLAYER_HEAD;
		else {
			Identifier key = Identifier.tryParse(look.itemId);
			item = key == null ? Items.PAPER : BuiltInRegistries.ITEM.getOptional(key).orElse(Items.PAPER);
		}
		ItemStack s = new ItemStack(item);
		if (item == Items.PLAYER_HEAD && look.texture != null) {
			UUID uuid = look.skullId != null ? UUID.fromString(look.skullId) : UUID.nameUUIDFromBytes(look.texture.getBytes());
			PropertyMap props = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", look.texture)));
			s.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(uuid, "blixu", props)));
		}
		if (look.glint) s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return s;
	}
}
