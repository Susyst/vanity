package dev.susyst.vanity.render;

import java.util.List;
import java.util.Locale;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Vanity's own weapon designs, used as an item skin's look with an id like "weapon:katana". */
public final class WeaponSkins {
	public static final String PREFIX = "weapon:";

	/** A design: its id in assets/vanity/items/weapon and its name. */
	public record Design(String id, String name) {
		public String lookId() {
			return PREFIX + this.id;
		}
	}

	public static final List<Design> ALL = List.of(
			new Design("katana", "Katana"),
			new Design("ember_blade", "Ember Blade"),
			new Design("frostfang", "Frostfang"),
			new Design("plasma_blade", "Plasma Blade"),
			new Design("crystal_greatsword", "Crystal Greatsword"),
			new Design("void_reaper", "Void Reaper"),
			new Design("rosethorn", "Rosethorn"),
			new Design("bone_cleaver", "Bone Cleaver"),
			new Design("golden_halberd", "Golden Halberd"),
			new Design("storm_hammer", "Storm Hammer"),
			new Design("star_wand", "Star Wand"),
			new Design("candy_cane", "Candy Cane"));

	private WeaponSkins() {
	}

	/** The design's place in {@link #ALL} for a look id, or -1. */
	public static int indexOf(String look) {
		if (look == null) return -1;
		String id = look.trim().toLowerCase(Locale.ROOT);

		for (int i = 0; i < ALL.size(); i++) {
			if (ALL.get(i).lookId().equals(id)) return i;
		}

		return -1;
	}

	public static boolean isWeaponId(String look) {
		return look != null && look.trim().toLowerCase(Locale.ROOT).startsWith(PREFIX);
	}

	/** An item that looks like the design, or EMPTY for an unknown id. */
	public static ItemStack stack(String look) {
		int index = indexOf(look);
		if (index < 0) return ItemStack.EMPTY;
		Design design = ALL.get(index);
		ItemStack stack = new ItemStack(Items.IRON_SWORD);
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("vanity", "weapon/" + design.id()));
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(design.name()).withStyle(style -> style.withItalic(false)));
		return stack;
	}
}
