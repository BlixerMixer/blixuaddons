package com.blixu.blixuaddons.client.feature.slayer;

import com.blixu.blixuaddons.client.feature.NameCache;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sven Packmaster Tier V ("Packmaster Soul"): which wolf is your boss right now. The boss fights with four
 * Alpha Chiefs (Warrior, Ranger, Howling, Explosive wolves); from 66% health it turns invisible and possesses
 * one of them. Two clues give the possessed Chief away: the boss's name tag keeps floating above it, and
 * pairs of soul particles rise from it. Each Chief collects evidence from those clues; the evidence fades
 * fast, and the pick only changes when another Chief clearly leads (no flicker between wolves). A Chief
 * that was killed (stunned, 1 health) can't be possessed.
 */
public final class SvenTracker {
	private SvenTracker() {}

	static final Pattern CHIEF = Pattern.compile("(Warrior|Ranger|Howling|Explosive) Wolf");
	// the Tier V boss tag reads "Packmaster Soul" (older tiers "Sven Packmaster")
	private static final Pattern BOSS = Pattern.compile("Sven Packmaster|Packmaster Soul");
	private static final Pattern OWNER = Pattern.compile("spawned by:?\\s*(\\w{1,16})|(\\w{1,16})'s?\\s+slayer boss");
	private static final double NEAR_TAG_SQR = 1.5 * 1.5, NEAR_SOUL_SQR = 2.0 * 2.0;
	private static final double TAG_EVIDENCE = 1.5, SOUL_EVIDENCE = 4, MIN_EVIDENCE = 3, SWITCH_MARGIN = 2, FADE = 0.85;

	/** Your boss wolf, its name tag stand, and the wolf to hit right now (the boss, or the possessed Chief). */
	public static int bossId = -1, bossTagId = -1, targetId = -1;
	public static boolean possessing;
	/** Your Chiefs: wolf id -> type ("Warrior", ...). */
	public static final Map<Integer, String> chiefs = new HashMap<>();
	/** Name tag stands above each of your Chiefs (hidden with it). */
	public static final Map<Integer, List<Integer>> chiefTags = new HashMap<>();
	/** Wolves (and their name tags) that belong to other players' Sven fights this tick. */
	public static final Set<Integer> others = new HashSet<>();
	private static final Map<Integer, Double> evidence = new HashMap<>();

	public static boolean active() {
		return bossId >= 0;
	}

	public static @Nullable String targetType() {
		return chiefs.get(targetId);
	}

	public static void reset() {
		bossId = bossTagId = targetId = -1;
		possessing = false;
		chiefs.clear();
		chiefTags.clear();
		others.clear();
		evidence.clear();
	}

	private static boolean isTagOf(Entity body, Entity s) {
		double dx = s.getX() - body.getX(), dz = s.getZ() - body.getZ(), dy = s.getY() - body.getY();
		return dx * dx + dz * dz < 0.9 * 0.9 && dy > 0.2 && dy < 4;
	}

	/** The name tag lines above a wolf (stripped of colour codes). */
	private static List<ArmorStand> tagsOf(Wolf w, List<ArmorStand> stands) {
		List<ArmorStand> out = new ArrayList<>();
		for (ArmorStand s : stands) if (isTagOf(w, s) && !NameCache.custom(s).isEmpty()) out.add(s);
		return out;
	}

	/** 1 = the tag names you as spawner, -1 = it names someone else, 0 = no owner line. */
	static int owner(List<String> lines, String meLower) {
		int result = 0;
		for (String l : lines) {
			String low = l.toLowerCase(Locale.ROOT);
			Matcher m = OWNER.matcher(low);
			if (!m.find()) continue;
			String who = m.group(1) != null ? m.group(1) : m.group(2);
			if (who.equals(meLower)) return 1;
			result = -1;
		}
		return result;
	}

	public static void tick(Minecraft mc) {
		// any Sven quest stage (Tier V shows "x/4 Kills" before the boss, "Slay the boss!" after)
		if (mc.level == null || mc.player == null || !Sidebar.contains("Sven Packmaster")) {
			if (bossId >= 0 || !others.isEmpty()) reset();
			return;
		}
		String me = mc.player.getName().getString().toLowerCase(Locale.ROOT);
		List<ArmorStand> stands = new ArrayList<>();
		List<Wolf> wolves = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.distanceToSqr(mc.player) > 48 * 48) continue;
			if (e instanceof ArmorStand s) stands.add(s);
			else if (e instanceof Wolf w) wolves.add(w);
		}

		// read every wolf's name tags once; anything tagged "<someone else>'s SLAYER BOSS" is another player's
		others.clear();
		Map<Wolf, List<ArmorStand>> tagsByWolf = new HashMap<>();
		Map<Wolf, String> typeOf = new HashMap<>();
		Map<Wolf, Integer> ownerOf = new HashMap<>();
		Map<Wolf, ArmorStand> bossTagOf = new HashMap<>();
		for (Wolf w : wolves) {
			List<ArmorStand> tags = tagsOf(w, stands);
			if (tags.isEmpty()) continue;
			List<String> lines = new ArrayList<>();
			for (ArmorStand s : tags) {
				String l = NameCache.custom(s);
				lines.add(l);
				Matcher m = CHIEF.matcher(l);
				if (m.find()) typeOf.put(w, m.group(1));
				else if (BOSS.matcher(l).find()) bossTagOf.put(w, s);
			}
			int own = owner(lines, me);
			if (own < 0) {
				others.add(w.getId());
				for (ArmorStand s : tags) others.add(s.getId());
				continue;
			}
			tagsByWolf.put(w, tags);
			ownerOf.put(w, own);
		}

		// find (or keep) your boss: a boss tag that names you, else the nearest unclaimed one
		Entity boss = bossId >= 0 ? mc.level.getEntity(bossId) : null;
		if (boss == null || !boss.isAlive()) {
			bossId = bossTagId = -1;
			Wolf best = null;
			double bestScore = -1e9;
			for (var e : bossTagOf.entrySet()) {
				Wolf w = e.getKey();
				if (!ownerOf.containsKey(w) || typeOf.containsKey(w)) continue; // not yours, or a Chief under the floating boss tag
				double score = ownerOf.get(w) * 10000 - Math.sqrt(w.distanceToSqr(mc.player));
				if (score > bestScore) { bestScore = score; best = w; }
			}
			if (best == null) {
				chiefs.clear();
				chiefTags.clear();
				return;
			}
			bossId = best.getId();
			bossTagId = bossTagOf.get(best).getId();
			boss = best;
		}

		// your Chiefs: tagged with your name, or near your boss when the tag doesn't say
		chiefs.clear();
		chiefTags.clear();
		for (var e : tagsByWolf.entrySet()) {
			Wolf w = e.getKey();
			String type = typeOf.get(w);
			if (w.getId() == bossId || type == null) continue;
			int own = ownerOf.get(w);
			if (own > 0 || w.distanceToSqr(boss) < 25 * 25) {
				chiefs.put(w.getId(), type);
				List<Integer> ids = new ArrayList<>();
				for (ArmorStand s : e.getValue()) if (s.getId() != bossTagId) ids.add(s.getId());
				chiefTags.put(w.getId(), ids);
			}
		}

		// possession: the boss body vanishes; the Chief under its name tag is the one
		boolean hidden = boss.isInvisible();
		if (hidden != possessing) {
			possessing = hidden;
			evidence.clear();
			targetId = -1;
		}
		evidence.replaceAll((id, v) -> v * FADE);
		if (!possessing) {
			targetId = bossId;
			return;
		}
		Entity tag = bossTagId >= 0 ? mc.level.getEntity(bossTagId) : null;
		Entity anchor = tag != null ? tag : boss;
		Wolf nearest = null;
		double best = NEAR_TAG_SQR;
		for (int id : chiefs.keySet()) {
			if (!(mc.level.getEntity(id) instanceof Wolf w) || stunned(w)) continue;
			double dx = w.getX() - anchor.getX(), dz = w.getZ() - anchor.getZ(), d = dx * dx + dz * dz;
			if (d <= best) { best = d; nearest = w; }
		}
		if (nearest != null) evidence.merge(nearest.getId(), TAG_EVIDENCE, Double::sum);
		targetId = pick(targetId, evidence);
	}

	/** Keeps {@code current} unless another id clearly leads (and has enough evidence at all). */
	static int pick(int current, Map<Integer, Double> ev) {
		int lead = -1;
		double leadV = 0;
		for (var e : ev.entrySet()) if (e.getValue() > leadV) { lead = e.getKey(); leadV = e.getValue(); }
		double cur = current >= 0 ? ev.getOrDefault(current, 0.0) : 0;
		if (current >= 0 && cur >= MIN_EVIDENCE * 0.5 && (lead == current || leadV < cur + SWITCH_MARGIN)) return current;
		return leadV >= MIN_EVIDENCE ? lead : current >= 0 && cur > 0.3 ? current : -1;
	}

	/** A killed Chief stays down at 1 health for a while and can't be possessed. */
	private static boolean stunned(Wolf w) {
		return w.getHealth() <= 1.0f;
	}

	/** From the packet hook: soul particles in pairs rise from the possessed Chief. */
	public static void onParticle(ClientboundLevelParticlesPacket p) {
		if (!possessing || p.getParticle().getType() != ParticleTypes.SOUL || p.getCount() != 2) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		Wolf nearest = null;
		double best = NEAR_SOUL_SQR;
		for (int id : chiefs.keySet()) {
			if (!(mc.level.getEntity(id) instanceof Wolf w) || stunned(w)) continue;
			double dx = w.getX() - p.getX(), dy = w.getY() + 0.5 - p.getY(), dz = w.getZ() - p.getZ(), d = dx * dx + dy * dy + dz * dz;
			if (d <= best) { best = d; nearest = w; }
		}
		if (nearest != null) evidence.merge(nearest.getId(), SOUL_EVIDENCE, Double::sum);
	}

	public static void selfCheck() {
		if (!"The Park".equals(SlayerSignals.areaOf("Profile: Mango\nArea: The Park\nServer: mini12")) || SlayerSignals.areaOf("Players (12)") != null)
			throw new IllegalStateException("Area line");
		if (owner(List.of("Sven Packmaster 12M", "Spawned by: Blixer"), "blixer") != 1 || owner(List.of("Steve's SLAYER BOSS"), "blixer") != -1
			|| owner(List.of("Warrior Wolf"), "blixer") != 0) throw new IllegalStateException("Sven owner");
		Map<Integer, Double> ev = new HashMap<>(Map.of(1, 4.0, 2, 5.0));
		if (pick(1, ev) != 1) throw new IllegalStateException("Sven keeps its pick within the margin");
		ev.put(2, 7.0);
		if (pick(1, ev) != 2) throw new IllegalStateException("Sven switches when another clearly leads");
		if (pick(-1, new HashMap<>(Map.of(3, 1.0))) != -1) throw new IllegalStateException("Sven needs enough evidence");
		if (!CHIEF.matcher("[Lv400] Explosive Wolf 2M").find()) throw new IllegalStateException("Sven chief name");
	}
}
