package com.blixu.blixuaddons.client;

import com.blixu.blixuaddons.BlixuAddons;
import com.blixu.blixuaddons.client.gui.ClickGuiScreen;
import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Development-only screenshot runner, inactive unless started with -Dblixu.shot=id1,id2
 * (or "editor"). Opens the menu on each module and saves run/screenshots/preview_ID.png,
 * so menu previews can be checked without clicking through by hand.
 */
public final class DevHarness {
	private DevHarness() {}

	private static int ticks;
	private static int index;
	private static int perfPhase;
	private static final java.util.Set<String> perfOn = new java.util.HashSet<>();
	private static final String[] PERF_MODULES = {"cosmic_sky", "atmosphere", "anti_aliasing", "color_grading", "hud_style", "mob_highlight",
		"hand_aura", "self_aura", "cosmetics", "floating_relics", "player_trails", "block_overlay", "performance_engine"};

	public static void tick(Minecraft mc) {
		String spec = System.getProperty("blixu.shot");
		if (spec == null || mc.level == null || mc.player == null) return;
		String[] ids = spec.split(",");
		if (index >= ids.length) return;
		ticks++;
		String id = ids[index];
		if (id.equals("perf")) {
			// perf - frame time with each heavy module switched off in turn (logged), then with everything off
			if (ticks == 1 && perfPhase == 0) {
				mc.gui.setScreen(null);
				mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED); // the AFK limit would cap us at 30 fps mid-test
				mc.options.framerateLimit().set(260); // unlimited
				for (Module m : ModuleManager.all()) if (m.isEnabled()) perfOn.add(m.id());
			}
			if (ticks == 40) com.blixu.blixuaddons.client.feature.perf.FrameStats.reset();
			if (ticks == 100) {
				// phases: 0 warm-up (world still loading), 1 as configured, 2 all off, then each heavy module off in turn
				int n = PERF_MODULES.length;
				String label = perfPhase == 0 ? "warm-up (ignore)" : perfPhase == 1 ? "as configured" : perfPhase == 2 ? "all modules off" : "without " + PERF_MODULES[perfPhase - 3];
				BlixuAddons.LOGGER.info("perf {}: {} ms avg, {} ms p99 ({} frames)", label,
					String.format(java.util.Locale.ROOT, "%.2f", com.blixu.blixuaddons.client.feature.perf.FrameStats.averageMs(1000)),
					String.format(java.util.Locale.ROOT, "%.2f", com.blixu.blixuaddons.client.feature.perf.FrameStats.percentileMs(0.99f)),
					com.blixu.blixuaddons.client.feature.perf.FrameStats.samples());
				perfPhase++;
				for (Module m : ModuleManager.all()) m.setEnabled(perfOn.contains(m.id())); // restore
				if (perfPhase == 2) {
					for (Module m : ModuleManager.all()) if (!m.id().equals("performance_engine")) m.setEnabled(false);
				} else if (perfPhase >= 3 && perfPhase < 3 + n) {
					for (Module m : ModuleManager.all()) if (m.id().equals(PERF_MODULES[perfPhase - 3])) m.setEnabled(false);
				}
				ticks = perfPhase < 3 + n ? 0 : 105; // done: screenshot, then move on
			}
			mc.player.setXRot(5f);
			mc.player.xRotO = 5f;
		}
		if (id.startsWith("glow:")) {
			// glow:<STYLE> — Block Overlay "Highlight glow" in orange on the block below, in that shared glow style
			if (ticks == 1) {
				var bo = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.BlockOverlay.class);
				bo.setEnabled(true);
				bo.style.set(com.blixu.blixuaddons.client.module.impl.world.BlockOverlay.Style.HIGHLIGHT);
				bo.outline.set(0xFFFF7A1A);
				mc.gui.setScreen(null);
			}
			mc.player.setXRot(55f);
			mc.player.xRotO = 55f;
		} else if (id.startsWith("cosmic:")) {
			// cosmic:<time>:<pitch> - Cosmic Sky on, camera held level-ish facing north
			String[] q = id.split(":");
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.CosmicSky.class).setEnabled(true);
				mc.player.connection.sendCommand("time set " + q[1]);
				mc.gui.setScreen(null);
			}
			mc.player.setYRot(180f);
			mc.player.yRotO = 180f;
			mc.player.setXRot(Float.parseFloat(q[2]));
			mc.player.xRotO = mc.player.getXRot();
		} else if (id.startsWith("sky:")) {
			// sky:<STYLE>:<pitch> - Cosmic Sky in that style at noon, diagnostics panel on, facing north
			String[] q = id.split(":");
			if (ticks == 1) {
				var cs = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.CosmicSky.class);
				cs.setEnabled(true);
				cs.style.set(com.blixu.blixuaddons.client.module.impl.world.CosmicSky.Style.valueOf(q[1]));
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.PerformanceEngine.class).diagnostics.set(true);
				mc.player.connection.sendCommand("time set 6000");
				mc.gui.setScreen(null);
			}
			mc.player.setYRot(180f);
			mc.player.yRotO = 180f;
			mc.player.setXRot(Float.parseFloat(q[2]));
			mc.player.xRotO = mc.player.getXRot();
		} else if (id.startsWith("hand:")) {
			// hand:<STYLE> - Hand Aura in that style, looking slightly down
			if (ticks == 1) {
				var ha = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.HandAura.class);
				ha.setEnabled(true);
				ha.style.set(com.blixu.blixuaddons.client.feature.GlowStyle.Design.valueOf(id.substring(5)));
				mc.gui.setScreen(null);
			}
			mc.player.setXRot(20f);
			mc.player.xRotO = 20f;
		} else if (id.startsWith("self:")) {
			// self:<DESIGN> - Self Aura in that design, third person from behind
			if (ticks == 1) {
				var sa = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.SelfAura.class);
				sa.setEnabled(true);
				sa.glowLook.fillDesign.set(com.blixu.blixuaddons.client.feature.GlowStyle.Design.valueOf(id.substring(5)));
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				mc.gui.setScreen(null);
			}
			if (ticks == 115) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			mc.player.setXRot(15f);
			mc.player.xRotO = 15f;
		} else if (id.startsWith("mob:")) {
			// mob:<DESIGN> - an enderman 3 blocks ahead in Mob Highlight with that fill design
			if (ticks == 1) {
				var mh = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.MobHighlight.class);
				mh.setEnabled(true);
				mh.names.set("Enderman");
				mh.look.fillDesign.set(com.blixu.blixuaddons.client.feature.GlowStyle.Design.valueOf(id.substring(4)));
				mc.player.connection.sendCommand("weather clear"); // rain makes endermen teleport away
				mc.player.connection.sendCommand("kill @e[type=enderman]");
				mc.player.connection.sendCommand("execute rotated ~ 0 run summon enderman ^ ^ ^3 {NoAI:1b}");
				mc.gui.setScreen(null);
			}
			mc.player.setXRot(10f);
			mc.player.xRotO = 10f;
		} else if (id.equals("dmg")) {
			// fake Hypixel damage stands: 14 in one spot (thinning) plus a crit
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.combat.DamageTags.class).setEnabled(true);
				mc.gui.setScreen(null);
			}
			if (ticks >= 95 && ticks < 109) {
				// chat commands can't carry the section sign, so the names are plain (real stands are coloured)
				String name = ticks == 95 ? "\u2727123,456\u2727" : String.format(java.util.Locale.ROOT, "%,d", 1000 + ticks * 731);
				mc.player.connection.sendCommand("summon armor_stand ^ ^ ^5 {Invisible:1b,NoGravity:1b,Marker:1b,CustomNameVisible:1b,CustomName:\"" + name + "\"}");
			}
			if (ticks == 118) mc.player.connection.sendCommand("kill @e[type=armor_stand]");
			mc.player.setXRot(-35f); // up at open sky, so nothing blocks the line of sight
			mc.player.xRotO = -35f;
		} else if (id.startsWith("knife:")) {
			// knife:<STYLE>:<progress> - diamond sword, that CS inspect, screenshot at that point of it
			String[] q = id.split(":");
			var ii = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.ItemInspect.class);
			if (ticks == 1) {
				ii.setEnabled(true);
				ii.perItem.set(false);
				ii.cancelAction.set(false);
				ii.style.set(com.blixu.blixuaddons.client.module.impl.player.ItemInspect.Style.valueOf(q[1]));
				mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with diamond_sword");
				mc.gui.setScreen(null);
			}
			int lead = Math.round(Float.parseFloat(q[2]) * ii.style.get().knife.seconds / ii.knifeSpeed.getF() * 20f);
			if (ticks == 110 - lead) ii.start(mc.player);
			mc.player.setXRot(10f);
			mc.player.xRotO = 10f;
		} else if (id.startsWith("look:")) {
			// look:<RELIC>:<HAT> - Floating Relics model + Cosmetics hat, third person from the front
			String[] q = id.split(":");
			if (ticks == 1) {
				var fr = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.class);
				fr.setEnabled(true);
				fr.model.set(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.Model.valueOf(q[1]));
				var co = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.class);
				co.setEnabled(true);
				co.hat.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Hat.valueOf(q[2]));
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.SelfAura.class).setEnabled(false); // keep the head readable
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
				mc.gui.setScreen(null);
			}
			if (ticks == 115) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			mc.player.setXRot(20f);
			mc.player.xRotO = 20f;
		} else if (id.startsWith("wing:") || id.equals("relics")) {
			// wing:<STYLE> - only that wing style, seen from behind; relics - the five newer relic models around you
			boolean relics = id.equals("relics");
			if (ticks == 1) {
				var co = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.class);
				co.setEnabled(!relics);
				co.hat.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Hat.NONE);
				co.catEars.set(false);
				co.catTail.set(false);
				co.material.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Material.MATTE);
				co.opacity.set(1.0);
				if (!relics) co.wings.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Wings.valueOf(id.substring(5)));
				var fr = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.class);
				fr.setEnabled(relics);
				if (relics) {
					fr.count.set(5.0);
					fr.scale.set(1.8);
					fr.radius.set(1.1);
					fr.speed.set(0.15);
					fr.model.set(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.Model.LANTERN);
					fr.slot1.set(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.SlotModel.HOURGLASS);
					fr.slot2.set(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.SlotModel.TESSERACT);
					fr.slot3.set(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.SlotModel.ATOM);
					fr.slot4.set(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.SlotModel.INFINITY);
				}
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.SelfAura.class).setEnabled(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.camera.ThirdPersonAim.class).setEnabled(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.PlayerSpin.class).setEnabled(false); // face away, wings square to the camera
				mc.options.setCameraType(relics ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				var cam = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.camera.CameraTweaks.class);
				cam.setEnabled(true);
				cam.distance.set(relics ? 3.2 : 2.6);
				mc.gui.setScreen(null);
			}
			if (ticks == 2) {
				for (String plant : new String[] {"short_grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy"})
					mc.player.connection.sendCommand("fill ~-5 ~ ~-5 ~5 ~2 ~5 air replace minecraft:" + plant);
			}
			if (ticks == 115) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			mc.player.setXRot(relics ? 12f : 8f);
			mc.player.xRotO = mc.player.getXRot();
		} else if (id.startsWith("traj:")) {
			// traj:term / traj:bow - Trajectories with a bow named Terminator (3 arrows) or a plain bow
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.projectile.Trajectories.class).setEnabled(true);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.HandAura.class).setEnabled(false);
				mc.player.connection.sendCommand(id.endsWith("term")
					? "item replace entity @s weapon.mainhand with bow[custom_name=\"Terminator\"]"
					: "item replace entity @s weapon.mainhand with bow");
				mc.gui.setScreen(null);
			}
			mc.player.setXRot(-30f); // over the tall grass
			mc.player.xRotO = -30f;
		} else if (id.equals("tpaim")) {
			// Third Person Aim: shrunk player and the aim crosshair, third person from behind
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.camera.ThirdPersonAim.class).setEnabled(true);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.SelfAura.class).setEnabled(false);
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				mc.gui.setScreen(null);
			}
			if (ticks == 115) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			mc.player.setXRot(25f);
			mc.player.xRotO = 25f;
		} else if (id.startsWith("wall:")) {
			// wall:<style 1-4> - a laser wall in that design a few blocks ahead
			if (ticks == 1) {
				com.blixu.blixuaddons.client.render.LaserWallRenderer.devStyle = Integer.parseInt(id.substring(5));
				com.blixu.blixuaddons.client.render.LaserWallRenderer.devX = mc.player.getX() - 6;
				com.blixu.blixuaddons.client.render.LaserWallRenderer.devY = mc.player.getY() + 0.2;
				com.blixu.blixuaddons.client.render.LaserWallRenderer.devZ = mc.player.getZ() + 5;
				mc.gui.setScreen(null);
			}
			if (ticks == 118) com.blixu.blixuaddons.client.render.LaserWallRenderer.devStyle = 0;
			mc.player.setYRot(0f);
			mc.player.yRotO = 0f;
			mc.player.setXRot(5f);
			mc.player.xRotO = 5f;
		} else if (id.startsWith("drop:")) {
			// drop:<name> - the full-screen rare drop animation, shot 0.25 s in (where a Steve head used to show)
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.slayer.RareDropAlert.class).setEnabled(true);
				mc.gui.setScreen(null);
			}
			if (ticks == 105) ModuleManager.get(com.blixu.blixuaddons.client.module.impl.slayer.RareDropAlert.class)
				.test(id.substring(5).replace('_', ' '), com.blixu.blixuaddons.client.module.impl.slayer.RareDropAlert.Style.FULL);
		} else if (id.startsWith("cat:")) {
			// cat:front / cat:back - cat ears + tail only, third person from that side
			if (ticks == 1) {
				var co = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.class);
				co.setEnabled(true);
				co.hat.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Hat.NONE);
				co.wings.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Wings.NONE);
				co.catEars.set(true);
				co.catTail.set(true);
				co.catColor.set(0xFF1E1E23);
				co.catFur.set(0xFFF2F2F2);
				co.catInner.set(0xFFFFA8C8);
				co.material.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Material.MATTE);
				co.opacity.set(1.0);
				co.furDensity.set(Double.parseDouble(System.getProperty("blixu.furDensity", "0.5")));
				co.furLength.set(Double.parseDouble(System.getProperty("blixu.furLength", "1")));
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.class).setEnabled(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.SelfAura.class).setEnabled(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.camera.ThirdPersonAim.class).setEnabled(false);
				mc.options.setCameraType(id.endsWith("front") ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				// turn round for the back view, so its camera lands on the same open side as the front view's
				if (!id.endsWith("front")) mc.player.setYRot(mc.player.getYRot() + 180f);
				var cam = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.camera.CameraTweaks.class);
				cam.setEnabled(true);
				cam.distance.set(1.6);
				mc.gui.setScreen(null);
			}
			if (ticks == 2) {
				// clear plants and mobs around you so nothing stands between the camera and the cosmetics
				for (String plant : new String[] {"short_grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy"})
					mc.player.connection.sendCommand("fill ~-5 ~ ~-5 ~5 ~2 ~5 air replace minecraft:" + plant);
				mc.player.connection.sendCommand("kill @e[type=!player,distance=..12]");
			}
			mc.player.yRotO = mc.player.getYRot();
			if (ticks == 115) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			mc.player.setXRot(18f);
			mc.player.xRotO = 18f;
		} else if (id.startsWith("cust")) {
			// cust / cust:<part> - the Player Customizer, optionally with a part picked (camera zooms on it)
			if (ticks == 1) {
				var co = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.class);
				co.setEnabled(true);
				co.hat.set(com.blixu.blixuaddons.client.module.impl.cosmetic.Cosmetics.Hat.CLASSIC);
				co.catTail.set(true);
				co.catEars.set(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.FloatingRelics.class).setEnabled(true);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.player.SelfAura.class).setEnabled(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.camera.ThirdPersonAim.class).setEnabled(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.camera.CameraTweaks.class).setEnabled(false);
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.PlayerSpin.class).setEnabled(true); // must not spin in here
				mc.gui.setScreen(new ClickGuiScreen(true));
			}
			if (ticks == 40 && id.contains(":") && mc.gui.screen() instanceof ClickGuiScreen cs) cs.devSelect(id.substring(id.indexOf(':') + 1));
		} else if (id.startsWith("aa:")) {
			// aa:on / aa:off - same view, anti-aliasing toggled, for a pixel comparison
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.AntiAliasing.class).setEnabled(id.endsWith("on"));
				mc.gui.setScreen(null);
			}
			mc.player.setYRot(180f);
			mc.player.yRotO = 180f;
			mc.player.setXRot(10f);
			mc.player.xRotO = 10f;
		} else if (id.equals("aapair")) {
			// AA on at tick 110 (normal grab below), off right after, second grab two ticks later
			var aa = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.AntiAliasing.class);
			if (ticks == 1) {
				aa.setEnabled(true);
				mc.gui.setScreen(null);
			}
			if (ticks == 111) aa.setEnabled(false);
			if (ticks == 113) Screenshot.grab(mc.gameDirectory, "preview_aapair_off.png", mc.gameRenderer.mainRenderTarget(), 1, c -> {});
			mc.player.setXRot(10f);
			mc.player.xRotO = 10f;
		} else if (id.startsWith("cosmic:")) {
			// cosmic:<time>:<pitch> - Cosmic Sky on, camera held level-ish facing north
			String[] q = id.split(":");
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.CosmicSky.class).setEnabled(true);
				mc.player.connection.sendCommand("time set " + q[1]);
				mc.gui.setScreen(null);
			}
			mc.player.setYRot(180f);
			mc.player.yRotO = 180f;
			mc.player.setXRot(Float.parseFloat(q[2]));
			mc.player.xRotO = mc.player.getXRot();
		} else if (id.startsWith("aa:")) {
			// aa:on / aa:off - same view, anti-aliasing toggled, for a pixel comparison
			if (ticks == 1) {
				ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.AntiAliasing.class).setEnabled(id.endsWith("on"));
				mc.gui.setScreen(null);
			}
			mc.player.setYRot(180f);
			mc.player.yRotO = 180f;
			mc.player.setXRot(10f);
			mc.player.xRotO = 10f;
		} else if (id.equals("profit") || id.equals("profitinv")) {
			// profitinv: the same with your inventory open (hidden rows show crossed out, click hint)
			if (ticks == 1) {
				var pt = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.hud.ProfitTracker.class);
				pt.setEnabled(true);
				pt.devDemo();
				mc.gui.setScreen(null);
			}
			if (ticks == 40 && id.equals("profitinv")) mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
		} else if (id.equals("spin")) {
			if (ticks == 1) {
				var sp = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.cosmetic.PlayerSpin.class);
				sp.setEnabled(true);
				sp.crouchSpam.set(true);
			}
			if (ticks == 60) mc.gui.setScreen(new ClickGuiScreen(true));
		} else if (id.equals("sven")) {
			// the Slayers page on its Sven tab
			if (ticks == 60) {
				try {
					var tab = ClickGuiScreen.class.getDeclaredField("slayerTab");
					tab.setAccessible(true);
					tab.set(null, 2);
					ClickGuiScreen gui = new ClickGuiScreen();
					var f = ClickGuiScreen.class.getDeclaredField("category");
					f.setAccessible(true);
					f.set(gui, com.blixu.blixuaddons.client.module.Category.SLAYERS);
					mc.gui.setScreen(gui);
				} catch (ReflectiveOperationException ex) {
					BlixuAddons.LOGGER.warn("harness", ex);
				}
			}
		} else if (id.startsWith("cat_")) {
			// a category tab as it opens, e.g. cat_combat
			if (ticks == 60) {
				try {
					ClickGuiScreen gui = new ClickGuiScreen();
					var f = ClickGuiScreen.class.getDeclaredField("category");
					f.setAccessible(true);
					f.set(gui, com.blixu.blixuaddons.client.module.Category.valueOf(id.substring(4).toUpperCase(java.util.Locale.ROOT)));
					mc.gui.setScreen(gui);
				} catch (ReflectiveOperationException ex) {
					BlixuAddons.LOGGER.warn("harness", ex);
				}
			}
		} else if (id.equals("slayers")) {
			if (ticks == 60) {
				try {
					ClickGuiScreen gui = new ClickGuiScreen();
					var f = ClickGuiScreen.class.getDeclaredField("category");
					f.setAccessible(true);
					f.set(gui, com.blixu.blixuaddons.client.module.Category.SLAYERS);
					mc.gui.setScreen(gui);
				} catch (ReflectiveOperationException ex) {
					BlixuAddons.LOGGER.warn("harness", ex);
				}
			}
		} else if (id.equals("edithud")) {
			// click the sidebar's "Edit HUD layout" button where it is drawn, then report the screen
			if (ticks == 40) mc.gui.setScreen(new ClickGuiScreen());
			if (ticks == 70 && mc.gui.screen() instanceof ClickGuiScreen gui) {
				int w = Math.min(gui.width - 24, 560), h = Math.min(gui.height - 24, 340);
				float x0 = (gui.width - w) / 2f, y0 = (gui.height - h) / 2f;
				boolean footer = h - 47 - com.blixu.blixuaddons.client.module.Category.values().length * 19 >= 36 + 22;
				double cx = x0 + 7 + (118 - 14) / 2.0, cy = (footer ? y0 + h - 52 : y0 + h - 24) + 9;
				BlixuAddons.LOGGER.info("edithud: clicking {},{} on a {}x{} screen", cx, cy, gui.width, gui.height);
				var ev = new net.minecraft.client.input.MouseButtonEvent(cx, cy, new net.minecraft.client.input.MouseButtonInfo(0, 0));
				boolean handled = gui.mouseClicked(ev, false);
				gui.mouseReleased(ev);
				BlixuAddons.LOGGER.info("edithud: handled={} screen now {}", handled, mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName());
			}
			if (ticks == 100) BlixuAddons.LOGGER.info("edithud: a moment later the screen is {}", mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName());
		} else if (id.equals("hudgear")) {
			if (ticks == 60) mc.gui.setScreen(new ClickGuiScreen(ModuleManager.get(com.blixu.blixuaddons.client.module.impl.hud.ProfitTracker.class),
				new com.blixu.blixuaddons.client.gui.HudEditScreen(true)));
		} else if (id.equals("glowmenu")) {
			// previews with a strong, wide glow, to see the aura come through
			if (ticks == 50) {
				var mh = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.MobHighlight.class);
				var be = ModuleManager.get(com.blixu.blixuaddons.client.module.impl.world.BlockEsp.class);
				mh.look.strength.set(3.0);
				if (mh.look.radius != null) mh.look.radius.set(2.0);
				be.glowLook.strength.set(2.0);
				if (be.glowLook.radius != null) be.glowLook.radius.set(2.0);
			}
			if (ticks == 60) mc.gui.setScreen(new ClickGuiScreen());
		} else if (id.equals("menu")) {
			if (ticks == 60) mc.gui.setScreen(new ClickGuiScreen());
		} else if (ticks == 60) open(mc, id);
		if (ticks == 110) {
			Screenshot.grab(mc.gameDirectory, "preview_" + id.replace(':', '_') + ".png", mc.gameRenderer.mainRenderTarget(), 1, c -> BlixuAddons.LOGGER.info("shot {}", id));
		}
		if (ticks == 120 + (id.equals("aapair") ? 10 : 0)) {
			mc.gui.setScreen(null);
			ticks = 0;
			index++;
		}
	}

	private static void open(Minecraft mc, String id) {
		if (id.equals("editor")) {
			mc.gui.setScreen(new ClickGuiScreen(true));
			return;
		}
		if (id.equals("world_editor")) {
			mc.gui.setScreen(new ClickGuiScreen(false, true));
			return;
		}
		for (Module m : ModuleManager.all()) {
			if (!m.id().equals(id)) continue;
			try {
				ClickGuiScreen gui = new ClickGuiScreen();
				var f = ClickGuiScreen.class.getDeclaredField("category");
				f.setAccessible(true);
				f.set(gui, m.category());
				var q = ClickGuiScreen.class.getDeclaredField("search");
				q.setAccessible(true);
				q.set(gui, m.name());
				var e = ClickGuiScreen.class.getDeclaredField("expanded");
				e.setAccessible(true);
				e.set(gui, m);
				mc.gui.setScreen(gui);
			} catch (ReflectiveOperationException ex) {
				BlixuAddons.LOGGER.warn("harness", ex);
			}
		}
	}
}
