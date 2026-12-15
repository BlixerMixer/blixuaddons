package com.blixu.blixuaddons.client.module.impl.camera;

import com.blixu.blixuaddons.client.module.Category;
import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.setting.EnumSetting;
import com.blixu.blixuaddons.client.module.setting.NumberSetting;
import com.blixu.blixuaddons.client.module.setting.StringSetting;
import org.jspecify.annotations.Nullable;

/**
 * CS-style stretched resolution: the world is projected as if the screen had a narrower aspect
 * ratio (e.g. 4:3) and then fills the whole window, so everything looks wider. Only the world and
 * hand projection change; the GUI, HUD and crosshair stay sharp and unstretched.
 *
 * <p>Only the shape (width ÷ height) of a preset is used: the game still renders at your window's
 * full resolution, so 1440×1080 and 1024×768 look the same here.
 */
public class StretchedResolution extends Module {
	public enum Preset {
		R1440_1080("4:3  1440×1080", 1440, 1080),
		R1280_960("4:3  1280×960", 1280, 960),
		R1024_768("4:3  1024×768", 1024, 768),
		R1280_1024("5:4  1280×1024", 1280, 1024),
		R1680_1050("16:10  1680×1050", 1680, 1050),
		R1620_1080("3:2  1620×1080", 1620, 1080),
		R1080_1080("1:1  1080×1080", 1080, 1080),
		CUSTOM("Custom", 0, 0);

		public final String label;
		final float aspect;

		Preset(String label, int w, int h) {
			this.label = label;
			this.aspect = h == 0 ? 0f : (float) w / h;
		}
	}

	public enum CustomMode {
		RATIO("Ratio (e.g. 1:2)"), PIXELS("Pixels (e.g. 1280x720)"), SLIDER("Slider");
		public final String label;
		CustomMode(String label) {
			this.label = label;
		}
	}

	private static final float MIN_ASPECT = 0.25f, MAX_ASPECT = 4f;

	public final EnumSetting<Preset> preset = add(new EnumSetting<>("preset", "Preset", Preset.R1440_1080, p -> p.label));
	public final EnumSetting<CustomMode> customMode = add(new EnumSetting<>("custom_mode", "Custom input", CustomMode.RATIO, m -> m.label)
		.visibleWhen(this::custom));
	public final StringSetting ratio = add(new StringSetting("custom_ratio", "Ratio (width:height)", "4:3", 16)
		.visibleWhen(() -> custom() && customMode.get() == CustomMode.RATIO));
	public final StringSetting pixels = add(new StringSetting("custom_pixels", "Resolution (width x height)", "1280x960", 16)
		.visibleWhen(() -> custom() && customMode.get() == CustomMode.PIXELS));
	public final NumberSetting slider = add(new NumberSetting("custom_aspect", "Aspect (width ÷ height)", 1.33, MIN_ASPECT, MAX_ASPECT, 0.01)
		.visibleWhen(() -> custom() && customMode.get() == CustomMode.SLIDER));

	public StretchedResolution() {
		super("stretched_resolution", "Stretched Resolution",
			"Stretch the world like CS stretched res (4:3, 5:4, 16:10 or your own ratio). GUI stays sharp.",
			Category.CAMERA, "camera", false);
	}

	private boolean custom() {
		return preset.get() == Preset.CUSTOM;
	}

	/** The aspect ratio (width ÷ height) the world is projected with, or null to leave it as is. */
	public @Nullable Float aspect() {
		Preset p = preset.get();
		if (p != Preset.CUSTOM) return p.aspect;
		return switch (customMode.get()) {
			case RATIO -> parse(ratio.get());
			case PIXELS -> parse(pixels.get());
			case SLIDER -> slider.getF();
		};
	}

	/** "4:3", "1280x720", "1280×720", "16/10" or a plain number like "1.33"; null if it can't be read. */
	static @Nullable Float parse(String text) {
		String s = text.trim().toLowerCase().replace(" ", "");
		if (s.isEmpty()) return null;
		try {
			String[] parts = s.split("[:x×/*]");
			float aspect;
			if (parts.length == 1) {
				aspect = Float.parseFloat(parts[0]);
			} else if (parts.length == 2) {
				float w = Float.parseFloat(parts[0]), h = Float.parseFloat(parts[1]);
				if (w <= 0f || h <= 0f) return null;
				aspect = w / h;
			} else {
				return null;
			}
			if (!Float.isFinite(aspect) || aspect <= 0f) return null;
			return Math.clamp(aspect, MIN_ASPECT, MAX_ASPECT);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
