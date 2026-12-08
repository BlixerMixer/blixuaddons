package com.blixu.blixuaddons.client.module.impl.cosmetic;

import com.blixu.blixuaddons.client.module.Category;
import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.setting.BoolSetting;
import com.blixu.blixuaddons.client.module.setting.ColorSetting;
import com.blixu.blixuaddons.client.module.setting.EnumSetting;
import com.blixu.blixuaddons.client.module.setting.NumberSetting;
import com.blixu.blixuaddons.client.render.GeoBatch;
import com.blixu.blixuaddons.client.render.Mesh;
import com.blixu.blixuaddons.client.render.ParticlePool;
import com.blixu.blixuaddons.client.render.Shape;
import com.blixu.blixuaddons.client.render.WorldCtx;
import com.blixu.blixuaddons.client.style.Colors;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;

/**
 * Original 3D cosmetics drawn on your own character only: conical straw hats, wings, halo,
 * floating rings, shoulder crystals, a back ornament and a crown. All geometry is built
 * here from simple shapes (no copied models/textures) and is purely client-side —
 * hitbox, model and server state are untouched.
 */
public class Cosmetics extends Module {
	public enum Hat {
		NONE("None"), CLASSIC("Classic woven"), WIDE("Wide layered"), MINIMAL("Minimal geometric"), DECORATED("Decorated"), FANTASY("Fantasy rings"),
		KIPPAH("Kippah");
		public final String label;
		Hat(String l) { label = l; }
	}

	public enum Wings {
		NONE("None"), FEATHERED("Feathered"), ENERGY("Energy"), CRYSTAL("Crystal"), MECHANICAL("Mechanical"), MINIMAL("Minimal translucent"),
		DRAGON("Dragon membrane"), ANGEL("Angel"), PHOENIX("Phoenix"), BUTTERFLY("Butterfly");
		public final String label;
		Wings(String l) { label = l; }
	}

	public enum Material {
		MATTE("Matte"), GLOSSY("Glossy"), GLOW("Glowing"), GLASS("Glass");
		public final String label;
		Material(String l) { label = l; }
	}

	public final EnumSetting<Hat> hat = add(new EnumSetting<>("hat", "Hat", Hat.CLASSIC, h -> h.label));
	public final NumberSetting hatScale = add(new NumberSetting("hat_scale", "Hat scale", 1, 0.5, 2, 0.05));
	public final NumberSetting hatOffset = add(new NumberSetting("hat_offset", "Hat height offset", 0, -0.3, 0.5, 0.01));
	public final NumberSetting hatTilt = add(new NumberSetting("hat_tilt", "Hat tilt", 0, -30, 30, 1));
	public final EnumSetting<Wings> wings = add(new EnumSetting<>("wings", "Wings", Wings.NONE, w -> w.label));
	public final NumberSetting wingScale = add(new NumberSetting("wing_scale", "Wing scale", 1, 0.4, 2, 0.05));
	public final NumberSetting wingOffsetY = add(new NumberSetting("wing_offset_y", "Wing height offset", 0, -0.5, 0.5, 0.01));
	public final NumberSetting wingOffsetZ = add(new NumberSetting("wing_offset_z", "Wing back offset", 0, -0.3, 0.3, 0.01));
	public final NumberSetting wingSpread = add(new NumberSetting("wing_spread", "Wing spread angle", 25, 0, 70, 1));
	public final BoolSetting flap = add(new BoolSetting("flap", "Flap when moving / in air", true));
	public final BoolSetting halo = add(new BoolSetting("halo", "Halo", false));
	public final NumberSetting haloOffset = add(new NumberSetting("halo_offset", "Halo height offset", 0, -0.3, 0.5, 0.01).visibleWhen(halo::get));
	public final BoolSetting rings = add(new BoolSetting("rings", "Floating rings", false));
	public final BoolSetting shoulders = add(new BoolSetting("shoulders", "Shoulder ornaments", false));
	public final BoolSetting back = add(new BoolSetting("back", "Back ornament", false));
	public final BoolSetting crown = add(new BoolSetting("crown", "Decorative crown", false));
	public final NumberSetting crownOffset = add(new NumberSetting("crown_offset", "Crown height offset", 0, -0.3, 0.5, 0.01).visibleWhen(crown::get));
	public final BoolSetting catEars = add(new BoolSetting("cat_ears", "Cat ears", false));
	public final BoolSetting catTail = add(new BoolSetting("cat_tail", "Cat tail", false));
	public final ColorSetting catColor = add(new ColorSetting("cat_color", "Cat colour", 0x1E1E23).visibleWhen(() -> catEars.get() || catTail.get()));
	public final ColorSetting catFur = add(new ColorSetting("cat_fur", "Fur colour (tail tip, ear fur)", 0xF2F2F2).visibleWhen(() -> catEars.get() || catTail.get()));
	public final ColorSetting catInner = add(new ColorSetting("cat_inner", "Inner ear colour", 0xFFA8C8).visibleWhen(catEars::get));
	public final NumberSetting furAmount = add(new NumberSetting("fur_amount", "Fur amount", 1, 0, 2, 0.05).visibleWhen(() -> catEars.get() || catTail.get()));
	public final NumberSetting furDensity = add(new NumberSetting("fur_density", "Fur density", 0.5, 0.05, 1, 0.05).visibleWhen(() -> (catEars.get() || catTail.get()) && furAmount.getF() > 0.05f));
	public final NumberSetting furLength = add(new NumberSetting("fur_length", "Fur length", 1, 0.2, 3, 0.05).visibleWhen(() -> (catEars.get() || catTail.get()) && furAmount.getF() > 0.05f));
	public final NumberSetting earSize = add(new NumberSetting("ear_size", "Ear size", 1, 0.5, 2, 0.05).visibleWhen(catEars::get));
	public final NumberSetting earOffset = add(new NumberSetting("ear_offset", "Ear height offset", 0, -0.3, 0.5, 0.01).visibleWhen(catEars::get));
	public final NumberSetting tailLength = add(new NumberSetting("tail_length", "Tail length", 1, 0.4, 2, 0.05).visibleWhen(catTail::get));
	public final NumberSetting tailWidth = add(new NumberSetting("tail_width", "Tail thickness", 1, 0.4, 2.5, 0.05).visibleWhen(catTail::get));
	public final NumberSetting wiggle = add(new NumberSetting("tail_wiggle", "Wiggle amount", 1, 0, 2.5, 0.05).visibleWhen(catTail::get));
	public final NumberSetting wiggleSpeed = add(new NumberSetting("tail_wiggle_speed", "Wiggle speed", 1, 0.2, 3, 0.05).visibleWhen(catTail::get));
	public final NumberSetting accessoryScale = add(new NumberSetting("accessory_scale", "Accessory scale", 1, 0.5, 2, 0.05));

	public final ColorSetting primary = add(new ColorSetting("primary", "Primary colour", 0xD9B26B));
	public final ColorSetting secondary = add(new ColorSetting("secondary", "Secondary colour", 0x8A6A3A));
	public final ColorSetting accent = add(new ColorSetting("accent", "Accent colour", 0xD13BFF));
	public final EnumSetting<Material> material = add(new EnumSetting<>("material", "Material", Material.MATTE, m -> m.label));
	public final NumberSetting opacity = add(new NumberSetting("opacity", "Opacity", 1, 0.1, 1, 0.05));
	public final NumberSetting glow = add(new NumberSetting("glow", "Glow intensity", 0.3, 0, 1, 0.05));
	public final NumberSetting emissive = add(new NumberSetting("emissive", "Emissive brightness", 0.2, 0, 1, 0.05));
	public final BoolSetting particles = add(new BoolSetting("particles", "Sparkle particles", false));
	public final NumberSetting animSpeed = add(new NumberSetting("anim_speed", "Animation speed", 1, 0.1, 4, 0.05));
	public final BoolSetting idle = add(new BoolSetting("idle", "Idle animation", true));
	public final BoolSetting firstPerson = add(new BoolSetting("first_person", "Visible in first person (no headwear)", false));
	public final BoolSetting thirdPerson = add(new BoolSetting("third_person", "Visible in third person", true));

	private final Mesh[] hats = new Mesh[Hat.values().length];
	private final Mesh haloMesh = Mesh.ring(0.27f, 0.035f, 32, Mth.TWO_PI, false);
	private final Mesh ringMesh = Mesh.ring(0.55f, 0.025f, 40, Mth.TWO_PI, false);
	private final Mesh smallRing = Mesh.ring(0.2f, 0.018f, 24, Mth.TWO_PI, false);
	private final Mesh crystal = Mesh.bipyramid(6, 0.05f, 0.14f, 0.06f);
	private final Mesh backOrb = Mesh.bipyramid(8, 0.1f, 0.13f, 0.13f);
	private final Mesh spike = Mesh.bipyramid(4, 0.025f, 0.09f, 0.01f);
	private final Mesh star = Mesh.star(5, 0.06f, 0.025f, 0.02f);
	private final Mesh catEar = catEar(), catEarInner = catEarInner();
	private Mesh catEarFur = catEarFur(0.5f, 1f);
	private float earFurDensity = 0.5f, earFurLength = 1f;
	/** Next idle ear twitch (seconds of animation time) and which ear. */
	private float nextTwitch = 2f, twitchStart = -10f;
	private int twitchSide = 1;
	private final Quaternionf head = new Quaternionf(), body = new Quaternionf(), q = new Quaternionf(), cq = new Quaternionf();
	private final Vector3f v = new Vector3f();
	private final ParticlePool sparkles = new ParticlePool(300, ParticlePool.Kind.COSMETIC);
	private final Random random = new Random();
	private float flapPhase;

	public Cosmetics() {
		super("cosmetics", "3D Cosmetics",
			"Original straw hats, wings, halo, rings and ornaments on your own character.",
			Category.COSMETICS, "hat", false);
		hats[Hat.CLASSIC.ordinal()] = classicHat(24, 0.66f, 0.46f, true);
		hats[Hat.WIDE.ordinal()] = wideHat();
		hats[Hat.MINIMAL.ordinal()] = classicHat(6, 0.56f, 0.38f, false);
		hats[Hat.DECORATED.ordinal()] = decoratedHat();
		hats[Hat.FANTASY.ordinal()] = classicHat(20, 0.56f, 0.44f, true);
		hats[Hat.KIPPAH.ordinal()] = kippah();
	}

	// ------------------------------------------------------------------ hat meshes (original designs)

	/**
	 * Conical straw hat: 16 concentric bands on a slightly bell-shaped profile (about twice as
	 * wide as tall), alternating shades like overlapping leaf layers, 8 radial ribs and a chin
	 * strap. {@code woven = false} gives a plain low-poly cone.
	 */
	private static Mesh classicHat(int segs, float radius, float height, boolean woven) {
		Mesh m = new Mesh();
		int bands = woven ? 16 : 4;
		for (int b = 0; b < bands; b++) {
			float t0 = b / (float) bands, t1 = (b + 1) / (float) bands;
			float r0 = radius * (float) Math.pow(1 - t0, 0.92), r1 = radius * (float) Math.pow(1 - t1, 0.92);
			float y0 = height * t0, y1 = height * t1;
			float shade = woven ? (b % 2 == 0 ? 0.15f : 0.55f) : 0f;
			for (int i = 0; i < segs; i++) {
				float a0 = Mth.TWO_PI * i / segs, a1 = Mth.TWO_PI * (i + 1) / segs;
				float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
				float tv = woven ? shade + (i % 2) * 0.12f : t0;
				if (r1 < 0.001f) m.tri(0, y1, 0, c0 * r0, y0, s0 * r0, c1 * r0, y0, s1 * r0, 1, tv, tv);
				else m.quad(c0 * r0, y0, s0 * r0, c1 * r0, y0, s1 * r0, c1 * r1, y1, s1 * r1, c0 * r1, y1, s0 * r1, tv, tv, tv, tv);
				// underside of the brim band so it reads solid from below
				if (b == 0) m.tri(0, 0.01f, 0, c1 * r0, 0, s1 * r0, c0 * r0, 0, s0 * r0, 0, 0, 0);
			}
			if (woven && b % 2 == 1) {
				for (int i = 0; i < segs; i++) {
					float a0 = Mth.TWO_PI * i / segs, a1 = Mth.TWO_PI * (i + 1) / segs;
					m.edge(Mth.cos(a0) * r1, y1 + 0.003f, Mth.sin(a0) * r1, Mth.cos(a1) * r1, y1 + 0.003f, Mth.sin(a1) * r1);
				}
			}
		}
		int ribs = woven ? 8 : segs;
		for (int i = 0; i < ribs; i++) {
			float a = Mth.TWO_PI * i / ribs;
			m.edge(Mth.cos(a) * radius, 0.004f, Mth.sin(a) * radius, 0, height + 0.004f, 0);
		}
		// chin strap from the inner brim down under the chin
		m.edge(-0.24f, 0.02f, 0.02f, -0.05f, -0.52f, 0.2f).edge(0.24f, 0.02f, 0.02f, 0.05f, -0.52f, 0.2f).edge(-0.05f, -0.52f, 0.2f, 0.05f, -0.52f, 0.2f);
		return m;
	}

	/** Wide flat brim with a smaller raised crown on top. */
	private static Mesh wideHat() {
		Mesh m = new Mesh();
		Mesh.addCone(m, 20, 0.82f, 0.34f, 0.1f, 0, true);
		Mesh.addCone(m, 20, 0.34f, 0f, 0.3f, 0.1f, false);
		return m;
	}

	/**
	 * Kippah: a shallow round cap on the crown of the head, sewn from six panels (alternating shade)
	 * with a stitched rim. It sits a little into the top of the head so it reads as worn, not floating.
	 */
	private static Mesh kippah() {
		Mesh m = new Mesh();
		int segs = 24, rings = 5, panels = 6;
		float radius = 0.21f, height = 0.07f, base = -0.025f;
		for (int k = 0; k < rings; k++) {
			float p0 = Mth.HALF_PI * k / rings, p1 = Mth.HALF_PI * (k + 1) / rings;
			float r0 = radius * Mth.cos(p0), r1 = radius * Mth.cos(p1);
			float y0 = base + height * Mth.sin(p0), y1 = base + height * Mth.sin(p1);
			for (int i = 0; i < segs; i++) {
				float a0 = Mth.TWO_PI * i / segs, a1 = Mth.TWO_PI * (i + 1) / segs;
				float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
				float tv = (i * panels / segs) % 2 == 0 ? 0.25f : 0.6f;
				if (r1 < 0.001f) m.tri(0, y1, 0, c0 * r0, y0, s0 * r0, c1 * r0, y0, s1 * r0, tv, tv, tv);
				else m.quad(c0 * r0, y0, s0 * r0, c1 * r0, y0, s1 * r0, c1 * r1, y1, s1 * r1, c0 * r1, y1, s0 * r1, tv, tv, tv, tv);
			}
		}
		// panel seams from the rim to the top, and the stitched rim
		for (int i = 0; i < panels; i++) {
			float a = Mth.TWO_PI * i / panels;
			float px = Mth.cos(a), pz = Mth.sin(a);
			for (int k = 0; k < rings; k++) {
				float p0 = Mth.HALF_PI * k / rings, p1 = Mth.HALF_PI * (k + 1) / rings;
				m.edge(px * radius * Mth.cos(p0), base + height * Mth.sin(p0) + 0.002f, pz * radius * Mth.cos(p0),
					px * radius * Mth.cos(p1), base + height * Mth.sin(p1) + 0.002f, pz * radius * Mth.cos(p1));
			}
		}
		for (int i = 0; i < segs; i++) {
			float a0 = Mth.TWO_PI * i / segs, a1 = Mth.TWO_PI * (i + 1) / segs;
			m.edge(Mth.cos(a0) * radius, base + 0.003f, Mth.sin(a0) * radius, Mth.cos(a1) * radius, base + 0.003f, Mth.sin(a1) * radius);
		}
		return m;
	}

	// ------------------------------------------------------------------ cat ears + tail

	// Ear wedge: a 4-sided pyramid on a flat base, front face leaning back so the ear points up and a
	// little backward. Base 0.17 wide, 0.09 deep, 0.19 tall; +Z is the front (the way you face).
	private static final float EAR_W = 0.085f, EAR_D = 0.045f, EAR_H = 0.19f;

	private static Mesh catEar() {
		Mesh m = new Mesh();
		float w = EAR_W, d = EAR_D, h = EAR_H, tz = -d * 0.4f;
		m.tri(-w, 0, d, w, 0, d, 0, h, tz, 0, 0, 1);    // front
		m.tri(w, 0, -d, -w, 0, -d, 0, h, tz, 0, 0, 1);  // back
		m.tri(w, 0, d, w, 0, -d, 0, h, tz, 0, 0, 1);    // outer sides
		m.tri(-w, 0, -d, -w, 0, d, 0, h, tz, 0, 0, 1);
		m.quad(-w, 0, d, -w, 0, -d, w, 0, -d, w, 0, d, 0, 0, 0, 0); // base
		return m;
	}

	/** A point on the ear's front face: u -1..1 across the base, v 0 (base) .. 1 (tip), lifted slightly off it. */
	private static float[] earFront(float u, float v, float lift) {
		float w = EAR_W, d = EAR_D, h = EAR_H, tz = -d * 0.4f;
		return new float[] {u * w * (1 - v), h * v, d + (tz - d) * v + lift};
	}

	/**
	 * The fur on the ear's front: a pale panel filling most of the face, and tufts of long fur that stick
	 * out of it from the base and along both edges, like the fluffy ears of a real cat.
	 */
	private static Mesh catEarFur(float density, float length) {
		Mesh m = new Mesh();
		float[] a = earFront(-0.86f, 0.03f, 0.003f), b = earFront(0.86f, 0.03f, 0.003f), c = earFront(0f, 0.86f, 0.003f);
		m.tri(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], 1, 1, 1);
		java.util.Random rnd = new java.util.Random(7);
		// tufts along the base, sticking forward and up (count from density, reach from length)
		int base = Math.max(2, Math.round(14 * density));
		float halfW = 0.9f / base;
		for (int i = 0; i < base; i++) {
			float u = base == 1 ? 0 : -0.8f + 1.6f * i / (base - 1);
			float reach = (0.3f + rnd.nextFloat() * 0.12f) * length;
			float[] p0 = earFront(u - halfW, 0.02f, 0.006f), p1 = earFront(u + halfW, 0.02f, 0.006f),
				tip = earFront(u * 0.85f + (rnd.nextFloat() - 0.5f) * 0.1f, Math.min(0.95f, reach), 0.03f * length);
			m.tri(p0[0], p0[1], p0[2], p1[0], p1[1], p1[2], tip[0], tip[1], tip[2], 1, 1, 0.8f);
		}
		// tufts along both edges, leaning in toward the middle
		int edge = Math.max(1, Math.round(8 * density));
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < edge; i++) {
				float v = 0.08f + 0.66f * i / Math.max(1, edge - 1);
				float[] p0 = earFront(side * 0.92f, v, 0.006f), p1 = earFront(side * 0.92f, Math.min(0.95f, v + 0.12f), 0.006f),
					tip = earFront(side * (0.92f - 0.57f * length), Math.min(0.97f, v + 0.2f * length), 0.022f * length);
				m.tri(p0[0], p0[1], p0[2], p1[0], p1[1], p1[2], tip[0], tip[1], tip[2], 1, 1, 0.8f);
			}
		}
		return m;
	}

	/** The pink inner core, in the middle of the fur panel. */
	private static Mesh catEarInner() {
		Mesh m = new Mesh();
		float[] a = earFront(-0.42f, 0.16f, 0.008f), b = earFront(0.42f, 0.16f, 0.008f), c = earFront(0f, 0.62f, 0.008f);
		m.tri(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], 0, 0, 1);
		return m;
	}

	/** Two cat ears on top of the head, tilted outward, with an occasional idle twitch. */
	private void drawCatEars(WorldCtx ctx, GeoBatch faces, double px, double neckY, double pz, float time,
							 int ca, int cb, float op, float shade, int edge) {
		float s = accessoryScale.getF() * earSize.getF();
		if (idle.get() && time > nextTwitch) {
			twitchStart = time;
			twitchSide = random.nextBoolean() ? 1 : -1;
			nextTwitch = time + 2.5f + random.nextFloat() * 4f;
		}
		float tw = time - twitchStart;
		float twitch = tw >= 0 && tw < 0.35f ? Mth.sin(tw / 0.35f * Mth.PI) * 0.45f : 0f;
		int inner = Colors.withAlpha(catInner.argb(), op);
		int fur = Colors.withAlpha(catColor.argb(), op), furDark = Colors.withAlpha(Colors.scale(catColor.argb() | 0xFF000000, 0.75f), op);
		int pale = Colors.withAlpha(catFur.argb(), op), paleShade = Colors.withAlpha(Colors.scale(catFur.argb() | 0xFF000000, 0.82f), op);
		boolean furry = furAmount.getF() > 0.05f;
		if (furDensity.getF() != earFurDensity || furLength.getF() != earFurLength) {
			earFurDensity = furDensity.getF();
			earFurLength = furLength.getF();
			catEarFur = catEarFur(earFurDensity, earFurLength); // only when the sliders move
		}
		head.transform(v.set(0, 0.5f + earOffset.getF(), 0));
		com.blixu.blixuaddons.client.feature.CosmeticParts.report("ears", "Cat Ears", px + v.x, neckY + v.y, pz + v.z, 0.25f * s);
		for (int side = -1; side <= 1; side += 2) {
			head.transform(v.set(side * 0.15f * s, 0.43f + earOffset.getF(), 0.02f * s));
			q.set(head).rotateZ(-side * 0.28f).rotateX(side == twitchSide ? -twitch : 0f);
			catEar.draw(ctx, faces, px + v.x, neckY + v.y, pz + v.z, q, s, furDark, fur, shade, 0, 0);
			if (furry) catEarFur.draw(ctx, faces, px + v.x, neckY + v.y, pz + v.z, q, s, paleShade, pale, shade * 0.6f, 0, 0);
			catEarInner.draw(ctx, faces, px + v.x, neckY + v.y, pz + v.z, q, s, inner, inner, shade * 0.4f, 0, 0);
		}
	}

	private static final int TAIL_SEGMENTS = 26, TAIL_SIDES = 14;
	// centreline (world) and radius per ring, reused every frame
	private final double[] tx = new double[TAIL_SEGMENTS + 1], ty = new double[TAIL_SEGMENTS + 1], tz = new double[TAIL_SEGMENTS + 1];
	private final float[] tr = new float[TAIL_SEGMENTS + 1];
	private final Vector3f tT = new Vector3f(), tN = new Vector3f(), tB = new Vector3f(), tTmp = new Vector3f();
	// two rolling rings (x, y, z camera-relative, light) for the body and for the fluffy outer coat
	private final float[][] ring = new float[2][TAIL_SIDES * 4], coat = new float[2][TAIL_SIDES * 4], coat2 = new float[2][TAIL_SIDES * 4];
	// outward direction per side of the current ring (x, y, z), for the fur tufts
	private final float[] ringN = new float[TAIL_SIDES * 3];
	private static final Vector3f TAIL_LIGHT = new Vector3f(0.35f, 1f, 0.25f).normalize();

	/** Stable 0..1 noise per (ring, side): the tufts of the fur. */
	private static float tuft(int a, int b) {
		int h = a * 73856093 ^ b * 19349663;
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		h ^= h >>> 15;
		return (h & 0xFFFF) / 65535f;
	}

	/**
	 * A fluffy cat tail: a fat brush that swells toward the middle and ends in a round tip, its surface
	 * broken into tufts, wrapped in a translucent outer coat of longer fur. It leaves the lower back
	 * backward and a little down, then curls up; a wave runs from base to tip (faster and wider while
	 * you move). Cat colour, turning into the fur colour over the last fifth like a white-tipped tail.
	 * Rings follow the curve by parallel transport so the tube never twists; lit from above.
	 */
	private void drawCatTail(WorldCtx ctx, GeoBatch faces, double px, double neckY, double pz, float time, boolean moving,
							 int ca, int cb, float op) {
		float s = accessoryScale.getF(), len = tailLength.getF() * s, thick = tailWidth.getF() * s, furK = furAmount.getF();
		float speed = (moving ? 6f : 3f) * wiggleSpeed.getF();
		float amp = (moving ? 0.2f : 0.13f) * wiggle.getF() * (idle.get() || moving ? 1f : 0.35f);
		int body0 = catColor.argb() | 0xFF000000, tip = catFur.argb() | 0xFF000000;
		int n = TAIL_SEGMENTS;
		for (int i = 0; i <= n; i++) {
			float t = i / (float) n;
			float wave = Mth.sin(time * speed - t * 4.2f);
			float flick = Mth.sin(time * speed * 1.7f - t * 6f) * t * t * 0.35f;
			float x = (wave * t + flick) * amp * len;
			float y = -0.74f + (-0.08f * t + 0.62f * t * t) * len + Mth.cos(time * speed * 0.5f - t * 3f) * 0.025f * t * wiggle.getF() * len;
			float z = -0.14f - 0.5f * t * len + 0.18f * t * t * t * len;
			body.transform(v.set(x, y, z));
			tx[i] = px + v.x; ty[i] = neckY + v.y; tz[i] = pz + v.z;
			// brush profile: narrow at the root, fattest past the middle, a round dome at the tip
			float r = (0.045f + 0.05f * Mth.sin(Mth.PI * Math.min(1f, t * 1.15f) * 0.9f)) * thick;
			if (t < 0.08f) r *= 0.75f + 0.25f * t / 0.08f;
			if (t > 0.86f) { float e = (t - 0.86f) / 0.14f; r *= Mth.sqrt(Math.max(0f, 1f - e * e)); }
			tr[i] = r;
		}
		report("tail", "Cat Tail", tx[n / 2], ty[n / 2], tz[n / 2], 0.32f * len);
		tangent(0);
		tN.set(0, 1, 0);
		if (Math.abs(tT.dot(tN)) > 0.9f) tN.set(1, 0, 0);
		tN.sub(tTmp.set(tT).mul(tT.dot(tN))).normalize();
		float k = ctx.k();
		for (int i = 0; i <= n; i++) {
			tangent(i);
			tN.sub(tTmp.set(tT).mul(tT.dot(tN))).normalize();
			tB.set(tT).cross(tN);
			float[] cur = ring[i & 1], cc = coat[i & 1], cc2 = coat2[i & 1];
			float cxr = ctx.rx(tx[i]), cyr = ctx.ry(ty[i]), czr = ctx.rz(tz[i]);
			for (int j = 0; j < TAIL_SIDES; j++) {
				float a = Mth.TWO_PI * j / TAIL_SIDES, ca2 = Mth.cos(a), sa = Mth.sin(a);
				float nx = tN.x * ca2 + tB.x * sa, ny = tN.y * ca2 + tB.y * sa, nz = tN.z * ca2 + tB.z * sa;
				float light = 0.5f + 0.5f * Math.max(0f, nx * TAIL_LIGHT.x + ny * TAIL_LIGHT.y + nz * TAIL_LIGHT.z);
				ringN[j * 3] = nx; ringN[j * 3 + 1] = ny; ringN[j * 3 + 2] = nz;
				// tufted body: each vertex pushed in or out a little, steady (not flickering) per tuft
				float rb = tr[i] * k * (1f + furK * 0.22f * (tuft(i, j) - 0.5f));
				cur[j * 4] = cxr + nx * rb; cur[j * 4 + 1] = cyr + ny * rb; cur[j * 4 + 2] = czr + nz * rb; cur[j * 4 + 3] = light;
				// outer coat: longer, spikier fur around the body
				float rc = tr[i] * k * (1.12f + furK * 0.38f * tuft(i * 7 + 3, j * 5 + 1));
				cc[j * 4] = cxr + nx * rc; cc[j * 4 + 1] = cyr + ny * rc; cc[j * 4 + 2] = czr + nz * rc; cc[j * 4 + 3] = light;
				// a second, wider shell of the textured coat: the fur strands read as depth, not as one surface
				float rc2 = tr[i] * k * (1.2f + furK * 0.3f * furLength.getF());
				cc2[j * 4] = cxr + nx * rc2; cc2[j * 4 + 1] = cyr + ny * rc2; cc2[j * 4 + 2] = czr + nz * rc2; cc2[j * 4 + 3] = light;
			}
			if (i == 0) continue;
			float[] prev = ring[(i - 1) & 1], pc = coat[(i - 1) & 1], pc2 = coat2[(i - 1) & 1];
			// fur texture coordinates: around the tail (u, twice per turn) and along it (v, strands follow the length)
			int vr = (i - 1) % RINGS_PER_TILE;
			float v0 = vr / (float) RINGS_PER_TILE, v1 = (vr + 1) / (float) RINGS_PER_TILE;
			int vr2 = (i + 2) % RINGS_PER_TILE; // outer shell: shifted so its strands don't line up with the inner one
			float w0 = vr2 / (float) RINGS_PER_TILE, w1 = (vr2 + 1) / (float) RINGS_PER_TILE;
			float t0 = (i - 1) / (float) n, t1 = i / (float) n;
			int c0 = Colors.lerp(body0, tip, Mth.clamp((t0 - 0.74f) / 0.14f, 0f, 1f)), c1 = Colors.lerp(body0, tip, Mth.clamp((t1 - 0.74f) / 0.14f, 0f, 1f));
			for (int j = 0; j < TAIL_SIDES; j++) {
				int j2 = (j + 1) % TAIL_SIDES;
				// two texture repeats around the tail: each repeat spans SIDES_PER_TILE quads
				float u0 = (j % SIDES_PER_TILE) / (float) SIDES_PER_TILE, u1 = (j % SIDES_PER_TILE + 1) / (float) SIDES_PER_TILE;
				furQuad(com.blixu.blixuaddons.client.render.FurRenderer.BODY, prev, cur, j, j2, u0, u1, v0, v1,
					shadeFur(c0, prev[j * 4 + 3], op), shadeFur(c1, cur[j * 4 + 3], op), shadeFur(c1, cur[j2 * 4 + 3], op), shadeFur(c0, prev[j2 * 4 + 3], op));
				if (furK > 0.05f && tuft(i * 17 + 3, j * 29 + 5) < furDensity.getF()) {
					// a tuft of fur growing out of this patch: a thin blade from the ring before to this one,
					// its point pushed outward and swept toward the tip like brushed fur; longer toward the
					// end, where the tail turns into a white brush
					float len2 = tr[i] * k * furK * furLength.getF() * (0.55f + 0.9f * tuft(i * 13 + 5, j * 3 + 2)) * (0.8f + 0.7f * t1);
					float sway = (tuft(i * 3 + 1, j * 11 + 7) - 0.5f) * 0.6f;
					float nx = ringN[j * 3], ny = ringN[j * 3 + 1], nz = ringN[j * 3 + 2];
					float bx = tB.x * sway, by = tB.y * sway, bz = tB.z * sway;
					float mx = (prev[j * 4] + cur[j * 4]) * 0.5f, my = (prev[j * 4 + 1] + cur[j * 4 + 1]) * 0.5f, mz = (prev[j * 4 + 2] + cur[j * 4 + 2]) * 0.5f;
					float px2 = mx + (nx + tT.x * 0.9f + bx) * len2, py2 = my + (ny + tT.y * 0.9f + by) * len2, pz2 = mz + (nz + tT.z * 0.9f + bz) * len2;
					// tips fade out, so the blades read as soft wisps over the textured fur instead of hard spikes
						int cRoot = shadeFur(c0, prev[j * 4 + 3], op), cTip = shadeFur(Colors.lerp(c1, tip, 0.15f), cur[j * 4 + 3] * 1.1f, op * 0.12f);
					faces.tri(prev[j * 4], prev[j * 4 + 1], prev[j * 4 + 2], cur[j2 * 4], cur[j2 * 4 + 1], cur[j2 * 4 + 2], px2, py2, pz2, cRoot, cRoot, cTip);
					faces.tri(cur[j * 4], cur[j * 4 + 1], cur[j * 4 + 2], prev[j2 * 4], prev[j2 * 4 + 1], prev[j2 * 4 + 2], px2, py2, pz2, cRoot, cRoot, cTip);
				}
				if (furK > 0.05f) {
					// textured coat: see-through strands (the texture's alpha) in two shells, the outer one fainter
					float ca3 = op * Math.min(1f, 0.75f * furK), ca4 = op * Math.min(1f, 0.5f * furK);
					furQuad(com.blixu.blixuaddons.client.render.FurRenderer.COAT, pc, cc, j, j2, u0, u1, v0, v1,
						shadeFur(c0, pc[j * 4 + 3], ca3), shadeFur(c1, cc[j * 4 + 3], ca3), shadeFur(c1, cc[j2 * 4 + 3], ca3), shadeFur(c0, pc[j2 * 4 + 3], ca3));
					furQuad(com.blixu.blixuaddons.client.render.FurRenderer.COAT, pc2, cc2, j, j2, u1, u0, w0, w1,
						shadeFur(c0, pc2[j * 4 + 3], ca4), shadeFur(c1, cc2[j * 4 + 3], ca4), shadeFur(c1, cc2[j2 * 4 + 3], ca4), shadeFur(c0, pc2[j2 * 4 + 3], ca4));
				}
			}
		}
	}

	/** Fur texture tiling: rings per repeat along the tail, quads per repeat around it (TAIL_SIDES / 2). */
	private static final int RINGS_PER_TILE = 5, SIDES_PER_TILE = TAIL_SIDES / 2;

	/** One textured quad between ring {@code a} (earlier) and ring {@code b}, sides j..j2. */
	private void furQuad(int layer, float[] a, float[] b, int j, int j2, float u0, float u1, float v0, float v1, int ca0, int cb0, int cb1, int ca1) {
		float nx = ringN[j * 3], ny = ringN[j * 3 + 1], nz = ringN[j * 3 + 2];
		float ua = com.blixu.blixuaddons.client.render.FurRenderer.tileU(layer, u0), ub = com.blixu.blixuaddons.client.render.FurRenderer.tileU(layer, u1);
		com.blixu.blixuaddons.client.render.FurRenderer.vertex(a[j * 4], a[j * 4 + 1], a[j * 4 + 2], ua, v0, ca0, nx, ny, nz);
		com.blixu.blixuaddons.client.render.FurRenderer.vertex(b[j * 4], b[j * 4 + 1], b[j * 4 + 2], ua, v1, cb0, nx, ny, nz);
		com.blixu.blixuaddons.client.render.FurRenderer.vertex(b[j2 * 4], b[j2 * 4 + 1], b[j2 * 4 + 2], ub, v1, cb1, nx, ny, nz);
		com.blixu.blixuaddons.client.render.FurRenderer.vertex(a[j2 * 4], a[j2 * 4 + 1], a[j2 * 4 + 2], ub, v0, ca1, nx, ny, nz);
	}

	private static void report(String id, String label, double x, double y, double z, float r) {
		com.blixu.blixuaddons.client.feature.CosmeticParts.report(id, label, x, y, z, r);
	}

	/** Direction of the tail at ring i (central difference), into tT. */
	private void tangent(int i) {
		int a = Math.max(0, i - 1), b = Math.min(TAIL_SEGMENTS, i + 1);
		tT.set((float) (tx[b] - tx[a]), (float) (ty[b] - ty[a]), (float) (tz[b] - tz[a]));
		if (tT.lengthSquared() < 1e-10f) tT.set(0, 0, -1);
		tT.normalize();
	}

	private static int shadeFur(int c, float light, float op) {
		return Colors.withAlpha(Colors.scale(c, 0.55f + 0.6f * light), op);
	}

	/** Classic cone with a zig-zag geometric band. */
	private static Mesh decoratedHat() {
		Mesh m = classicHat(20, 0.62f, 0.42f, true);
		int teeth = 16;
		float r0 = 0.62f * 0.6f, r1 = 0.62f * 0.46f, y0 = 0.42f * 0.38f, y1 = 0.42f * 0.52f;
		for (int i = 0; i < teeth; i++) {
			float a0 = Mth.TWO_PI * i / teeth, am = Mth.TWO_PI * (i + 0.5f) / teeth, a1 = Mth.TWO_PI * (i + 1) / teeth;
			float lift = 0.006f;
			m.tri(Mth.cos(a0) * r0, y0 + lift, Mth.sin(a0) * r0, Mth.cos(am) * r1, y1 + lift, Mth.sin(am) * r1, Mth.cos(a1) * r0, y0 + lift, Mth.sin(a1) * r0, 1, 1, 1);
		}
		return m;
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void onWorldRender(WorldCtx ctx) {
		LocalPlayer p = ctx.mc.player;
		if (p == null) return;
		sparkles.update(ctx.dt);
		boolean fp = ctx.mc.options.getCameraType().isFirstPerson();
		if (fp ? !firstPerson.get() : !thirdPerson.get()) return;
		if (p.isInvisible() || p.isSleeping()) return;

		float pt = ctx.partialTick;
		double px = Mth.lerp(pt, p.xo, p.getX()), py = Mth.lerp(pt, p.yo, p.getY()), pz = Mth.lerp(pt, p.zo, p.getZ());
		float bodyYaw = PlayerSpin.bodyYaw(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot)) * Mth.DEG_TO_RAD;
		float headYaw = Mth.rotLerp(pt, p.yHeadRotO, p.yHeadRot) * Mth.DEG_TO_RAD;
		var spin = PlayerSpin.showing();
		if (spin != null && spin.spinHead.get()) headYaw = bodyYaw;
		float pitch = p.getXRot(pt) * Mth.DEG_TO_RAD;
		boolean crouch = PlayerSpin.crouching(p.getPose() == Pose.CROUCHING);
		float time = ctx.time * animSpeed.getF();

		body.identity().rotateY(-bodyYaw);
		if (crouch) body.rotateX(0.5f);
		head.identity().rotateY(-headYaw).rotateX(pitch);
		double neckY = py + (crouch ? 1.12 : 1.5);
		// shrink with your model (Third Person Aim), scaled around your feet
		float size = com.blixu.blixuaddons.client.module.impl.camera.ThirdPersonAim.selfScale();
		if (size != 1f) ctx.pushScale(px, py, pz, size);

		Material mat = material.get();
		GeoBatch faces = mat == Material.GLOW ? ctx.glow : ctx.fill;
		float op = opacity.getF() * (mat == Material.GLASS ? 0.45f : 1f);
		float bright = 1f + emissive.getF() * 0.6f;
		int ca = Colors.withAlpha(Colors.scale(primary.argb(), bright), op);
		int cb = Colors.withAlpha(Colors.scale(secondary.argb(), bright), op);
		int edge = mat == Material.MATTE ? Colors.withAlpha(Colors.scale(secondary.argb(), 0.7f), op)
			: Colors.withAlpha(Colors.lerp(accent.argb(), 0xFFFFFFFF, mat == Material.GLOSSY ? 0.6f : 0.2f), op);
		float shade = mat == Material.GLOW ? 0f : mat == Material.GLOSSY ? 1f : 0.8f;

		// Headwear (never in first person: it would sit on the camera)
		if (!fp) {
			Hat h = hat.get();
			if (h != Hat.NONE) {
				q.set(head).rotateZ(hatTilt.getF() * Mth.DEG_TO_RAD);
				head.transform(v.set(0, 0.42f + hatOffset.getF(), 0));
				double hx = px + v.x, hy = neckY + v.y, hz = pz + v.z;
				hats[h.ordinal()].draw(ctx, faces, hx, hy, hz, q, hatScale.getF(), cb, ca, shade, edge, 1.5f);
				com.blixu.blixuaddons.client.feature.CosmeticParts.report("hat", "Hat", hx, hy + 0.15 * hatScale.getF(), hz, 0.42f * hatScale.getF());
				if (h == Hat.FANTASY) {
					for (int i = 0; i < 2; i++) {
						q.set(head).rotateY(time * (i == 0 ? 1.2f : -0.8f)).rotateX(0.25f * (i == 0 ? 1 : -1));
						head.transform(v.set(0, 0.42f + hatOffset.getF() + (0.48f + i * 0.12f + (idle.get() ? Mth.sin(time * 2 + i) * 0.03f : 0)) * hatScale.getF(), 0));
						smallRing.draw(ctx, ctx.glow, px + v.x, neckY + v.y, pz + v.z, q, hatScale.getF() * (1.1f - i * 0.3f),
							Colors.withAlpha(accent.argb(), op), Colors.withAlpha(0xFFFFFFFF, op * 0.8f), 0, 0, 0);
					}
					head.transform(v.set(0, 0.42f + hatOffset.getF() + 0.43f * hatScale.getF(), 0));
					q.set(head).rotateY(time * 1.5f).rotateX(Mth.HALF_PI);
					star.draw(ctx, ctx.glow, px + v.x, neckY + v.y, pz + v.z, q, hatScale.getF(), Colors.withAlpha(accent.argb(), op), 0xFFFFFFFF, 0, 0, 0);
				}
			}
			if (crown.get()) {
				float s = accessoryScale.getF();
				head.transform(v.set(0, 0.55f + crownOffset.getF(), 0));
				com.blixu.blixuaddons.client.feature.CosmeticParts.report("crown", "Crown", px + v.x, neckY + v.y, pz + v.z, 0.3f * s);
				for (int i = 0; i < 8; i++) {
					float a = Mth.TWO_PI * i / 8;
					head.transform(v.set(Mth.cos(a) * 0.24f * s, 0.5f + crownOffset.getF(), Mth.sin(a) * 0.24f * s));
					q.set(head);
					spike.draw(ctx, faces, px + v.x, neckY + v.y, pz + v.z, q, s, cb, Colors.withAlpha(accent.argb(), op), shade, 0, 0);
				}
			}
			if (catEars.get()) drawCatEars(ctx, faces, px, neckY, pz, time, ca, cb, op, shade, edge);
			if (halo.get()) {
				float bob = idle.get() ? Mth.sin(time * 2f) * 0.03f : 0;
				q.identity().rotateY(-headYaw + time * 0.5f);
				double hy = neckY + 0.78 + bob + haloOffset.getF();
				haloMesh.draw(ctx, ctx.glow, px, hy, pz, q, accessoryScale.getF(), Colors.withAlpha(accent.argb(), op), Colors.withAlpha(0xFFFFFFFF, op), 0, 0, 0);
				com.blixu.blixuaddons.client.feature.CosmeticParts.report("halo", "Halo", px, hy, pz, 0.3f * accessoryScale.getF());
				if (glow.getF() > 0) ctx.billboard(ctx.glow, px, hy, pz, 0.45f * accessoryScale.getF(), 0, Colors.withAlpha(accent.argb(), 0.25f * glow.getF()), Shape.SOFT);
			}
		}

		if (rings.get()) {
			com.blixu.blixuaddons.client.feature.CosmeticParts.report("rings", "Floating Rings", px + 0.55 * accessoryScale.getF(), py + 1.05, pz, 0.25f, px, py + 1.05, pz);
			for (int i = 0; i < 2; i++) {
				q.identity().rotateY(time * (i == 0 ? 0.8f : -0.6f)).rotateX(0.35f * (i == 0 ? 1 : -1)).rotateZ(0.2f * i);
				double ry = py + 0.9 + i * 0.35 + (idle.get() ? Mth.sin(time * 1.5f + i) * 0.04 : 0);
				ringMesh.draw(ctx, ctx.glow, px, ry, pz, q, accessoryScale.getF() * (1f - i * 0.15f), Colors.withAlpha(accent.argb(), op * 0.85f),
					Colors.withAlpha(primary.argb(), op * 0.85f), 0, 0, 0);
			}
		}
		if (shoulders.get()) {
			for (int side = -1; side <= 1; side += 2) {
				body.transform(v.set(side * 0.42f, crouch ? -0.2f : -0.02f, 0));
				q.set(body).rotateY(time * 1.5f * side);
				double sy = neckY + v.y + (idle.get() ? Mth.sin(time * 2f + side) * 0.02 : 0) + 0.06;
				crystal.draw(ctx, faces, px + v.x, sy, pz + v.z, q, accessoryScale.getF(), cb, Colors.withAlpha(accent.argb(), op), shade, edge, 1.2f);
				com.blixu.blixuaddons.client.feature.CosmeticParts.report("shoulders", "Shoulder Crystal", px + v.x, sy, pz + v.z, 0.16f * accessoryScale.getF());
			}
		}
		if (back.get()) {
			body.transform(v.set(0, -0.35f, -0.48f));
			q.identity().rotateY(time).rotateX(time * 0.6f);
			double by = neckY + v.y + (idle.get() ? Mth.sin(time * 1.8f) * 0.06 : 0);
			backOrb.draw(ctx, faces, px + v.x, by, pz + v.z, q, accessoryScale.getF(), Colors.withAlpha(accent.argb(), op), ca, shade, edge, 1.2f);
			com.blixu.blixuaddons.client.feature.CosmeticParts.report("back", "Back Ornament", px + v.x, by, pz + v.z, 0.2f * accessoryScale.getF());
			if (glow.getF() > 0) ctx.billboard(ctx.glow, px + v.x, by, pz + v.z, 0.35f * accessoryScale.getF(), 0, Colors.withAlpha(accent.argb(), 0.3f * glow.getF()), Shape.SOFT);
		}

		if (catTail.get()) {
			boolean movingTail = p.getDeltaMovement().horizontalDistanceSqr() > 0.003;
			drawCatTail(ctx, faces, px, neckY, pz, time, movingTail, ca, cb, op);
		}

		Wings w = wings.get();
		if (w != Wings.NONE) {
			boolean moving = p.getDeltaMovement().horizontalDistanceSqr() > 0.003 || !p.onGround();
			float speed = flap.get() && moving ? (p.onGround() ? 5f : 9f) : (idle.get() ? 1.6f : 0f);
			flapPhase += ctx.dt * speed * animSpeed.getF();
			float amp = flap.get() && !p.onGround() ? 0.55f : 0.18f;
			float flapAngle = Mth.sin(flapPhase) * amp;
			body.transform(v.set(0, -0.2f + wingOffsetY.getF(), -0.18f - wingOffsetZ.getF()));
			double ax = px + v.x, ay = neckY + v.y, az = pz + v.z;
			for (int side = -1; side <= 1; side += 2) drawWing(ctx, w, ax, ay, az, side, flapAngle, op, time);
			for (int side = -1; side <= 1; side += 2) {
				body.transform(v.set(side * 0.55f * wingScale.getF(), 0.05f, -0.25f));
				com.blixu.blixuaddons.client.feature.CosmeticParts.report("wings", "Wings", ax + v.x, ay + v.y, az + v.z, 0.5f * wingScale.getF(), ax, ay, az);
			}
		}

		if (particles.get() && random.nextFloat() < ctx.dt * 12f) {
			double sx = px + (random.nextFloat() - 0.5f) * 1.2f, sy = py + random.nextFloat() * 2.2f, sz = pz + (random.nextFloat() - 0.5f) * 1.2f;
			sparkles.spawn(sx, sy, sz, 0, 0.2f, 0, 0.9f, 0.06f, 0.0f, Colors.withAlpha(accent.argb(), 0.9f), 0xFFFFFFFF, Shape.STAR, true, 0, 0.3f,
				random.nextFloat() * 6f, 2f, 300);
		}
		sparkles.draw(ctx, op);
		ctx.popScale();
	}

	// Wing skeleton (wing plane: x outward, y up), rebuilt each frame from the spread/flap.
	private final float[] jx = new float[4], jy = new float[4], ja = new float[3];

	/**
	 * Arm (shoulder to elbow), forearm (elbow to wrist) and hand (wrist to tip). {@code spread}
	 * 0 = folded against the back, 1 = fully open; the hand folds most, like a real wing.
	 */
	private void skeleton(float s, float spread, float flapAngle) {
		float a0 = (20f + 25f * spread) * Mth.DEG_TO_RAD + flapAngle * 0.8f;
		float a1 = a0 + (-110f + 115f * spread) * Mth.DEG_TO_RAD;
		float a2 = a1 + (-35f + 30f * spread) * Mth.DEG_TO_RAD + flapAngle * 0.4f;
		float[] len = {0.28f * s, 0.36f * s, 0.30f * s};
		ja[0] = a0; ja[1] = a1; ja[2] = a2;
		jx[0] = 0; jy[0] = 0;
		for (int i = 0; i < 3; i++) {
			jx[i + 1] = jx[i] + Mth.cos(ja[i]) * len[i];
			jy[i + 1] = jy[i] + Mth.sin(ja[i]) * len[i];
		}
	}

	/** Point at fraction t along bone i. */
	private float bx(int i, float t) { return Mth.lerp(t, jx[i], jx[i + 1]); }
	private float by(int i, float t) { return Mth.lerp(t, jy[i], jy[i + 1]); }

	/** One wing in its own plane, rotated by body yaw, spread and flap. Side = -1 left, +1 right. */
	private void drawWing(WorldCtx ctx, Wings style, double ax, double ay, double az, int side, float flapAngle, float op, float time) {
		float s = wingScale.getF();
		float open = wingSpread.getF() * Mth.DEG_TO_RAD;
		// Wing space: x = outward, y = up, z = back. Fold the whole wing back a little by the spread angle.
		q.set(body).rotateY(side * open * 0.35f);
		float spread = Mth.clamp(0.75f + flapAngle * 0.4f, 0f, 1f);
		skeleton(s, spread, flapAngle);
		int ca = Colors.withAlpha(primary.argb(), op), cb = Colors.withAlpha(secondary.argb(), op), cc = Colors.withAlpha(accent.argb(), op);
		float down = -Mth.HALF_PI; // feathers hang "down/back" from the leading edge
		switch (style) {
			case FEATHERED, ENERGY, ANGEL, PHOENIX -> {
				boolean energy = style == Wings.ENERGY, angel = style == Wings.ANGEL, phoenix = style == Wings.PHOENIX;
				boolean glowing = energy || phoenix;
				var batch = glowing ? ctx.glow : ctx.fill;
				float pulse = energy ? 0.55f + 0.45f * Mth.sin(time * 4f) : 1f;
				// angel wings: bigger, more and longer feathers, colours lifted toward white
				float big = angel ? 1.22f : 1f;
				if (angel) {
					ca = Colors.withAlpha(Colors.lerp(ca, 0xFFFFFFFF, 0.35f), op);
					cb = Colors.withAlpha(Colors.lerp(cb, 0xFFFFFFFF, 0.2f), op);
				}
				int flightRoot = energy ? Colors.withAlpha(cc, op * 0.8f * pulse) : phoenix ? Colors.withAlpha(cc, op * 0.95f) : cb;
				int flightTip = energy ? Colors.withAlpha(ca, 0f) : phoenix ? Colors.withAlpha(ca, 0f) : Colors.scale(cb, 0.8f);
				int primaries = angel ? 13 : 10, secondaries = angel ? 15 : 12;
				// primaries on the hand: fan out, longest at the tip (phoenix: flickering like flames)
				for (int i = 0; i < primaries; i++) {
					float t = i / (float) (primaries - 1);
					float ang = ja[2] + down + (0.25f + 0.95f * t);
					float flick = phoenix ? 1f + 0.18f * Mth.sin(time * 9f + i * 1.7f) : 1f;
					float len = (0.42f + 0.26f * t) * s * big * flick * (angel ? 1.12f : 1f);
					feather(ctx, batch, ax, ay, az, side, bx(2, t), by(2, t), ang, len, 0.085f * s * big, flightRoot, flightTip, 0.03f - i * 0.002f, i);
				}
				// secondaries along the forearm, shorter towards the elbow
				for (int i = 0; i < secondaries; i++) {
					float t = i / (float) (secondaries - 1);
					float ang = ja[1] + down + 0.15f * t;
					float flick = phoenix ? 1f + 0.14f * Mth.sin(time * 8f + i * 2.3f) : 1f;
					float len = (0.34f + 0.06f * t) * s * big * flick;
					feather(ctx, batch, ax, ay, az, side, bx(1, t), by(1, t), ang, len, 0.075f * s * big, flightRoot, flightTip, 0.02f, 40 + i);
				}
				if (phoenix && random.nextFloat() < ctx.dt * 14f) {
					// embers drifting up off the wing
					float t = random.nextFloat();
					local(side, bx(2, t), by(2, t) - 0.2f * s, 0.05f);
					sparkles.spawn(ax + v.x, ay + v.y, az + v.z, (random.nextFloat() - 0.5f) * 0.2f, 0.5f, (random.nextFloat() - 0.5f) * 0.2f, 0.8f, 0.035f, 0f,
						Colors.withAlpha(accent.argb(), 0.95f), Colors.withAlpha(primary.argb(), 0.6f), Shape.SOFT, true, 0, 0.2f, 0, 0, 300);
				}
				// tertials filling the gap to the body
				for (int i = 0; i < 5; i++) {
					float t = 0.2f + 0.8f * i / 4f;
					feather(ctx, batch, ax, ay, az, side, bx(0, t), by(0, t), ja[0] + down - 0.2f, (0.2f + 0.08f * t) * s * big, 0.07f * s * big, flightRoot, flightTip, 0.015f, 80 + i);
				}
				if (!glowing) {
					// covert rows on top, like roof tiles: greater, median, lesser (front-most, shortest)
					float[] rowLen = {0.5f, 0.32f, 0.18f, 0.1f};
					int[] rowCol = {Colors.lerp(cb, ca, 0.45f), Colors.lerp(cb, ca, 0.75f), ca, Colors.lerp(ca, 0xFFFFFFFF, 0.15f)};
					for (int row = 0; row < (angel ? 4 : 3); row++) {
						for (int bone = 0; bone < 3; bone++) {
							int n = bone == 2 ? 6 : 8;
							for (int i = 0; i < n; i++) {
								float t = (i + 0.5f) / n;
								float base = bone == 2 ? 0.42f : 0.34f;
								float ang = ja[bone] + down + (bone == 2 ? 0.25f + 0.6f * t : 0.1f);
								feather(ctx, ctx.fill, ax, ay, az, side, bx(bone, t), by(bone, t), ang, base * rowLen[row] * s * 1.6f * big, 0.07f * s * big,
									rowCol[row], Colors.scale(rowCol[row], 0.85f), -0.006f - row * 0.006f, 100 + row * 40 + bone * 12 + i);
							}
						}
					}
					// leading-edge marginal coverts / bone line
					for (int bone = 0; bone < 3; bone++) wingLine(ctx, ax, ay, az, side, jx[bone], jy[bone], jx[bone + 1], jy[bone + 1], Colors.scale(ca, 1.1f), 3f);
				} else {
					for (int bone = 0; bone < 3; bone++) wingLine(ctx, ax, ay, az, side, jx[bone], jy[bone], jx[bone + 1], jy[bone + 1], Colors.withAlpha(0xFFFFFFFF, op * pulse), 2.5f);
				}
			}
			case CRYSTAL -> {
				// faceted shards growing along the skeleton, longest at the hand
				for (int bone = 0; bone < 3; bone++) {
					int n = 4;
					for (int i = 0; i < n; i++) {
						float t = (i + 0.5f) / n;
						float ang = ja[bone] + down + (bone == 2 ? 0.3f + 0.8f * t : 0.1f);
						float len = (0.25f + bone * 0.1f + 0.08f * t) * s;
						local(side, bx(bone, t) + Mth.cos(ang) * len * 0.5f, by(bone, t) + Mth.sin(ang) * len * 0.5f, 0);
						cq.set(q).rotateZ(side * (ang - Mth.HALF_PI));
						crystal.draw(ctx, ctx.fill, ax + v.x, ay + v.y, az + v.z, cq, len * 3.4f, cb, cc, 1f, Colors.withAlpha(0xFFFFFFFF, op * 0.8f), 1f);
					}
				}
			}
			case MECHANICAL -> {
				// segmented frame along the bones with overlapping armour plates hanging from it
				for (int bone = 0; bone < 3; bone++) {
					wingLine(ctx, ax, ay, az, side, jx[bone], jy[bone], jx[bone + 1], jy[bone + 1], cc, 3.5f);
					int n = 3;
					for (int i = 0; i < n; i++) {
						float t0 = i / (float) n, t1 = (i + 1) / (float) n;
						float drop = (0.32f + bone * 0.08f) * s;
						plate(ctx, ax, ay, az, side, bx(bone, t0), by(bone, t0), bx(bone, t1), by(bone, t1), drop, cb, ca);
					}
				}
			}
			case MINIMAL, DRAGON -> {
				// finger bones from the wrist with a membrane stretched between them (and the body)
				int fingers = style == Wings.DRAGON ? 4 : 2;
				float[] fx = new float[fingers + 1], fy = new float[fingers + 1];
				fx[0] = 0; fy[0] = -0.55f * s; // membrane root at the lower back
				for (int f = 1; f <= fingers; f++) {
					float ang = ja[2] - (f - 1) * (0.55f + 0.15f * spread);
					float len = (0.55f - f * 0.05f) * s;
					fx[f] = jx[3] - Mth.cos(ja[2]) * 0.3f * s + Mth.cos(ang) * len;
					fy[f] = jy[3] - Mth.sin(ja[2]) * 0.3f * s + Mth.sin(ang) * len;
				}
				int m1 = Colors.withAlpha(ca, op * (style == Wings.DRAGON ? 0.75f : 0.35f)), m2 = Colors.withAlpha(cb, op * (style == Wings.DRAGON ? 0.65f : 0.12f));
				float[] wrist = {jx[2], jy[2]};
				float[] prev = {jx[3], jy[3]};
				for (int f = 1; f <= fingers; f++) {
					float[] tip = {fx[f], fy[f]};
					tri(ctx, ax, ay, az, side, wrist, prev, tip, m1, m2, m2);
					prev = tip;
				}
				tri(ctx, ax, ay, az, side, wrist, prev, new float[] {fx[0], fy[0]}, m1, m2, m1);
				tri(ctx, ax, ay, az, side, new float[] {0, 0}, wrist, new float[] {fx[0], fy[0]}, m1, m1, m1);
				int bone = Colors.withAlpha(Colors.scale(cc, 0.9f), op);
				for (int i = 0; i < 3; i++) wingLine(ctx, ax, ay, az, side, jx[i], jy[i], jx[i + 1], jy[i + 1], bone, style == Wings.DRAGON ? 3.5f : 2f);
				for (int f = 1; f <= fingers; f++) wingLine(ctx, ax, ay, az, side, wrist[0], wrist[1], fx[f], fy[f], bone, style == Wings.DRAGON ? 2.5f : 1.5f);
			}
			case BUTTERFLY -> butterfly(ctx, ax, ay, az, side, flapAngle, op, ca, cb, cc);
			case NONE -> { }
		}
	}

	/**
	 * Butterfly wing: a big rounded fore lobe reaching up and out and a smaller hind lobe below it, both
	 * filled from the body outward (secondary colour at the root to primary at the edge), with a dark
	 * border band, an accent eye spot on each lobe and thin veins. Flaps by swinging around the body.
	 */
	private void butterfly(WorldCtx ctx, double ax, double ay, double az, int side, float flapAngle, float op, int ca, int cb, int cc) {
		float s = wingScale.getF();
		q.rotateY(side * flapAngle * 1.4f);
		int border = Colors.withAlpha(Colors.scale(cb, 0.35f), op);
		lobe(ctx, ax, ay, az, side, 0.3f, 1.75f, 1.15f * s, 0.62f, ca, cb, border, cc);  // fore: up and out
		lobe(ctx, ax, ay, az, side, -1.3f, 0.2f, 0.78f * s, 0.55f, ca, cb, border, cc); // hind: out and down
	}

	/** One lobe as a fan from the root between angles a0..a1 (wing plane, 0 = straight out, up is positive). */
	private void lobe(WorldCtx ctx, double ax, double ay, double az, int side, float a0, float a1, float r, float eyeAt, int ca, int cb, int border, int cc) {
		int n = 16;
		float[] root = {0, 0};
		float[] prevIn = null, prevOut = null;
		for (int i = 0; i <= n; i++) {
			float t = i / (float) n;
			float a = Mth.lerp(t, a0, a1);
			// rounded outline, fullest in the middle of the lobe, a little scalloped
			float rr = r * (0.55f + 0.45f * Mth.sin(t * Mth.PI)) * (1f + 0.04f * Mth.sin(t * Mth.PI * 6f));
			float[] out = {Mth.cos(a) * rr, Mth.sin(a) * rr}, in = {Mth.cos(a) * rr * 0.86f, Mth.sin(a) * rr * 0.86f};
			if (prevIn != null) {
				tri(ctx, ax, ay, az, side, root, prevIn, in, cb, ca, ca);
				tri(ctx, ax, ay, az, side, prevIn, prevOut, out, border, border, border);
				tri(ctx, ax, ay, az, side, prevIn, out, in, border, border, border);
			}
			if (i % 4 == 0 && i > 0 && i < n) wingLine(ctx, ax, ay, az, side, 0, 0, in[0], in[1], Colors.withAlpha(border, 0.7f), 1.2f);
			prevIn = in;
			prevOut = out;
		}
		// eye spot: accent ring with a pale centre
		float am = Mth.lerp(0.5f, a0, a1), er = r * 0.17f;
		float ex = Mth.cos(am) * r * eyeAt, ey = Mth.sin(am) * r * eyeAt;
		for (int i = 0; i < 12; i++) {
			float b0 = Mth.TWO_PI * i / 12, b1 = Mth.TWO_PI * (i + 1) / 12;
			float[] c = {ex, ey}, p0 = {ex + Mth.cos(b0) * er, ey + Mth.sin(b0) * er}, p1 = {ex + Mth.cos(b1) * er, ey + Mth.sin(b1) * er};
			tri(ctx, ax, ay, az, side, c, p0, p1, 0xFFFFFFFF & (cc | 0x00FFFFFF) | (cc & 0xFF000000), cc, cc);
			float[] q0 = {ex + Mth.cos(b0) * er * 0.45f, ey + Mth.sin(b0) * er * 0.45f}, q1 = {ex + Mth.cos(b1) * er * 0.45f, ey + Mth.sin(b1) * er * 0.45f};
			tri(ctx, ax, ay, az, side, c, q0, q1, border, border, border);
		}
	}

	private void local(int side, float x, float y, float z) {
		q.transform(v.set(side * x, y, -z));
	}

	private final float[] fp = new float[3 * 9];

	/** Wing-plane point (x, y, depth) to camera-relative coordinates, into fp at slot k. */
	private void fpt(WorldCtx ctx, double ax, double ay, double az, int side, float x, float y, float z, int k) {
		local(side, x, y, z);
		fp[k * 3] = ctx.rx(ax) + v.x * ctx.k();
		fp[k * 3 + 1] = ctx.ry(ay) + v.y * ctx.k();
		fp[k * 3 + 2] = ctx.rz(az) + v.z * ctx.k();
	}

	private void fq(GeoBatch b, int k1, int k2, int k3, int k4, int c1, int c2, int c3, int c4) {
		b.quad(fp[k1 * 3], fp[k1 * 3 + 1], fp[k1 * 3 + 2], fp[k2 * 3], fp[k2 * 3 + 1], fp[k2 * 3 + 2],
			fp[k3 * 3], fp[k3 * 3 + 1], fp[k3 * 3 + 2], fp[k4 * 3], fp[k4 * 3 + 1], fp[k4 * 3 + 2], c1, c2, c3, c4);
	}

	/**
	 * A feather: a vane that curls slightly toward its tip and cups backward (so the wing has volume),
	 * widest a little past the root, ending in a point. A shaft runs down the middle: the leading half
	 * is lighter, the trailing half darker, and each feather's shade varies a touch ({@code id}).
	 */
	private void feather(WorldCtx ctx, GeoBatch b, double ax, double ay, double az, int side, float rx, float ry, float ang, float len, float width,
						 int cRoot, int cTip, float depth, int id) {
		float curl = 0.22f, cup = 0.06f * len;
		float jitter = 0.92f + 0.16f * tuft(id, 11);
		// centre line at t = 0, 0.5, 1 (slots 0, 1, 2), leading edge (3, 4, 5), trailing edge (6, 7, 8)
		float cx = rx, cy = ry;
		float[] half = {0.5f, 0.46f, 0.05f};
		for (int k = 0; k < 3; k++) {
			float t = k * 0.5f;
			if (k > 0) {
				float am = ang + curl * (t - 0.25f);
				cx += Mth.cos(am) * len * 0.5f;
				cy += Mth.sin(am) * len * 0.5f;
			}
			float at = ang + curl * t, nx = -Mth.sin(at), ny = Mth.cos(at);
			float z = depth + cup * t * t, w = width * half[k];
			fpt(ctx, ax, ay, az, side, cx, cy, z, k);
			fpt(ctx, ax, ay, az, side, cx + nx * w, cy + ny * w, z + cup * 0.3f, 3 + k);
			fpt(ctx, ax, ay, az, side, cx - nx * w, cy - ny * w, z + cup * 0.3f, 6 + k);
		}
		int[] shaft = new int[3], lead = new int[3], trail = new int[3];
		for (int k = 0; k < 3; k++) {
			int c = Colors.lerp(cRoot, cTip, k * 0.5f);
			shaft[k] = Colors.scale(c, 0.8f * jitter);
			lead[k] = Colors.scale(c, 1.08f * jitter);
			trail[k] = Colors.scale(c, 0.9f * jitter);
		}
		fq(b, 0, 3, 4, 1, shaft[0], lead[0], lead[1], shaft[1]);
		fq(b, 1, 4, 5, 2, shaft[1], lead[1], lead[2], shaft[2]);
		fq(b, 6, 0, 1, 7, trail[0], shaft[0], shaft[1], trail[1]);
		fq(b, 7, 1, 2, 8, trail[1], shaft[1], shaft[2], trail[2]);
	}

	private void wingLine(WorldCtx ctx, double ax, double ay, double az, int side, float x1, float y1, float x2, float y2, int c, float w) {
		local(side, x1, y1, 0);
		double sx = ax + v.x, sy = ay + v.y, sz = az + v.z;
		local(side, x2, y2, 0);
		ctx.line(sx, sy, sz, ax + v.x, ay + v.y, az + v.z, c, c, w);
	}

	private void plate(WorldCtx ctx, double ax, double ay, double az, int side, float x1, float y1, float x2, float y2, float drop, int cTop, int cBottom) {
		float[] a = {x1, y1}, b = {x2, y2}, c = {x2 - 0.05f, y2 - drop}, d = {x1, y1 - drop * 0.8f};
		tri(ctx, ax, ay, az, side, a, b, c, cTop, cTop, cBottom);
		tri(ctx, ax, ay, az, side, a, c, d, cTop, cBottom, cBottom);
	}

	private void tri(WorldCtx ctx, double ax, double ay, double az, int side, float[] p1, float[] p2, float[] p3, int c1, int c2, int c3) {
		local(side, p1[0], p1[1], 0);
		float x1 = ctx.rx(ax) + v.x * ctx.k(), y1 = ctx.ry(ay) + v.y * ctx.k(), z1 = ctx.rz(az) + v.z * ctx.k();
		local(side, p2[0], p2[1], 0);
		float x2 = ctx.rx(ax) + v.x * ctx.k(), y2 = ctx.ry(ay) + v.y * ctx.k(), z2 = ctx.rz(az) + v.z * ctx.k();
		local(side, p3[0], p3[1], 0);
		ctx.fill.tri(x1, y1, z1, x2, y2, z2, ctx.rx(ax) + v.x * ctx.k(), ctx.ry(ay) + v.y * ctx.k(), ctx.rz(az) + v.z * ctx.k(), c1, c2, c3);
	}

	@Override
	protected void onDisable() {
		sparkles.clear();
	}

	@Override
	public void onWorldChange() {
		sparkles.clear();
	}
}
