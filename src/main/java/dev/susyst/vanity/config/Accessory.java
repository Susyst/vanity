package dev.susyst.vanity.config;

import java.util.ArrayList;
import java.util.List;

/** The 3D cosmetics that can be worn, each with its own model in assets/vanity/items/cosmetic. */
public enum Accessory {
	CROWN(Spot.HAT, "Crown", 0xF6C63C),
	HALO(Spot.HAT, "Halo", 0xFFE88A),
	TOP_HAT(Spot.HAT, "Top hat", 0x2A2A34),
	WIZARD_HAT(Spot.HAT, "Wizard hat", 0x4A3AA8),
	SANTA_HAT(Spot.HAT, "Santa hat", 0xD02434),
	CAT_EARS(Spot.HAT, "Cat ears", 0x3A3540),
	BUNNY_EARS(Spot.HAT, "Bunny ears", 0xF4F0EC),
	HORNS(Spot.HAT, "Horns", 0xC42A30),
	ANTLERS(Spot.HAT, "Antlers", 0x8A5C38),
	FLOWER_CROWN(Spot.HAT, "Flower crown", 0xFF7FA8),
	HEADPHONES(Spot.HAT, "Headphones", 0x36C8F0),
	SHADES(Spot.FACE, "Shades", 0x1C1C28),
	GLASSES(Spot.FACE, "Glasses", 0xD8A840),
	EYEPATCH(Spot.FACE, "Eyepatch", 0x1C1A20),
	BANDANA(Spot.FACE, "Bandana", 0xB8283C),
	ANGEL_WINGS(Spot.BACK, "Angel wings", 0xF6F8FF),
	DRAGON_WINGS(Spot.BACK, "Dragon wings", 0x7A2038),
	BUTTERFLY_WINGS(Spot.BACK, "Butterfly wings", 0xFF8A2A),
	BACKPACK(Spot.BACK, "Backpack", 0xA0623A),
	JETPACK(Spot.BACK, "Jetpack", 0xC8D0DC),
	/** The first weapon on your hotbar that you aren't holding, with its skin. */
	SHEATHED(Spot.BACK, "Your weapon", 0xFFFFFF),
	BLOB(Spot.PET, "Blob", 0x6FD86A),
	GHOST(Spot.PET, "Ghost", 0xEEF2FF),
	DUCK(Spot.PET, "Duck", 0xFFD83A),
	PENGUIN(Spot.PET, "Penguin", 0x2C3448);

	/** Where a cosmetic goes. One can be worn in each spot. */
	public enum Spot {
		HAT("Hat"), FACE("Face"), BACK("Back"), PET("Pet");

		public final String label;

		Spot(String label) {
			this.label = label;
		}
	}

	public final Spot spot;
	public final String label;
	public final int color;

	Accessory(Spot spot, String label, int color) {
		this.spot = spot;
		this.label = label;
		this.color = color;
	}

	/** Wings are two models (left and right) so they can flap. */
	public boolean wings() {
		return this == ANGEL_WINGS || this == DRAGON_WINGS || this == BUTTERFLY_WINGS;
	}

	public static List<Accessory> in(Spot spot) {
		List<Accessory> list = new ArrayList<>();
		for (Accessory accessory : values()) if (accessory.spot == spot) list.add(accessory);
		return list;
	}
}
