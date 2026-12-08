package com.blixu.blixuaddons.client.feature.slayer;

import com.blixu.blixuaddons.BlixuAddons;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Comparator;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A local copy of the NEU item repo (NotEnoughUpdates-REPO items/*.json), so item looks are known
 * before anything drops. Other SkyBlock mods usually keep one already (NotEnoughUpdates, Skyblocker,
 * Firmament); the freshest of those is used as it is, read-only, so we don't download a second copy
 * into the game folder. Only when none exists do we download our own into config/blixuaddons/neurepo
 * (in the background at launch, and again only when the repo's latest commit changes).
 */
public final class NeuRepo {
	private NeuRepo() {}

	private static final String OWNER_REPO = "NotEnoughUpdates/NotEnoughUpdates-REPO";
	/** Item file names are SkyBlock ids: letters, digits, _ - ; . (never a path). */
	private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9_;.\\-]{1,96}\\.json");
	private static final long MAX_ZIP = 400L * 1024 * 1024;

	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	private static volatile boolean ready;
	/** The items folder in use: another mod's copy, or ours. */
	private static volatile Path itemsDir;

	/** Item folders other mods keep, relative to the game folder. */
	private static final String[] OTHER_MODS = {
		"config/notenoughupdates/repo/items",   // NotEnoughUpdates
		"config/skyblocker/item-repo/items",    // Skyblocker
		".firmament/repo-extracted/items",      // Firmament
	};

	/** The most recently updated item folder another mod already has (with real content), or null. */
	private static @Nullable Path otherModsCopy() {
		Path game = FabricLoader.getInstance().getGameDir();
		Path best = null;
		long bestTime = Long.MIN_VALUE;
		for (String rel : OTHER_MODS) {
			Path p = game.resolve(rel);
			if (!Files.isRegularFile(p.resolve("JUDGEMENT_CORE.json"))) continue; // a real, filled repo
			try {
				long t = Files.getLastModifiedTime(p).toMillis();
				if (t > bestTime) { best = p; bestTime = t; }
			} catch (IOException ignored) {
			}
		}
		return best;
	}

	public static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("blixuaddons").resolve("neurepo");
	}

	private static Path ownItems() {
		return dir().resolve("items");
	}

	private static Path items() {
		Path p = itemsDir;
		return p != null ? p : ownItems();
	}

	/** True once a local copy exists (it may still be updating in the background). */
	public static boolean ready() {
		return ready;
	}

	/** The item's JSON from the local copy, or null if there is none (yet). */
	public static @Nullable String read(String repoId) {
		if (!ready) return null;
		for (String name : new String[] {repoId, repoId.replace('-', ';')}) {
			if (!SAFE_NAME.matcher(name + ".json").matches()) continue;
			Path p = items().resolve(name + ".json");
			try {
				if (Files.isRegularFile(p)) return Files.readString(p, StandardCharsets.UTF_8);
			} catch (IOException ignored) {
			}
		}
		return null;
	}

	private static volatile java.util.Map<String, String> nameIndex = java.util.Map.of();
	private static volatile boolean indexing;

	/**
	 * SkyBlock id for a display name ("Enchanted Ender Pearl" -> ENCHANTED_ENDER_PEARL), from every item's
	 * "displayname" in the local repo; null until the index is built (in the background, once) or unknown.
	 */
	public static @Nullable String idForName(String name) {
		if (!ready) return null;
		if (nameIndex.isEmpty() && !indexing) {
			indexing = true;
			Thread t = new Thread(NeuRepo::buildNameIndex, "blixuaddons-neu-names");
			t.setDaemon(true);
			t.start();
		}
		return nameIndex.get(normalize(name));
	}

	private static String normalize(String name) {
		return name.replaceAll("§.", "").trim().toLowerCase(java.util.Locale.ROOT);
	}

	private static void buildNameIndex() {
		java.util.Map<String, String> m = new java.util.HashMap<>();
		try (Stream<Path> s = Files.list(items())) {
			for (Path p : s.toList()) {
				String file = p.getFileName().toString();
				if (!file.endsWith(".json")) continue;
				String id = file.substring(0, file.length() - 5);
				try {
					var o = com.google.gson.JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
					if (o.has("displayname")) m.putIfAbsent(normalize(o.get("displayname").getAsString()), id);
				} catch (IOException | RuntimeException ignored) {
				}
			}
		} catch (IOException e) {
			BlixuAddons.LOGGER.warn("NEU name index failed: {}", e.toString());
		}
		nameIndex = m;
	}

	/** Starts the background check/download; calls {@code then} (off-thread) once a local copy is usable. */
	public static void updateAsync(Runnable then) {
		Thread t = new Thread(() -> {
			try {
				Path other = otherModsCopy();
				if (other != null) {
					// another mod keeps the repo up to date; just read theirs
					itemsDir = other;
					ready = true;
					BlixuAddons.LOGGER.info("NEU repo: using the copy at {}", FabricLoader.getInstance().getGameDir().relativize(other));
					then.run();
					return;
				}
				itemsDir = ownItems();
				boolean have = hasItems();
				if (have) ready = true;
				String latest = latestCommit();
				Path marker = dir().resolve("commit.txt");
				String current = Files.isRegularFile(marker) ? Files.readString(marker).trim() : "";
				if (have && (latest == null || latest.equals(current))) {
					then.run();
					return;
				}
				if (latest == null) {
					BlixuAddons.LOGGER.warn("NEU repo: couldn't reach GitHub and no local copy yet; item looks will load on demand");
					return;
				}
				download(latest);
				Files.writeString(marker, latest);
				ready = true;
				BlixuAddons.LOGGER.info("NEU repo: updated to {}", latest.substring(0, Math.min(8, latest.length())));
				then.run();
			} catch (Exception e) {
				BlixuAddons.LOGGER.warn("NEU repo update failed: {}", e.toString());
				if (ready) then.run();
			}
		}, "blixuaddons-neurepo");
		t.setDaemon(true);
		t.start();
	}

	private static boolean hasItems() {
		try (Stream<Path> s = Files.list(ownItems())) {
			return s.findAny().isPresent();
		} catch (IOException e) {
			return false;
		}
	}

	private static @Nullable String latestCommit() {
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + OWNER_REPO + "/commits/master"))
				.timeout(Duration.ofSeconds(15)).header("Accept", "application/vnd.github.sha").header("User-Agent", "blixuAddons").GET().build();
			HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
			String sha = res.body().trim();
			return res.statusCode() == 200 && sha.matches("[0-9a-f]{40}") ? sha : null;
		} catch (Exception e) {
			return null;
		}
	}

	/** Downloads the repo zip at that commit and swaps in its items/ folder (only plain item files). */
	private static void download(String sha) throws IOException, InterruptedException {
		Files.createDirectories(dir());
		Path tmp = dir().resolve("items.tmp");
		deleteTree(tmp);
		Files.createDirectories(tmp);
		HttpRequest req = HttpRequest.newBuilder(URI.create("https://github.com/" + OWNER_REPO + "/archive/" + sha + ".zip"))
			.timeout(Duration.ofMinutes(5)).header("User-Agent", "blixuAddons").GET().build();
		HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
		if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
		int files = 0;
		long total = 0;
		try (ZipInputStream zip = new ZipInputStream(res.body())) {
			ZipEntry e;
			while ((e = zip.getNextEntry()) != null) {
				// entries look like "NotEnoughUpdates-REPO-<sha>/items/ID.json"
				String n = e.getName();
				int slash = n.indexOf('/');
				if (e.isDirectory() || slash < 0) continue;
				String rest = n.substring(slash + 1);
				if (!rest.startsWith("items/")) continue;
				String file = rest.substring("items/".length());
				if (!SAFE_NAME.matcher(file).matches()) continue; // never a path: no zip-slip
				byte[] data = zip.readNBytes(2 * 1024 * 1024);
				total += data.length;
				if (total > MAX_ZIP) throw new IOException("repo larger than expected");
				Files.write(tmp.resolve(file), data);
				files++;
			}
		}
		if (files < 100) throw new IOException("only " + files + " item files in the download");
		Path live = ownItems();
		Path old = dir().resolve("items.old");
		deleteTree(old);
		if (Files.exists(live)) Files.move(live, old, StandardCopyOption.ATOMIC_MOVE);
		Files.move(tmp, live, StandardCopyOption.ATOMIC_MOVE);
		deleteTree(old);
	}

	private static void deleteTree(Path p) throws IOException {
		if (!Files.exists(p)) return;
		try (Stream<Path> s = Files.walk(p)) {
			for (Path q : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(q);
		}
	}
}
