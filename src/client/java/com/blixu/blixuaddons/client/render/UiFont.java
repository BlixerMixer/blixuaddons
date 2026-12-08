package com.blixu.blixuaddons.client.render;

import com.blixu.blixuaddons.BlixuAddons;
import net.minecraft.network.chat.FontDescription;

/** Smooth TrueType fonts (Rubik) defined in assets/blixuaddons/font/*.json. */
public enum UiFont {
	/** Rubik Medium 8 — normal UI text. */
	BODY("ui"),
	/** Rubik Medium (small size) — descriptions, captions. */
	SMALL("ui_small"),
	/** Rubik SemiBold 8 — labels, titles of cards. */
	SEMIBOLD("ui_semibold"),
	/** Rubik Bold 13 — big headings. */
	TITLE("ui_title");

	public final FontDescription description;

	UiFont(String name) {
		this.description = new FontDescription.Resource(BlixuAddons.id(name));
	}
}
