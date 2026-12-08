package com.blixu.blixuaddons.client.feature.profit;

import com.blixu.blixuaddons.BlixuAddons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Which items count as drops for each profit tracker, so only boss / event drops are counted and not
 * whatever else lands in your inventory (an Auction House pickup, a trade, logs). The lists are SkyHanni's
 * (SkyHanni-REPO, MIT): the current ones are downloaded once per launch in the background; until then (or
 * offline) the copies bundled in assets/blixuaddons/droplists are used.
 */
public final class DropLists {
	private DropLists() {}

	private static final String BASE = "https://raw.githubusercontent.com/hannibal002/SkyHanni-REPO/main/constants/";
	/** Boss name ("Sven Packmaster") -> item ids; "diana" -> Diana drops. */
	private static volatile Map<String, Set<String>> lists = Map.of();
	private static volatile boolean started;

	/** True if {@code id} is a known drop for that tracker key ("slayer:Sven Packmaster", "diana"); unknown trackers allow everything. */
	public static boolean allowed(String trackerKey, String id) {
		load();
		String list = trackerKey.equals("diana") ? "diana" : trackerKey.startsWith("slayer:") ? trackerKey.substring(7) : null;
		Set<String> items = list == null ? null : lists.get(list);
		return items == null || items.contains(id);
	}

	private static void load() {
		if (started) return;
		started = true;
		lists = parse(bundled("slayer.json"), bundled("diana.json"));
		Thread t = new Thread(() -> {
			String s = fetch(BASE + "SlayerProfitTrackerItems.json"), d = fetch(BASE + "DianaDrops.json");
			if (s != null || d != null) {
				Map<String, Set<String>> fresh = parse(s != null ? s : bundled("slayer.json"), d != null ? d : bundled("diana.json"));
				if (!fresh.isEmpty()) lists = fresh;
			}
		}, "blixuaddons-droplists");
		t.setDaemon(true);
		t.start();
	}

	static Map<String, Set<String>> parse(@Nullable String slayerJson, @Nullable String dianaJson) {
		Map<String, Set<String>> out = new HashMap<>();
		try {
			if (slayerJson != null) {
				JsonObject slayers = JsonParser.parseString(slayerJson).getAsJsonObject().getAsJsonObject("slayers");
				for (var e : slayers.entrySet()) {
					Set<String> ids = new HashSet<>();
					for (JsonElement id : e.getValue().getAsJsonArray()) ids.add(id.getAsString());
					out.put(e.getKey(), ids);
				}
			}
			if (dianaJson != null) {
				Set<String> ids = new HashSet<>();
				for (JsonElement id : JsonParser.parseString(dianaJson).getAsJsonObject().getAsJsonArray("diana_drops")) ids.add(id.getAsString());
				out.put("diana", ids);
			}
		} catch (RuntimeException e) {
			BlixuAddons.LOGGER.warn("Drop lists unreadable: {}", e.toString());
		}
		return out;
	}

	private static @Nullable String bundled(String name) {
		try (InputStream in = DropLists.class.getResourceAsStream("/assets/blixuaddons/droplists/" + name)) {
			return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			return null;
		}
	}

	private static @Nullable String fetch(String url) {
		try {
			HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
			HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.header("User-Agent", "blixuAddons").GET().build(), HttpResponse.BodyHandlers.ofString());
			return res.statusCode() == 200 ? res.body() : null;
		} catch (Exception e) {
			return null;
		}
	}

	public static void selfCheck() {
		Map<String, Set<String>> m = parse("{\"slayers\":{\"Sven Packmaster\":[\"WOLF_TOOTH\",\"HOUND;4\"]}}", "{\"diana_drops\":[\"GRIFFIN_FEATHER\"]}");
		if (!m.get("Sven Packmaster").contains("HOUND;4") || !m.get("diana").contains("GRIFFIN_FEATHER")) throw new IllegalStateException("Drop lists parse");
		Map<String, Set<String>> saved = lists;
		boolean was = started;
		lists = m;
		started = true;
		boolean ok = allowed("slayer:Sven Packmaster", "WOLF_TOOTH") && !allowed("slayer:Sven Packmaster", "HYPERION")
			&& allowed("diana", "GRIFFIN_FEATHER") && !allowed("diana", "ASPECT_OF_THE_END") && allowed("slayer:Unknown Boss", "ANYTHING");
		lists = saved;
		started = was;
		if (!ok) throw new IllegalStateException("Drop lists filter");
	}
}
