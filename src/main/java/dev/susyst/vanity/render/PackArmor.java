package dev.susyst.vanity.render;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

import dev.susyst.vanity.VanityClient;

/**
 * Worn armor textures from resource packs, in Firmament's format: assets/firmskyblock/overrides/armor_models/*.json
 * maps SkyBlock item ids to an equipment asset ({@code "model"}) or to texture layers ({@code "layers"}), with
 * optional {@code "overrides"} picked by Firmament predicates (dye color, item, name, lore, extra attributes...).
 * Applies to every player, armor stand and mob, like a 1.8 CIT pack did.
 */
public final class PackArmor {
	private static final Logger LOGGER = LoggerFactory.getLogger("vanity");
	private static final String FOLDER = "overrides/armor_models";
	/** Layer texture ids under vanity:firmament_armor/<namespace>/<path>/s<suffix> point at 1.8-style armor PNGs. */
	private static final String LAYER_PREFIX = "firmament_armor/";
	private static final int LEATHER = 0xFFA06540;
	private static final Pattern COLOR_CODES = Pattern.compile("§.");

	/** One SkyBlock id's armor: the default asset and the overrides, checked in order. */
	private record Entry(ResourceKey<EquipmentAsset> asset, List<Override> overrides) {
	}

	private record Override(Predicate<ItemStack> predicate, ResourceKey<EquipmentAsset> asset) {
	}

	private record EquippableKey(ResourceKey<EquipmentAsset> asset, EquipmentSlot slot) {
	}

	private static volatile Map<String, Entry> byId = Map.of();
	private static volatile Map<Identifier, EquipmentClientInfo> layerAssets = Map.of();
	private static final Map<EquippableKey, Equippable> EQUIPPABLES = new ConcurrentHashMap<>();
	/** Times a worn piece was drawn with pack armor (for tests). */
	public static int applied;

	private PackArmor() {
	}

	/** Number of SkyBlock ids that currently have pack armor. */
	public static int count() {
		return byId.size();
	}

	/** Reads every pack's armor_models files. Called when resources (re)load. */
	public static void reload(ResourceManager manager) {
		Map<String, Entry> ids = new HashMap<>();
		Map<Identifier, EquipmentClientInfo> layers = new HashMap<>();
		Map<Identifier, Resource> files = manager.listResources(FOLDER, id -> id.getNamespace().equals("firmskyblock") && id.getPath().endsWith(".json"));

		files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(file -> {
			try (Reader reader = file.getValue().openAsReader()) {
				JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
				Entry entry = parseEntry(json, layers);

				for (JsonElement id : json.getAsJsonArray("item_ids")) {
					ids.put(id.getAsString().toUpperCase(Locale.ROOT), entry);
				}
			} catch (Exception e) {
				LOGGER.warn("Vanity: skipped armor texture file {}: {}", file.getKey(), e.toString());
			}
		});

		byId = Map.copyOf(ids);
		layerAssets = Map.copyOf(layers);
		EQUIPPABLES.clear();
		if (!ids.isEmpty()) LOGGER.info("Vanity: resource packs give {} SkyBlock items their own armor textures", ids.size());
	}

	private static Entry parseEntry(JsonObject json, Map<Identifier, EquipmentClientInfo> layers) {
		ResourceKey<EquipmentAsset> asset = parseAsset(json, layers);
		List<Override> overrides = new ArrayList<>();

		if (json.has("overrides")) {
			for (JsonElement element : json.getAsJsonArray("overrides")) {
				JsonObject override = element.getAsJsonObject();
				overrides.add(new Override(parsePredicate(override.get("predicate")), parseAsset(override, layers)));
			}
		}

		return new Entry(asset, List.copyOf(overrides));
	}

	/** {@code "model": "ns:asset"} (an equipment asset) or {@code "layers": [...]} (1.8-style armor textures). */
	private static ResourceKey<EquipmentAsset> parseAsset(JsonObject json, Map<Identifier, EquipmentClientInfo> layers) {
		if (json.has("model")) {
			return ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.parse(json.get("model").getAsString()));
		}

		List<EquipmentClientInfo.Layer> list = new ArrayList<>();

		for (JsonElement element : json.getAsJsonArray("layers")) {
			JsonObject layer = element.getAsJsonObject();
			Identifier texture = Identifier.parse(layer.get("identifier").getAsString());
			String suffix = layer.has("suffix") ? layer.get("suffix").getAsString() : "";
			boolean tint = layer.has("tint") && layer.get("tint").getAsBoolean();
			Identifier id = Identifier.tryBuild("vanity", LAYER_PREFIX + texture.getNamespace() + "/" + texture.getPath() + "/s" + suffix);
			if (id == null) throw new IllegalArgumentException("bad layer " + texture + " suffix " + suffix);
			list.add(new EquipmentClientInfo.Layer(id, tint ? Optional.of(new EquipmentClientInfo.Dyeable(Optional.of(LEATHER))) : Optional.empty(), false));
		}

		if (list.isEmpty()) throw new IllegalArgumentException("needs a model or layers");
		EquipmentClientInfo.Layer[] array = list.toArray(EquipmentClientInfo.Layer[]::new);
		EquipmentClientInfo info = EquipmentClientInfo.builder()
				.addLayers(EquipmentClientInfo.LayerType.HUMANOID, array)
				.addLayers(EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS, array)
				.addLayers(EquipmentClientInfo.LayerType.HUMANOID_BABY, array)
				.build();
		Identifier key = Identifier.fromNamespaceAndPath("vanity", "firmament/" + layers.size());
		layers.put(key, info);
		return ResourceKey.create(EquipmentAssets.ROOT_ID, key);
	}

	// ---------------------------------------------------------------- using it

	/** The equipment asset a resource pack gives this armor piece, or null. */
	public static ResourceKey<EquipmentAsset> asset(ItemStack stack) {
		Map<String, Entry> ids = byId;
		if (ids.isEmpty() || stack.isEmpty() || !VanityClient.config().packArmor) return null;
		String id = ItemSkins.skyblockId(stack);
		if (id.isEmpty()) return null;
		Entry entry = ids.get(id.toUpperCase(Locale.ROOT));
		if (entry == null) return null;

		for (Override override : entry.overrides) {
			if (test(override.predicate, stack)) return override.asset;
		}

		return entry.asset;
	}

	/** The item's equippable, pointed at the pack's armor asset if a pack has one for it. */
	public static Equippable equippable(ItemStack stack, Equippable original) {
		if (original == null || original.assetId().isEmpty()) return original;
		ResourceKey<EquipmentAsset> asset = asset(stack);
		if (asset == null || asset.equals(original.assetId().get())) return original;
		applied++;
		return EQUIPPABLES.computeIfAbsent(new EquippableKey(asset, original.slot()), key -> Equippable.builder(key.slot()).setAsset(key.asset()).build());
	}

	/** Model layers for a "layers"-style pack armor (vanity:firmament/<n>), or null. */
	public static EquipmentClientInfo info(ResourceKey<EquipmentAsset> key) {
		Identifier id = key.identifier();
		if (!id.getNamespace().equals("vanity") || !id.getPath().startsWith("firmament/")) return null;
		return layerAssets.get(id);
	}

	/**
	 * Where a "layers"-style texture lives: assets/<ns>/textures/models/armor/<path>_layer_<1|2><suffix>.png, like
	 * 1.8 armor. Null for any other layer.
	 */
	public static Identifier layerTexture(Identifier textureId, EquipmentClientInfo.LayerType type) {
		if (!textureId.getNamespace().equals("vanity") || !textureId.getPath().startsWith(LAYER_PREFIX)) return null;
		String rest = textureId.getPath().substring(LAYER_PREFIX.length());
		int namespaceEnd = rest.indexOf('/');
		int suffixStart = rest.lastIndexOf("/s");
		if (namespaceEnd < 0 || suffixStart <= namespaceEnd) return null;
		String namespace = rest.substring(0, namespaceEnd);
		String path = rest.substring(namespaceEnd + 1, suffixStart);
		String suffix = rest.substring(suffixStart + 2);
		int layer = type == EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS ? 2 : 1;
		return Identifier.tryBuild(namespace, "textures/models/armor/" + path + "_layer_" + layer + suffix + ".png");
	}

	private static boolean test(Predicate<ItemStack> predicate, ItemStack stack) {
		try {
			return predicate.test(stack);
		} catch (RuntimeException e) {
			return false;
		}
	}

	// ---------------------------------------------------------------- Firmament predicates

	private static final Predicate<ItemStack> NEVER = stack -> false;

	/** A predicate object: every "firmament:..." entry in it must match. Unknown entries never match. */
	private static Predicate<ItemStack> parsePredicate(JsonElement element) {
		if (element == null || !element.isJsonObject()) return NEVER;
		List<Predicate<ItemStack>> all = new ArrayList<>();

		for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
			Predicate<ItemStack> predicate = parseOne(entry.getKey(), entry.getValue());
			if (predicate == null) {
				LOGGER.warn("Vanity: armor texture predicate {} isn't supported, its override is skipped", entry.getKey());
				return NEVER;
			}
			all.add(predicate);
		}

		return stack -> {
			for (Predicate<ItemStack> predicate : all) {
				if (!predicate.test(stack)) return false;
			}
			return true;
		};
	}

	private static Predicate<ItemStack> parseOne(String key, JsonElement value) {
		switch (key) {
			case "firmament:all", "firmament:any" -> {
				List<Predicate<ItemStack>> parts = new ArrayList<>();
				for (JsonElement part : value.getAsJsonArray()) parts.add(parsePredicate(part));
				boolean any = key.equals("firmament:any");
				return stack -> any ? parts.stream().anyMatch(p -> p.test(stack)) : parts.stream().allMatch(p -> p.test(stack));
			}
			case "firmament:not" -> {
				Predicate<ItemStack> inner = parsePredicate(value);
				return inner.negate();
			}
			case "firmament:item" -> {
				Optional<Item> item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(value.getAsString()));
				return item.<Predicate<ItemStack>>map(i -> stack -> stack.is(i)).orElse(NEVER);
			}
			case "firmament:display_name" -> {
				StringMatcher matcher = StringMatcher.parse(value);
				return stack -> matcher.matches(stack.getHoverName());
			}
			case "firmament:lore" -> {
				StringMatcher matcher = StringMatcher.parse(value);
				return stack -> {
					ItemLore lore = stack.get(DataComponents.LORE);
					if (lore == null) return false;
					for (Component line : lore.lines()) {
						if (matcher.matches(line)) return true;
					}
					return false;
				};
			}
			case "firmament:extra_attributes" -> {
				JsonObject object = value.getAsJsonObject();
				List<String> path = prism(object.get("path"));
				NbtMatcher matcher = NbtMatcher.parse(object.has("match") ? object.get("match") : object);
				if (matcher == null) return null;
				return stack -> {
					CustomData data = stack.get(DataComponents.CUSTOM_DATA);
					return data != null && access(data.copyTag(), path).stream().anyMatch(matcher::matches);
				};
			}
			case "firmament:component" -> {
				JsonObject object = value.getAsJsonObject();
				List<String> path = prism(object.get("path"));
				NbtMatcher matcher = NbtMatcher.parse(object.has("match") ? object.get("match") : object);
				DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(Identifier.parse(object.get("component").getAsString()));
				if (matcher == null || type == null) return null;
				return stack -> {
					Tag tag = encode(stack, type);
					return tag != null && access(tag, path).stream().anyMatch(matcher::matches);
				};
			}
			default -> {
				return null;
			}
		}
	}

	private static <T> Tag encode(ItemStack stack, DataComponentType<T> type) {
		T value = stack.get(type);
		if (value == null) return null;
		if (value instanceof CustomData data) return data.copyTag();
		Codec<T> codec = type.codec();
		if (codec == null) return null;
		return codec.encodeStart(NbtOps.INSTANCE, value).result().orElse(null);
	}

	/** A dot-separated path ("a.b.c") or a list of names. Missing means the value itself. */
	private static List<String> prism(JsonElement path) {
		if (path == null) return List.of();
		if (path.isJsonArray()) {
			List<String> parts = new ArrayList<>();
			for (JsonElement part : path.getAsJsonArray()) parts.add(part.getAsString());
			return parts;
		}
		return List.of(path.getAsString().split("\\."));
	}

	/** Firmament's NBT prism: names, list indexes, * for every child, *json and *base64 to decode strings. */
	private static List<Tag> access(Tag root, List<String> path) {
		List<Tag> current = List.of(root);

		for (String part : path) {
			if (part.equals(".")) continue;
			List<Tag> next = new ArrayList<>();

			for (Tag tag : current) {
				if (part.equals("*json") || part.equals("*base64")) {
					Optional<String> string = tag.asString();
					if (string.isEmpty()) continue;
					try {
						if (part.equals("*json")) {
							next.add(JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, JsonParser.parseString(string.get())));
						} else {
							next.add(StringTag.valueOf(new String(Base64.getDecoder().decode(string.get().trim()))));
						}
					} catch (RuntimeException ignored) {
					}
				} else if (tag instanceof CompoundTag compound) {
					if (part.equals("*")) {
						for (String name : compound.keySet()) next.add(compound.get(name));
					} else if (compound.get(part) != null) {
						next.add(compound.get(part));
					}
				} else if (tag instanceof ListTag list) {
					if (part.equals("*")) {
						next.addAll(list);
					} else {
						try {
							int index = Integer.parseInt(part);
							if (index >= 0 && index < list.size()) next.add(list.get(index));
						} catch (NumberFormatException ignored) {
						}
					}
				}
			}

			current = next;
		}

		return current;
	}

	/** Matches one NBT value: a string, or a number of a given type, exactly or in a min/max range. */
	private interface NbtMatcher {
		boolean matches(Tag tag);

		static NbtMatcher parse(JsonElement json) {
			if (json instanceof JsonPrimitive primitive) {
				if (primitive.isString()) {
					String expected = primitive.getAsString();
					return tag -> tag.asString().map(expected::equals).orElse(false);
				}
				if (primitive.isNumber()) {
					double expected = primitive.getAsDouble();
					return tag -> tag instanceof NumericTag && tag.asNumber().map(n -> n.doubleValue() == expected).orElse(false);
				}
				return null;
			}
			if (!(json instanceof JsonObject object)) return null;

			if (object.has("string")) {
				StringMatcher matcher = StringMatcher.parse(object.get("string"));
				return tag -> tag instanceof StringTag && tag.asString().map(matcher::matches).orElse(false);
			}

			for (String type : new String[] {"int", "long", "short", "byte", "float", "double"}) {
				if (!object.has(type)) continue;
				JsonElement spec = object.get(type);

				if (spec.isJsonPrimitive()) {
					double expected = spec.getAsDouble();
					return tag -> tag instanceof NumericTag && tag.asNumber().map(n -> n.doubleValue() == expected).orElse(false);
				}

				JsonObject range = spec.getAsJsonObject();
				Double min = range.has("min") ? range.get("min").getAsDouble() : null;
				Double max = range.has("max") ? range.get("max").getAsDouble() : null;
				boolean minExclusive = range.has("minExclusive") && range.get("minExclusive").getAsBoolean();
				boolean maxExclusive = !range.has("maxExclusive") || range.get("maxExclusive").getAsBoolean();
				return tag -> {
					if (!(tag instanceof NumericTag)) return false;
					double value = tag.asNumber().map(Number::doubleValue).orElse(Double.NaN);
					if (min != null && (minExclusive ? value <= min : value < min)) return false;
					return max == null || (maxExclusive ? value < max : value <= max);
				};
			}

			return null;
		}
	}

	/** Firmament's string matcher: a plain string (equal, ignoring color codes) or {regex|equals, color}. */
	private record StringMatcher(String equals, Pattern regex, boolean strip) {
		static StringMatcher parse(JsonElement json) {
			if (json.isJsonPrimitive()) return new StringMatcher(stripCodes(json.getAsString()), null, true);
			JsonObject object = json.getAsJsonObject();
			boolean strip = !object.has("color") || !object.get("color").getAsString().equals("preserve");

			if (object.has("regex")) {
				try {
					return new StringMatcher(null, Pattern.compile(object.get("regex").getAsString()), strip);
				} catch (PatternSyntaxException e) {
					throw new IllegalArgumentException("bad regex", e);
				}
			}

			String equals = object.get("equals").getAsString();
			return new StringMatcher(strip ? stripCodes(equals) : equals, null, strip);
		}

		boolean matches(Component text) {
			return this.matches(this.strip ? text.getString() : legacy(text));
		}

		boolean matches(String text) {
			String value = this.strip ? stripCodes(text) : text;
			return this.regex != null ? this.regex.matcher(value).matches() : this.equals.equals(value);
		}
	}

	private static String stripCodes(String text) {
		return COLOR_CODES.matcher(text).replaceAll("");
	}

	/** The text with § color codes, the way 1.8 item names looked. */
	private static String legacy(Component text) {
		StringBuilder out = new StringBuilder();
		text.visitUnbounded((style, string) -> {
			if (!string.isEmpty()) {
				out.append(codes(style)).append(string);
			}
			return Optional.empty();
		}, Style.EMPTY);
		return out.toString();
	}

	/** The 16 legacy colors, §0 to §f. */
	private static final int[] LEGACY_COLORS = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

	private static String codes(Style style) {
		StringBuilder codes = new StringBuilder("§r");
		TextColor color = style.getColor();

		if (color != null) {
			for (int i = 0; i < LEGACY_COLORS.length; i++) {
				if (LEGACY_COLORS[i] == color.getValue()) {
					codes.setLength(0);
					codes.append('§').append(Character.forDigit(i, 16));
					break;
				}
			}
		}

		if (style.isBold()) codes.append("§l");
		if (style.isItalic()) codes.append("§o");
		if (style.isUnderlined()) codes.append("§n");
		if (style.isStrikethrough()) codes.append("§m");
		if (style.isObfuscated()) codes.append("§k");
		return codes.toString();
	}

	/** True if a resource pack has any armor texture for this SkyBlock id (for tests and the wardrobe). */
	public static boolean has(String skyblockId) {
		return byId.containsKey(skyblockId.toUpperCase(Locale.ROOT));
	}
}
