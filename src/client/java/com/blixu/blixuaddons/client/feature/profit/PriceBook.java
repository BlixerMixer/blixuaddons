package com.blixu.blixuaddons.client.feature.profit;

import com.blixu.blixuaddons.BlixuAddons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Whole-market price lists for the profit tracker, each one request for every item, refreshed in the
 * background every few minutes (never on the render thread, nothing about the player is sent):
 * Lowest BIN from SkyCofl's NEU-format list (tricked.dev mirror as fallback), and the Hypixel bazaar
 * (instasell = top buy order, sell order = top sell offer).
 */
public final class PriceBook {
	private PriceBook() {}

	/** Where prices come from: bazaar instasell or sell order (auction items always use Lowest BIN), or NPC sell price. */
	public enum BazaarMode { INSTASELL("Instasell"), SELL_ORDER("Sell order"), NPC("NPC sell price");
		public final String label;
		BazaarMode(String l) { label = l; }
	}

	private static final String[] LBIN = {"https://sky.coflnet.com/api/prices/neu", "https://lb.tricked.dev/lowestbins"};
	private static final String BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar";
	private static final String ITEMS = "https://api.hypixel.net/v2/resources/skyblock/items";
	private static final long REFRESH_MS = 5 * 60_000L;

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static volatile Map<String, Double> lbin = Map.of();
	private static volatile Map<String, double[]> bazaar = Map.of(); // id -> {instasell, sell order}
	private static volatile Map<String, Double> npc = Map.of();
	private static volatile long fetchedAt;
	private static volatile boolean fetching;

	/** Value of one of {@code id} (SkyBlock id), or null when neither market knows it. */
	public static @Nullable Double price(String id, BazaarMode mode) {
		refreshIfStale();
		if (mode == BazaarMode.NPC) return npc.get(id);
		double[] bz = bazaar.get(id);
		if (bz != null) return mode == BazaarMode.INSTASELL ? bz[0] : bz[1];
		Double ah = lbin.get(id);
		if (ah == null && id.indexOf(';') < 0) ah = lbin.get(id.replace('-', ';')); // pets/runes/books: ID;tier
		return ah;
	}

	public static boolean onBazaar(String id) {
		return bazaar.containsKey(id);
	}

	public static void refreshIfStale() {
		if (fetching || System.currentTimeMillis() - fetchedAt < REFRESH_MS) return;
		fetching = true;
		Thread t = new Thread(PriceBook::fetchAll, "blixuaddons-prices");
		t.setDaemon(true);
		t.start();
	}

	private static void fetchAll() {
		try {
			for (String url : LBIN) {
				JsonObject o = get(url);
				if (o == null || o.size() < 100) continue;
				Map<String, Double> m = new HashMap<>(o.size() * 2);
				for (var e : o.entrySet()) if (e.getValue().isJsonPrimitive()) m.put(e.getKey(), e.getValue().getAsDouble());
				lbin = m;
				break;
			}
			JsonObject bz = get(BAZAAR);
			if (bz != null && bz.has("products")) {
				Map<String, double[]> m = new HashMap<>();
				for (var e : bz.getAsJsonObject("products").entrySet()) {
					JsonObject q = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
					if (q == null) continue;
					// Hypixel's naming is inverted: sellPrice = what buy orders pay (instasell),
					// buyPrice = the cheapest sell offer (roughly what a sell order gets)
					m.put(e.getKey(), new double[] {num(q, "sellPrice"), num(q, "buyPrice")});
				}
				bazaar = m;
			}
			if (npc.isEmpty()) { // NPC prices hardly ever change: once per launch
				JsonObject items = get(ITEMS);
				if (items != null && items.has("items")) {
					Map<String, Double> m = new HashMap<>();
					for (JsonElement e : items.getAsJsonArray("items")) {
						JsonObject o = e.getAsJsonObject();
						if (o.has("id") && o.has("npc_sell_price")) m.put(o.get("id").getAsString(), o.get("npc_sell_price").getAsDouble());
					}
					npc = m;
				}
			}
		} catch (Exception e) {
			BlixuAddons.LOGGER.warn("Price lists failed: {}", e.toString());
		} finally {
			fetchedAt = System.currentTimeMillis();
			fetching = false;
		}
	}

	private static double num(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? 0 : e.getAsDouble();
	}

	private static @Nullable JsonObject get(String url) {
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(25)).header("User-Agent", "blixuAddons").GET().build();
			HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) return null;
			JsonElement el = JsonParser.parseString(res.body());
			return el.isJsonObject() ? el.getAsJsonObject() : null;
		} catch (Exception e) {
			return null;
		}
	}

	/** "1.2M", "84.9k", "950". */
	public static String coins(double v) {
		double a = Math.abs(v);
		String s = a >= 1e9 ? String.format(java.util.Locale.ROOT, "%.2fB", a / 1e9)
			: a >= 1e6 ? String.format(java.util.Locale.ROOT, "%.1fM", a / 1e6)
			: a >= 1e3 ? String.format(java.util.Locale.ROOT, "%.1fk", a / 1e3)
			: String.valueOf(Math.round(a));
		return v < 0 ? "-" + s : s;
	}
}
