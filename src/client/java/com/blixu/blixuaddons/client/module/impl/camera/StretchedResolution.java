package com.blixu.blixuaddons.client.module.impl.camera;

import com.blixu.blixuaddons.client.module.Category;
import com.blixu.blixuaddons.client.module.Module;
import com.blixu.blixuaddons.client.module.setting.EnumSetting;
import com.blixu.blixuaddons.client.module.setting.NumberSetting;

/**
 * CS-style stretched resolution: the world is projected as if the screen had a narrower aspect
 * ratio (e.g. 4:3) and then fills the whole window, so everything looks wider. Only the world and
 * hand projection change; the GUI, HUD and crosshair stay sharp and unstretched.
 */
public class StretchedResolution extends Module {
	public enum Ratio {
		R4_3("4:3", 4f / 3f), R5_4("5:4", 5f / 4f), R16_10("16:10", 16f / 10f), R3_2("3:2", 3f / 2f),
		R1_1("1:1", 1f), CUSTOM("Custom", 0f);
		public final String label;
		final float aspect;
		Ratio(String label, float aspect) {
			this.label = label;
			this.aspect = aspect;
		}
	}

	public final EnumSetting<Ratio> ratio = add(new EnumSetting<>("ratio", "Aspect ratio", Ratio.R4_3, r -> r.label));
	public final NumberSetting customWidth = add(new NumberSetting("custom_width", "Custom width", 1440, 640, 3840, 10)
		.visibleWhen(() -> ratio.get() == Ratio.CUSTOM));
	public final NumberSetting customHeight = add(new NumberSetting("custom_height", "Custom height", 1080, 480, 2160, 10)
		.visibleWhen(() -> ratio.get() == Ratio.CUSTOM));

	public StretchedResolution() {
		super("stretched_resolution", "Stretched Resolution",
			"Stretch the world like a 4:3 stretched res: wider models and blocks, GUI stays sharp.",
			Category.CAMERA, "camera", false);
	}

	/** The aspect ratio (width / height) the world is projected with. */
	public float aspect() {
		Ratio r = ratio.get();
		if (r != Ratio.CUSTOM) return r.aspect;
		return customWidth.getF() / Math.max(1f, customHeight.getF());
	}
}
