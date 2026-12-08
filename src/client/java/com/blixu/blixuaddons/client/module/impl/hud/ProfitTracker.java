package com.blixu.blixuaddons.client.module.impl.hud;

import com.blixu.blixuaddons.BlixuAddons;
import com.blixu.blixuaddons.client.feature.profit.PriceBook;
import com.blixu.blixuaddons.client.feature.slayer.NeuItems;
import com.blixu.blixuaddons.client.feature.slayer.NeuRepo;
import com.blixu.blixuaddons.client.feature.slayer.Sidebar;
import com.blixu.blixuaddons.client.hud.HudElement;
import com.blixu.blixuaddons.client.module.Category;
import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.setting.ActionSetting;
import com.blixu.blixuaddons.client.module.setting.BoolSetting;
import com.blixu.blixuaddons.client.module.setting.EnumSetting;
import com.blixu.blixuaddons.client.module.setting.NumberSetting;
import com.blixu.blixuaddons.client.render.Ui;
import com.blixu.blixuaddons.client.render.UiFont;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Profit tracker for money-making events (each slayer boss type, Diana): while the event is on, every
 * SkyBlock item that newly appears in your inventory, every item your sacks report ("[Sacks] +N items",
 * read from the message's hover list), and coins you dig up are counted and priced (Lowest BIN for the
 * auction house, instasell or sell order for the bazaar). Two tallies per event: this session (since
 * launch) and all-time (saved to disk). The HUD is the "Rarity rail" design: a glowing rarity-coloured
 * rail per row, names in their rarity colour, a gold header with the total. Purely client-side.
 */
public class ProfitTracker extends Module {
	@Override
	public boolean wideCard() {
		return true;
	}

	public enum Sort { VALUE("Highest price first"), QUANTITY("Highest quantity first");
		public final String label;
		Sort(String l) { label = l; }
	}

	public enum Scope { SESSION("This session"), ALL_TIME("All-time");
		public final String label;
		Scope(String l) { label = l; }
	}

	public final EnumSetting<Scope> scope = add(new EnumSetting<>("scope", "Show", Scope.SESSION, s -> s.label));
	public final BoolSetting trackSlayer = add(new BoolSetting("track_slayer", "Track slayers (one tracker per boss)", true));
	public final BoolSetting dropsOnly = add(new BoolSetting("drops_only", "Only count real drops (ignores Auction House, trades, crafting)", true));
	public final BoolSetting slayerAreaOnly = add(new BoolSetting("slayer_area_only", "Only on that slayer's island", true).visibleWhen(trackSlayer::get));
	public final BoolSetting trackDiana = add(new BoolSetting("track_diana", "Track Diana (Mythological Ritual)", true));
	public final EnumSetting<PriceBook.BazaarMode> bazaarMode = add(new EnumSetting<>("bazaar_mode", "Price source", PriceBook.BazaarMode.INSTASELL, m -> m.label));
	public final EnumSetting<Sort> sort = add(new EnumSetting<>("sort", "Sort", Sort.VALUE, s -> s.label));
	public final NumberSetting groupBelow = add(new NumberSetting("group_below", "Group items worth less than (coins)", 10_000, 0, 1_000_000, 1_000));
	public final NumberSetting maxRows = add(new NumberSetting("max_rows", "Max rows", 12, 3, 30, 1));
	private String otherStatus = "";
	public final BoolSetting blur = add(new BoolSetting("blur", "Frosted see-through background", true));
	public final BoolSetting spinIcons = add(new BoolSetting("spin_icons", "Spinning item models", true));
	public final BoolSetting showRate = add(new BoolSetting("show_rate", "Show time and profit per hour", true));
	public final NumberSetting afkTimeout = add(new NumberSetting("afk_timeout", "Pause after no drops for (seconds, 0 = never)", 90, 0, 600, 10));
	public final BoolSetting recentDrops = add(new BoolSetting("recent_drops", "Recent drops in green", true));
	public final BoolSetting excludeHidden = add(new BoolSetting("exclude_hidden", "Leave hidden items out of the total (click a row with inventory open to hide)", true));
	public final BoolSetting chatAlert = add(new BoolSetting("chat_alert", "Chat message for expensive drops", true));
	public final NumberSetting chatMin = add(new NumberSetting("chat_min", "Chat message from (coins)", 1_000_000, 0, 100_000_000, 100_000).visibleWhen(chatAlert::get));
	public final BoolSetting titleAlert = add(new BoolSetting("title_alert", "Title on screen for very expensive drops", true));
	public final NumberSetting titleMin = add(new NumberSetting("title_min", "Title from (coins)", 10_000_000, 0, 1_000_000_000, 1_000_000).visibleWhen(titleAlert::get));
	public final NumberSetting posX = add(new NumberSetting("pos_x", "X (%)", 1, 0, 100, 0.5).visibleWhen(() -> false));
	public final NumberSetting posY = add(new NumberSetting("pos_y", "Y (%)", 30, 0, 100, 0.5).visibleWhen(() -> false));
	public final NumberSetting size = add(new NumberSetting("size", "Size", 1, 0.5, 2.5, 0.05).visibleWhen(() -> false));

	/** One event's tally. */
	static final class Tally {
		String title = "";
		final LinkedHashMap<String, Long> counts = new LinkedHashMap<>();
		final Map<String, String> names = new HashMap<>();
		final Map<String, Integer> colors = new HashMap<>();
		long coins, burrows, activeMs;
		final transient Map<String, ItemStack> icons = new HashMap<>();
	}

	/** Event key -> tally; all-time is saved, session lives until the game closes. */
	private final Map<String, Tally> allTime = new LinkedHashMap<>(), session = new LinkedHashMap<>();
	private @Nullable String current, shown;
	private @Nullable Map<String, Integer> baseline;
	private long lastDianaMs, lastSaveMs;
	private boolean dirty, loaded;
	/** Items you hid from the list (all trackers), saved. */
	private final java.util.Set<String> hidden = new java.util.HashSet<>();
	/** When each item was last gained (for the green "recent" highlight), and the last gain of anything (AFK pause). */
	private final Map<String, Long> recent = new HashMap<>();
	private long lastActivityMs;
	private @Nullable String lastEvent;
	private static final long RECENT_MS = 6_000;

	public ProfitTracker() {
		super("profit_tracker", "Profit Tracker",
			"Tracks what slayers and Diana earn you: drops, sacks and coins, priced from Lowest BIN and the bazaar.",
			Category.HUD, "coin", false);
		add(new ActionSetting("reset", "Reset what the HUD shows (this session or all-time)", "Reset", () -> {
			if (shown != null) tallies().remove(shown);
			baseline = null;
			dirty = true;
		}));
		add(new ActionSetting("other_trackers", "Turn off SkyHanni's slayer and Diana profit trackers",
			() -> otherStatus.isEmpty() ? com.blixu.blixuaddons.client.feature.profit.OtherTrackers.state() : otherStatus,
			() -> otherStatus = com.blixu.blixuaddons.client.feature.profit.OtherTrackers.disable()));
		add(new ActionSetting("unhide", "Show every hidden item again", "Unhide all", () -> {
			hidden.clear();
			dirty = true;
		}));
		net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> lastBreakMs = System.currentTimeMillis());
		// click a row while a screen (inventory, chat) is open: hide / unhide that item
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) ->
			net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((scr, ev) -> !clickRow(ev.x(), ev.y())));
	}

	/** True when the HUD is paused because nothing dropped for the AFK timeout. */
	private boolean afk() {
		return afkTimeout.get() > 0 && System.currentTimeMillis() - lastActivityMs > afkTimeout.get() * 1000;
	}

	private Map<String, Tally> tallies() {
		return scope.get() == Scope.ALL_TIME ? allTime : session;
	}

	// ================================================================== detection

	private static final Pattern SACK_LINE = Pattern.compile("^\\s*\\+([\\d,]+) (.+?) \\([^)]*Sack\\)\\s*$");
	private static final Pattern DUG_COINS = Pattern.compile("dug out ([\\d,]+) coins", Pattern.CASE_INSENSITIVE);
	// shortcut: matches Hypixel's burrow chat as of writing ("You dug out a Griffin Burrow! (1/4)", "You finished the Griffin burrow chain! (4/4)"); update if Hypixel rewords it
	private static final Pattern BURROW = Pattern.compile("You (dug out a Griffin Burrow|finished the Griffin burrow chain)", Pattern.CASE_INSENSITIVE);
	static final Pattern SLAYER_BOSS = Pattern.compile("(Revenant Horror|Atoned Horror|Tarantula Broodfather|Sven Packmaster|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend)");
	/**
	 * True on the islands where that boss and its quest mobs live (Area line of the tab list). Unknown area
	 * (tab without an Area line) never blocks tracking.
	 */
	static boolean inSlayerArea(String boss, @Nullable String area) {
		if (area == null) return true;
		return switch (boss) {
			case "Revenant Horror", "Atoned Horror" -> area.equals("Hub");
			case "Tarantula Broodfather" -> area.equals("Spider's Den");
			case "Sven Packmaster" -> area.equals("The Park") || area.equals("Hub");
			case "Voidgloom Seraph" -> area.equals("The End");
			case "Inferno Demonlord" -> area.equals("Crimson Isle");
			case "Riftstalker Bloodfiend" -> area.equals("The Rift");
			default -> true;
		};
	}

	/** Items that arrive right after you break a block are gathering (logs, ores), not boss drops. */
	private static final long BREAK_GRACE_MS = 1500;
	private long lastBreakMs;
	private static final String[] PET_TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};

	/** The event going on now ("slayer:Voidgloom Seraph", "diana") or null. */
	private @Nullable String detect(Minecraft mc) {
		if (trackSlayer.get()) {
			// the boss name anywhere on the sidebar (its line position differs; the line next to
			// "Slayer Quest" can be your purse, which used to start a new tracker on every coin change)
			String sb = Sidebar.text();
			if (sb.contains("Slayer Quest")) {
				Matcher m = SLAYER_BOSS.matcher(sb);
				if (m.find() && (!slayerAreaOnly.get() || inSlayerArea(m.group(1), com.blixu.blixuaddons.client.feature.slayer.SlayerSignals.area())))
					return "slayer:" + m.group(1);
			}
		}
		if (trackDiana.get() && mc.player != null) {
			if ("ANCESTRAL_SPADE".equals(idOf(mc.player.getMainHandItem()))) lastDianaMs = System.currentTimeMillis();
			if (System.currentTimeMillis() - lastDianaMs < 120_000) return "diana";
		}
		return null;
	}

	private static Tally tally(Map<String, Tally> map, String key) {
		return map.computeIfAbsent(key, k -> {
			Tally s = new Tally();
			s.title = k.equals("diana") ? "Diana" : k.substring(k.indexOf(':') + 1);
			return s;
		});
	}

	/** Runs {@code f} on the current event's tally in both scopes. */
	private void both(java.util.function.Consumer<Tally> f) {
		if (current == null) return;
		f.accept(tally(session, current));
		f.accept(tally(allTime, current));
		dirty = true;
		lastActivityMs = System.currentTimeMillis();
	}

	private void gain(String id, long amount, @Nullable String name, int color, @Nullable ItemStack sample) {
		if (current == null || amount <= 0) return;
		// only items on this event's drop list (SkyHanni's lists): an Auction House pickup or a trade isn't a drop
		if (dropsOnly.get() && !com.blixu.blixuaddons.client.feature.profit.DropLists.allowed(current, id)) return;
		both(s -> {
			s.counts.merge(id, amount, Long::sum);
			if (name != null) s.names.putIfAbsent(id, name);
			if (color != 0) s.colors.putIfAbsent(id, color);
			if (sample != null && !s.icons.containsKey(id)) s.icons.put(id, sample.copyWithCount(1));
		});
		shown = current;
		recent.put(id, System.currentTimeMillis());
		alert(id, amount, name, color);
	}

	/** 0 = nothing, 1 = chat message, 2 = chat message and title, for a drop worth {@code value}. */
	static int alertLevel(double value, boolean chatOn, double chatMin, boolean titleOn, double titleMin) {
		if (titleOn && value >= titleMin) return 2;
		return chatOn && value >= chatMin ? 1 : 0;
	}

	/** Chat line and/or title for an expensive drop (price source as set). */
	private void alert(String id, long amount, @Nullable String name, int color) {
		Double p = PriceBook.price(id, bazaarMode.get());
		if (p == null) return;
		double value = p * amount;
		int level = alertLevel(value, chatAlert.get(), chatMin.get(), titleAlert.get(), titleMin.get());
		if (level == 0) return;
		Minecraft mc = Minecraft.getInstance();
		String label = name != null ? name : repoName(id) != null ? repoName(id).name : id;
		Component item = Component.literal(label).withColor((color != 0 ? color : 0xFFFFFFFF) & 0xFFFFFF);
		mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[Profit] ").withColor(0xFFD166)
			.append(Component.literal(amount + "x ").withColor(0xB8BDCC)).append(item)
			.append(Component.literal("  +" + PriceBook.coins(value)).withColor(0xFFD166)));
		if (level == 2) {
			mc.gui.hud.setTimes(5, 50, 15);
			mc.gui.hud.setTitle(item);
			mc.gui.hud.setSubtitle(Component.literal("+" + PriceBook.coins(value) + " coins").withColor(0xFFD166));
		}
	}

	@Override
	public void onTick(Minecraft mc) {
		if (!loaded) load();
		if (mc.player == null || mc.level == null) {
			baseline = null;
			return;
		}
		PriceBook.refreshIfStale();
		current = detect(mc);
		if (current != null && !current.equals(lastEvent)) lastActivityMs = System.currentTimeMillis(); // a fresh start isn't AFK
		lastEvent = current;
		if (current != null && !afk()) {
			tally(session, current).activeMs += 50;
			tally(allTime, current).activeMs += 50;
		}
		if (current != null) shown = current;
		// inventory gains: compare with last tick; any open screen or a held cursor stack pauses it
		if (current == null || mc.gui.screen() != null || !mc.player.containerMenu.getCarried().isEmpty()) {
			baseline = null;
		} else {
			Map<String, Integer> now = new HashMap<>();
			Map<String, ItemStack> samples = new HashMap<>();
			for (ItemStack st : mc.player.getInventory().getNonEquipmentItems()) {
				String id = idOf(st);
				if (id == null) continue;
				now.merge(id, st.getCount(), Integer::sum);
				samples.putIfAbsent(id, st);
			}
			if (baseline != null && System.currentTimeMillis() - lastBreakMs > BREAK_GRACE_MS) {
				for (var e : now.entrySet()) {
					int before = baseline.getOrDefault(e.getKey(), 0);
					if (e.getValue() > before) {
						ItemStack st = samples.get(e.getKey());
						gain(e.getKey(), e.getValue() - before, Sidebar.strip(st.getHoverName().getString()), colorOf(st.getHoverName()), st);
					}
				}
			}
			baseline = now;
		}
		if (dirty && System.currentTimeMillis() - lastSaveMs > 30_000) save();
	}

	/** From the chat hook: sack reports, dug-up coins and burrows. */
	public void onChat(Component message) {
		if (!isEnabled()) return;
		String text = Sidebar.strip(message.getString());
		if (text.contains("dug out") || text.contains("Griffin") || text.contains("Mythological")) lastDianaMs = System.currentTimeMillis();
		if (current == null) return;
		Matcher c = DUG_COINS.matcher(text);
		if (c.find()) {
			long coins = Long.parseLong(c.group(1).replace(",", ""));
			both(s -> s.coins += coins);
		}
		if (BURROW.matcher(text).find()) both(s -> s.burrows++);
		if (text.startsWith("[Sacks]")) {
			for (String hover : hovers(message)) {
				for (String line : hover.split("\n")) {
					Matcher m = SACK_LINE.matcher(Sidebar.strip(line));
					if (!m.matches()) continue;
					String name = m.group(2).trim();
					String id = NeuRepo.idForName(name);
					if (id == null) id = name.toUpperCase(Locale.ROOT).replace(' ', '_');
					gain(id, Long.parseLong(m.group(1).replace(",", "")), name, 0, null);
				}
			}
		}
	}

	private static List<String> hovers(Component c) {
		List<String> out = new ArrayList<>();
		collect(c, out);
		return out;
	}

	private static void collect(Component c, List<String> out) {
		if (c.getStyle().getHoverEvent() instanceof HoverEvent.ShowText st) out.add(st.value().getString());
		for (Component sib : c.getSiblings()) collect(sib, out);
	}

	/** The first colour in a name: a styled part, or a legacy "§9" code at the start; 0 when there is none. */
	static int colorOf(Component c) {
		TextColor tc = c.getStyle().getColor();
		if (tc != null) return 0xFF000000 | tc.getValue();
		for (Component sib : c.getSiblings()) {
			int v = colorOf(sib);
			if (v != 0) return v;
		}
		return legacyColor(c.getString());
	}

	static int legacyColor(String s) {
		for (int i = 0; i + 1 < s.length() && s.charAt(i) == '§'; i += 2) {
			ChatFormatting f = ChatFormatting.getByCode(s.charAt(i + 1));
			TextColor tc = f == null ? null : TextColor.fromLegacyFormat(f);
			if (tc != null) return 0xFF000000 | tc.getValue();
		}
		return 0;
	}

	/** Name and rarity colour from the NEU repo's "displayname" (cached; null until the repo is ready). */
	private record RepoName(String name, int color) {}
	private static final Map<String, RepoName> REPO_NAMES = new ConcurrentHashMap<>();

	private static @Nullable RepoName repoName(String id) {
		RepoName r = REPO_NAMES.get(id);
		if (r != null || !NeuRepo.ready()) return r;
		String json = NeuRepo.read(id.replace(';', '-'));
		if (json == null) json = NeuRepo.read(id);
		r = new RepoName(id, 0);
		if (json != null) {
			try {
				JsonObject o = JsonParser.parseString(json).getAsJsonObject();
				String dn = o.get("displayname").getAsString();
				r = new RepoName(dn.replaceAll("§.", "").trim(), legacyColor(dn));
			} catch (RuntimeException ignored) {
			}
		}
		REPO_NAMES.put(id, r);
		return r;
	}

	/** SkyBlock id in NEU form: plain id, pets "TYPE;tier", books "ENCH;level", runes "TYPE_RUNE;level". */
	static @Nullable String idOf(ItemStack st) {
		if (st.isEmpty()) return null;
		var data = st.get(DataComponents.CUSTOM_DATA);
		if (data == null) return null;
		var tag = data.copyTag();
		String id = tag.getStringOr("id", "");
		if (id.isEmpty()) return null;
		switch (id) {
			case "PET" -> {
				try {
					JsonObject pet = JsonParser.parseString(tag.getStringOr("petInfo", "{}")).getAsJsonObject();
					String tier = pet.has("tier") ? pet.get("tier").getAsString() : "";
					for (int i = 0; i < PET_TIERS.length; i++) if (PET_TIERS[i].equals(tier)) return pet.get("type").getAsString() + ";" + i;
				} catch (RuntimeException ignored) {
				}
			}
			case "ENCHANTED_BOOK" -> {
				var ench = tag.getCompoundOrEmpty("enchantments");
				if (ench.size() == 1) {
					String k = ench.keySet().iterator().next();
					return k.toUpperCase(Locale.ROOT) + ";" + ench.getIntOr(k, 1);
				}
			}
			case "RUNE", "UNIQUE_RUNE" -> {
				var runes = tag.getCompoundOrEmpty("runes");
				if (runes.size() == 1) {
					String k = runes.keySet().iterator().next();
					return k.toUpperCase(Locale.ROOT) + "_RUNE;" + runes.getIntOr(k, 1);
				}
			}
			case "ATTRIBUTE_SHARD" -> {
				var attrs = tag.getCompoundOrEmpty("attributes");
				if (attrs.size() == 1) return "ATTRIBUTE_SHARD_" + attrs.keySet().iterator().next().toUpperCase(Locale.ROOT) + ";1";
			}
			case "SKYBLOCK_MENU" -> { return null; }
			default -> { }
		}
		return id;
	}

	// ================================================================== drawing ("Rarity rail")

	private record Row(String id, String name, int color, long qty, double value, @Nullable ItemStack icon, boolean priced, boolean hidden) {}

	/** Row hit boxes from the last frame, in screen GUI coordinates: x0, y0, x1, y1 per item id. */
	private final List<Object[]> rowHits = new ArrayList<>();
	private float baseX, baseY, baseK = 1;

	private List<Row> rows(Tally s) {
		List<Row> rows = new ArrayList<>();
		for (var e : s.counts.entrySet()) {
			String id = e.getKey();
			Double p = PriceBook.price(id, bazaarMode.get());
			RepoName rn = null;
			String name = s.names.get(id);
			int color = s.colors.getOrDefault(id, 0);
			if (name == null || color == 0) rn = repoName(id);
			if (name == null) name = rn != null ? rn.name : id;
			if (color == 0) color = rn != null && rn.color != 0 ? rn.color : 0xFFECEEF5;
			rows.add(new Row(id, name, color, e.getValue(), p == null ? 0 : p * e.getValue(), s.icons.get(id), p != null, hidden.contains(id)));
		}
		rows.sort(sort.get() == Sort.VALUE
			? (a, b) -> Double.compare(b.value, a.value)
			: (a, b) -> a.qty != b.qty ? Long.compare(b.qty, a.qty) : Double.compare(b.value, a.value));
		return rows;
	}

	private static final float W = 200, ROW = 12, HEAD = 19, R = 5;
	private static final int GOLD = 0xFFFFD166, DIM = 0xFF8A90A2, PAUSED = 0xFFFF6B6B;

	private float panelHeight(int lines) {
		return HEAD + 3 + lines * ROW + (showRate.get() ? 11 : 0) + 4;
	}

	@Override
	public void onHud(GuiGraphicsExtractor g, float dt) {
		Tally s = shown != null ? tallies().get(shown) : null;
		if (s == null || (s.counts.isEmpty() && s.coins == 0)) return;
		float k = size.getF();
		baseX = g.guiWidth() * posX.getF() / 100f;
		baseY = g.guiHeight() * posY.getF() / 100f;
		baseK = k;
		rowHits.clear();
		g.pose().pushMatrix();
		g.pose().translate(baseX, baseY);
		g.pose().scale(k, k);
		draw(g, s, !shown.equals(current) || afk(), System.currentTimeMillis() / 1000f);
		g.pose().popMatrix();
	}

	/** A screen is open where clicking the HUD makes sense (inventory, chat, containers; not our own menus). */
	private static boolean editing() {
		var scr = Minecraft.getInstance().gui.screen();
		return scr != null && !(scr instanceof com.blixu.blixuaddons.client.gui.ClickGuiScreen) && !(scr instanceof com.blixu.blixuaddons.client.gui.HudEditScreen);
	}

	/** Click at screen GUI (x, y): hides or shows that row's item. True if a row was hit. */
	private boolean clickRow(double x, double y) {
		if (!isEnabled() || !editing()) return false;
		for (Object[] hit : rowHits) {
			float[] b = (float[]) hit[1];
			if (x >= b[0] && x < b[2] && y >= b[1] && y < b[3]) {
				String id = (String) hit[0];
				if (!hidden.remove(id)) hidden.add(id);
				dirty = true;
				return true;
			}
		}
		return false;
	}

	private void draw(GuiGraphicsExtractor g, Tally s, boolean paused, float time) {
		List<Row> list = new ArrayList<>();
		long otherCount = 0;
		double otherValue = 0, total = s.coins;
		boolean editing = editing();
		for (Row r : rows(s)) {
			if (r.hidden) {
				if (!excludeHidden.get()) total += r.value;
				if (editing) list.add(r); // shown crossed out so it can be clicked back
				continue;
			}
			total += r.value;
			if ((r.priced && r.value < groupBelow.get()) || list.size() >= maxRows.getI()) { otherCount += r.qty; otherValue += r.value; }
			else list.add(r);
		}
		boolean others = otherCount > 0, coins = s.coins > 0;
		float h = panelHeight(list.size() + (coins ? 1 : 0) + (others ? 1 : 0) + (editing && !list.isEmpty() ? 1 : 0));

		// panel: warm glow, dark body, gold gradient header, gold rim
		Ui.shadow(g, 0, 0, W, h, R, 9, 0x40FFB347);
		if (blur.get()) Ui.frosted(g, 0, 0, W, h, R, 0xB00E0F14);
		else Ui.rect(g, 0, 0, W, h, R, 0xEB0E0F14);
		Ui.gradientH(g, 0, 0, W, HEAD, R, 0x59FFB347, 0x00FFB347);
		Ui.outline(g, 0, 0, W, h, R, 1, 0xB3FFD166);

		String title = s.title.toUpperCase(Locale.ROOT);
		Ui.text(g, title, 7, 6, 0xFFFFE3A3, UiFont.SEMIBOLD);
		String tag = scope.get() == Scope.ALL_TIME ? "ALL-TIME" : "SESSION";
		Ui.text(g, tag, 7 + Ui.width(title, UiFont.SEMIBOLD) + 5, 7, 0x99FFE3A3, UiFont.SMALL);
		String tot = PriceBook.coins(total);
		Ui.glowText(g, tot, W - 7 - Ui.width(tot, UiFont.SEMIBOLD), 6, GOLD, 0xFFFFB347, 0.6f, UiFont.SEMIBOLD);

		float y = HEAD + 3;
		int i = 0;
		long now = System.currentTimeMillis();
		for (Row r : list) {
			ItemStack icon = r.icon != null ? r.icon : NeuItems.stack(r.id);
			boolean fresh = recentDrops.get() && now - recent.getOrDefault(r.id, 0L) < RECENT_MS;
			row(g, y, icon != null ? icon : new ItemStack(Items.PAPER), r.name, r.color, r.qty, r.priced ? PriceBook.coins(r.value) : "?", time + i++ * 0.7f, fresh, r.hidden);
			rowHits.add(new Object[] {r.id, new float[] {baseX, baseY + y * baseK, baseX + W * baseK, baseY + (y + ROW) * baseK}});
			y += ROW;
		}
		if (coins) {
			row(g, y, new ItemStack(Items.GOLD_NUGGET), "Coins", 0xFFFFAA00, 0, PriceBook.coins(s.coins), time, false, false);
			y += ROW;
		}
		if (others) {
			Ui.text(g, "And " + otherCount + " more", 20, y + 2, DIM, UiFont.SMALL);
			String v = PriceBook.coins(otherValue);
			Ui.text(g, v, W - 7 - Ui.width(v, UiFont.SMALL), y + 2, DIM, UiFont.SMALL);
			y += ROW;
		}
		if (editing && !list.isEmpty()) {
			Ui.text(g, "Click a row to hide / show it", 7, y + 2, 0x80FFFFFF, UiFont.SMALL);
			y += ROW;
		}
		if (showRate.get()) {
			long mins = s.activeMs / 60_000;
			double perHour = s.activeMs > 60_000 ? total / (s.activeMs / 3_600_000.0) : 0;
			String line = (s.burrows > 0 ? String.format(Locale.ROOT, "%,d burrows · ", s.burrows) : "")
				+ PriceBook.coins(perHour) + "/h · " + (mins >= 60 ? (mins / 60) + "h " + (mins % 60) + "m" : mins + "m");
			Ui.text(g, line, 7, y + 3, DIM, UiFont.SMALL);
			if (paused) Ui.text(g, "PAUSED", W - 7 - Ui.width("PAUSED", UiFont.SEMIBOLD), y + 2, PAUSED, UiFont.SEMIBOLD);
		}
	}

	/** Rarity rail, spinning item, name (rarity colour), quantity, price. */
	private void row(GuiGraphicsExtractor g, float y, ItemStack icon, String name, int color, long qty, String price, float time, boolean fresh, boolean hid) {
		if (hid) {
			// hidden item (only while a screen is open): faded and crossed out
			color = Ui.alpha(color, 0.35f);
		}
		Ui.shadow(g, 0, y + 1, 2, ROW - 2, 1, 3, Ui.alpha(color, 0.7f));
		Ui.rect(g, 0, y + 1, 2, ROW - 2, 1, color);
		float ix = 12, iy = y + ROW / 2f;
		if (spinIcons.get()) {
			((com.blixu.blixuaddons.client.mixin.GuiGraphicsAccessor) g).blixuaddons$guiRenderState().addPicturesInPictureState(
				com.blixu.blixuaddons.client.gui.preview.ItemSpinState.of(icon, time * 1.6f, 0.18f, ix, iy, 10f, g.pose(), Ui.currentScissor()));
		} else {
			g.pose().pushMatrix();
			g.pose().translate(ix - 5, iy - 5);
			g.pose().scale(10 / 16f, 10 / 16f);
			g.item(icon, 0, 0);
			g.pose().popMatrix();
		}
		float priceW = Ui.width(price, UiFont.SEMIBOLD);
		String q = qty > 0 ? String.format(Locale.ROOT, "%,dx", qty) : "";
		float qW = q.isEmpty() ? 0 : Ui.width(q, UiFont.SMALL) + 4;
		String shownName = Ui.ellipsize(name, W - 20 - 10 - priceW - qW, UiFont.SEMIBOLD);
		Ui.text(g, shownName, 20, y + 2, color, UiFont.SEMIBOLD);
		if (!q.isEmpty()) Ui.text(g, q, 20 + Ui.width(shownName, UiFont.SEMIBOLD) + 4, y + 2.5f, hid ? Ui.alpha(DIM, 0.4f) : fresh ? 0xFF55FF55 : DIM, UiFont.SMALL);
		Ui.text(g, price, W - 7 - priceW, y + 2, hid ? Ui.alpha(GOLD, 0.35f) : GOLD, UiFont.SEMIBOLD);
		if (hid) Ui.rect(g, 18, y + ROW / 2f, W - 22, 0.75f, 0, 0x99FFFFFF);
	}

	private Tally demo() {
		Tally d = new Tally();
		d.title = "Diana";
		Object[][] rows = {
			{"GRIFFIN_FEATHER", 525L, "Griffin Feather", 0xFF5555FF},
			{"ULTIMATE_CHIMERA;1", 3L, "Chimera I", 0xFFFF55FF},
			{"ENCHANTED_ANCIENT_CLAW", 890L, "Enchanted Ancient Claw", 0xFF5555FF},
			{"ENCHANTED_GOLD", 46_483L, "Enchanted Gold Ingot", 0xFF55FF55},
			{"ANCIENT_CLAW", 91_940L, "Ancient Claw", 0xFF5555FF},
			{"MINOS_RELIC", 1L, "Minos Relic", 0xFFAA00AA},
			{"DAEDALUS_STICK", 4L, "Daedalus Stick", 0xFFFFAA00},
			{"CROCHET_TIGER_PLUSHIE", 23L, "Crochet Tiger Plushie", 0xFFAA00AA},
		};
		for (Object[] r : rows) {
			d.counts.put((String) r[0], (Long) r[1]);
			d.names.put((String) r[0], (String) r[2]);
			d.colors.put((String) r[0], (Integer) r[3]);
		}
		d.coins = 1_250_000;
		d.burrows = 3_650;
		d.activeMs = (5 * 60 + 51) * 60_000L;
		return d;
	}

	@Override
	public List<HudElement> hudElements() {
		return List.of(new HudElement() {
			public String name() { return "Profit Tracker"; }
			public boolean shown() { return isEnabled(); }
			public float[] box(float sw, float sh) {
				Tally s = shown != null ? tallies().get(shown) : null;
				int lines = s == null ? 10 : Math.min(maxRows.getI(), Math.max(1, s.counts.size())) + 2;
				float k = size.getF();
				return new float[] {sw * posX.getF() / 100f, sh * posY.getF() / 100f, W * k, panelHeight(lines) * k};
			}
			public void moveTo(float x, float y, float sw, float sh) {
				posX.set((double) (x / sw * 100));
				posY.set((double) (y / sh * 100));
			}
			public void resize(float steps) { size.set(size.get() + steps * 0.05); }
			public void drawSample(GuiGraphicsExtractor g, float sw, float sh) {
				Tally s = shown != null ? tallies().get(shown) : null;
				if (s != null && !s.counts.isEmpty()) return; // the live panel is already there
				float k = size.getF();
				g.pose().pushMatrix();
				g.pose().translate(sw * posX.getF() / 100f, sh * posY.getF() / 100f);
				g.pose().scale(k, k);
				draw(g, demo(), false, System.currentTimeMillis() / 1000f);
				g.pose().popMatrix();
			}
		});
	}

	// ================================================================== saving (all-time only)

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("blixuaddons").resolve("profit.json");
	}

	private void load() {
		loaded = true;
		try {
			Path f = file();
			if (!Files.isRegularFile(f)) return;
			JsonObject root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : root.getAsJsonObject("sessions").entrySet()) {
				JsonObject o = e.getValue().getAsJsonObject();
				Tally s = new Tally();
				s.title = o.get("title").getAsString();
				s.coins = o.get("coins").getAsLong();
				s.activeMs = o.get("activeMs").getAsLong();
				if (o.has("burrows")) s.burrows = o.get("burrows").getAsLong();
				for (var c : o.getAsJsonObject("counts").entrySet()) s.counts.put(c.getKey(), c.getValue().getAsLong());
				// counted before the drop lists existed: things that aren't drops (logs, an Auction House pickup) go
				if (dropsOnly.get() && s.counts.keySet().removeIf(id -> !com.blixu.blixuaddons.client.feature.profit.DropLists.allowed(e.getKey(), id))) dirty = true;
				for (var n : o.getAsJsonObject("names").entrySet()) s.names.put(n.getKey(), n.getValue().getAsString());
				if (o.has("colors")) for (var n : o.getAsJsonObject("colors").entrySet()) s.colors.put(n.getKey(), n.getValue().getAsInt());
				// trackers from the old sidebar bug were named after your purse: drop them
				if (e.getKey().startsWith("slayer:") && !SLAYER_BOSS.matcher(e.getKey()).find()) { dirty = true; continue; }
				allTime.put(e.getKey(), s);
			}
			if (root.has("shown") && allTime.containsKey(root.get("shown").getAsString())) shown = root.get("shown").getAsString();
			if (root.has("hidden")) for (var e : root.getAsJsonArray("hidden")) hidden.add(e.getAsString());
		} catch (Exception e) {
			BlixuAddons.LOGGER.warn("Couldn't read profit.json: {}", e.toString());
		}
	}

	private void save() {
		lastSaveMs = System.currentTimeMillis();
		dirty = false;
		try {
			JsonObject root = new JsonObject(), all = new JsonObject();
			for (var e : allTime.entrySet()) {
				Tally s = e.getValue();
				JsonObject o = new JsonObject(), counts = new JsonObject(), names = new JsonObject(), colors = new JsonObject();
				o.addProperty("title", s.title);
				o.addProperty("coins", s.coins);
				o.addProperty("burrows", s.burrows);
				o.addProperty("activeMs", s.activeMs);
				s.counts.forEach(counts::addProperty);
				s.names.forEach(names::addProperty);
				s.colors.forEach(colors::addProperty);
				o.add("counts", counts);
				o.add("names", names);
				o.add("colors", colors);
				all.add(e.getKey(), o);
			}
			root.add("sessions", all);
			if (shown != null) root.addProperty("shown", shown);
			com.google.gson.JsonArray hid = new com.google.gson.JsonArray();
			hidden.forEach(hid::add);
			root.add("hidden", hid);
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(root), StandardCharsets.UTF_8);
		} catch (Exception e) {
			BlixuAddons.LOGGER.warn("Couldn't save profit.json: {}", e.toString());
		}
	}

	@Override
	public void onWorldChange() {
		baseline = null;
		if (dirty) save();
	}

	@Override
	protected void onDisable() {
		if (dirty) save();
	}

	/** Dev harness: a filled, paused Diana tracker in both scopes. */
	public void devDemo() {
		loaded = true;
		session.put("diana", demo());
		allTime.put("diana", demo());
		shown = "diana";
		recent.put("GRIFFIN_FEATHER", System.currentTimeMillis() + 60_000); // stays green through the screenshot
		hidden.add("DAEDALUS_STICK");
	}

	public static void selfCheck() {
		Matcher m = SACK_LINE.matcher("  +1,234 Enchanted Ender Pearl (Combat Sack)");
		if (!m.matches() || !m.group(1).equals("1,234") || !m.group(2).equals("Enchanted Ender Pearl")) throw new IllegalStateException("Profit sack line");
		if (SACK_LINE.matcher("  -5 Null Sphere (Combat Sack)").matches()) throw new IllegalStateException("Profit sack removal");
		Matcher c = DUG_COINS.matcher("Wow! You dug out 12,500 coins!");
		if (!c.find() || !c.group(1).equals("12,500")) throw new IllegalStateException("Profit coins");
		if (!inSlayerArea("Sven Packmaster", "The Park") || inSlayerArea("Sven Packmaster", "Private Island")
			|| !inSlayerArea("Voidgloom Seraph", null) || inSlayerArea("Voidgloom Seraph", "Hub"))
			throw new IllegalStateException("Profit slayer areas");
		Matcher sb = SLAYER_BOSS.matcher("Purse: 22,933,183\nSlayer Quest\nSven Packmaster V\nSlay the boss!");
		if (!sb.find() || !sb.group(1).equals("Sven Packmaster") || SLAYER_BOSS.matcher("Purse: 23,026,437 (+676)").find())
			throw new IllegalStateException("Profit slayer name");
		if (!BURROW.matcher("You dug out a Griffin Burrow! (1/4)").find() || !BURROW.matcher("You finished the Griffin burrow chain! (4/4)").find())
			throw new IllegalStateException("Profit burrows");
		if (legacyColor("§9Griffin Feather") != 0xFF5555FF || legacyColor("§d§lChimera") != 0xFFFF55FF || legacyColor("Plain") != 0)
			throw new IllegalStateException("Profit rarity colour");
		if (alertLevel(500_000, true, 1_000_000, true, 10_000_000) != 0 || alertLevel(2_000_000, true, 1_000_000, true, 10_000_000) != 1
			|| alertLevel(20_000_000, true, 1_000_000, true, 10_000_000) != 2 || alertLevel(20_000_000, false, 1_000_000, false, 10_000_000) != 0)
			throw new IllegalStateException("Profit alert levels");
		if (!PriceBook.coins(1_234_567).equals("1.2M") || !PriceBook.coins(84_900).equals("84.9k")) throw new IllegalStateException("Profit coins format");
	}
}
