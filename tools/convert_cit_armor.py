#!/usr/bin/env python3
"""
Converts an OptiFine/MCPatcher CIT resource pack of SkyBlock armor (the 1.8.9 kind, like FurfSky) to a pack for
Minecraft 26.4.1.

  Item icons   -> vanilla item model definitions (assets/minecraft/items/<item>.json). They pick a model by the
                  SkyBlock id in the item's custom_data and by its dye color, so icons work without any mod.
  Worn armor   -> vanilla equipment assets (assets/<namespace>/equipment/...) plus Firmament-format overrides
                  (assets/firmskyblock/overrides/armor_models/<id>.json) that tell which asset each SkyBlock id
                  uses. Vanity 0.20+ reads those on 26.4.1 (Firmament reads them too, where it runs).

Rules are matched like OptiFine does: by nbt.ExtraAttributes.id (plain, regex: or pattern:), optionally by
nbt.display.color, and the highest weight wins. Rules that check other NBT are skipped with a warning.

Usage:
  python3 convert_cit_armor.py <pack folder or .zip> <output folder> [--namespace NAME] [--zip OUT.zip]
"""

import argparse
import fnmatch
import io
import json
import os
import re
import shutil
import sys
import tempfile
import zipfile

PACK_FORMAT = 104  # Minecraft 26.4.1 (resource pack format 104)
LEATHER = -6265536  # vanilla undyed leather color
TRIMS = ["quartz", "iron", "netherite", "redstone", "copper", "gold", "emerald", "diamond", "lapis", "amethyst", "resin"]
SLOTS = ["helmet", "chestplate", "leggings", "boots"]
MATERIALS = {"leather": "leather", "chainmail": "chainmail", "golden": "gold", "iron": "iron", "diamond": "diamond", "netherite": "netherite", "copper": "copper"}
# 1.8 numeric item ids for armor
LEGACY_IDS = {}
for _i, _mat in enumerate(["leather", "chainmail", "iron", "diamond", "golden"]):
	for _j, _slot in enumerate(SLOTS):
		LEGACY_IDS[str(298 + _i * 4 + _j)] = f"{_mat}_{_slot}"
LAYER_KEY = re.compile(r"texture\.(leather|chainmail|gold|golden|iron|diamond|netherite)_layer_([12])(_overlay)?$")

warnings = []


def warn(message):
	warnings.append(message)


# ---------------------------------------------------------------- reading the CIT pack

def read_properties(path):
	props = {}
	with open(path, encoding="utf-8", errors="replace") as f:
		for raw in f:
			line = raw.strip()
			if not line or line[0] in "#!":
				continue
			match = re.match(r"([^=:\s]+)\s*[=:\s]\s*(.*)$", line)
			if not match:
				continue
			value = match.group(2).strip()
			value = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), value)
			props[match.group(1).strip()] = value
	return props


def item_name(token):
	token = token.strip()
	if not token:
		return None
	if token in LEGACY_IDS:
		return LEGACY_IDS[token]
	if ":" in token:
		namespace, token = token.split(":", 1)
		if namespace != "minecraft":
			return None
	token = token.replace("gold_", "golden_") if token.startswith("gold_") else token
	return token


def material_of(item):
	for prefix, material in MATERIALS.items():
		if item.startswith(prefix + "_"):
			return material
	return None


def slot_of(item):
	for slot in SLOTS:
		if item.endswith("_" + slot):
			return slot
	return None


def expand_regex(regex):
	"""PREFIX_(A|B)_SUFFIX style regexes into their finite list of ids, or None if the regex is fancier."""
	parts = re.split(r"(\([^()]*\))", regex)
	options = [""]
	for part in parts:
		alternatives = part[1:-1].split("|") if part.startswith("(") and part.endswith(")") else [part]
		for alt in alternatives:
			if re.search(r"[\\.^$*+?{}\[\]|()]", alt):
				return None
		options = [o + a for o in options for a in alternatives]
	return options


class Rule:
	def __init__(self, path, rel, props):
		self.path = path
		self.rel = rel
		self.dir = os.path.dirname(path)
		self.props = props
		self.weight = int(props.get("weight", "0") or 0)
		self.id_spec = props.get("nbt.ExtraAttributes.id")
		self.color = None
		self.ids = []
		self.items = []
		self.kind = None


def load_rules(cit_roots):
	rules = []
	for cit_root in cit_roots:
		for dirpath, _, files in os.walk(cit_root):
			for name in sorted(files):
				if not name.endswith(".properties"):
					continue
				path = os.path.join(dirpath, name)
				rel = os.path.relpath(path, cit_root)[: -len(".properties")]
				props = read_properties(path)
				rule = Rule(path, rel, props)
				rule.root = cit_root

				if not rule.id_spec:
					warn(f"{rel}: no nbt.ExtraAttributes.id, skipped")
					continue
				other_nbt = [k for k in props if k.startswith("nbt.") and k not in ("nbt.ExtraAttributes.id", "nbt.display.color")]
				if other_nbt:
					warn(f"{rel}: checks {', '.join(other_nbt)}, which can't be converted; skipped")
					continue
				if "nbt.display.color" in props:
					try:
						rule.color = int(props["nbt.display.color"]) & 0xFFFFFF
					except ValueError:
						warn(f"{rel}: color {props['nbt.display.color']!r} isn't a number; skipped")
						continue
				if any(k == "model" or k.startswith("model.") for k in props):
					warn(f"{rel}: uses custom models, only textures are converted")

				layer_keys = [k for k in props if LAYER_KEY.match(k)]
				rule.kind = "armor" if props.get("type") == "armor" or layer_keys else "item" if props.get("type", "item") == "item" else None
				if rule.kind is None:
					continue

				items = [item_name(t) for t in props.get("items", props.get("matchItems", "")).split()]
				items = [i for i in items if i and material_of(i) and slot_of(i)]
				if not items:
					# no items= line: guess from the texture keys
					for key in props:
						if key.startswith("texture."):
							guess = item_name(key[len("texture."):].replace("_overlay", ""))
							if guess and material_of(guess) and slot_of(guess):
								items.append(guess)
					if rule.kind == "armor":
						for key in layer_keys:
							material = LAYER_KEY.match(key).group(1)
							prefix = "golden" if material == "gold" else material
							items += [f"{prefix}_{slot}" for slot in SLOTS]
				rule.items = sorted(set(items))
				if not rule.items:
					warn(f"{rel}: no armor items to apply to; skipped")
					continue
				rules.append(rule)
	return rules


def resolve_ids(rules):
	known = {r.id_spec for r in rules if ":" not in r.id_spec}
	for rule in rules:
		spec = rule.id_spec
		kind, _, body = spec.partition(":") if ":" in spec else ("", "", spec)
		if kind == "":
			rule.ids = [spec]
		elif kind in ("regex", "iregex"):
			flags = re.I if kind == "iregex" else 0
			ids = expand_regex(body)
			if ids is None:
				ids = sorted(k for k in known if re.fullmatch(body, k, flags))
			rule.ids = [i.upper() if flags else i for i in ids if re.fullmatch(body, i, flags)]
		elif kind in ("pattern", "ipattern"):
			ids = sorted(k for k in known if (fnmatch.fnmatch(k.lower(), body.lower()) if kind == "ipattern" else fnmatch.fnmatchcase(k, body)))
			rule.ids = ids
		else:
			warn(f"{rule.rel}: unknown id match {spec!r}; skipped")
			rule.ids = []
		if not rule.ids:
			warn(f"{rule.rel}: {spec!r} matches no known ids")


# ---------------------------------------------------------------- writing the 26.3 pack

def sanitize(path):
	path = path.replace("\\", "/").lower()
	path = re.sub(r"\s+", "_", path)
	path = re.sub(r"[^a-z0-9/._-]", "", path)
	return re.sub(r"_+", "_", path).strip("/")


class Writer:
	def __init__(self, out, namespace):
		self.out = out
		self.ns = namespace
		self.copied = {}

	def write_json(self, rel, data):
		path = os.path.join(self.out, rel)
		os.makedirs(os.path.dirname(path), exist_ok=True)
		with open(path, "w", encoding="utf-8") as f:
			json.dump(data, f, indent=1)
			f.write("\n")

	def texture(self, rule, value, kind):
		"""Copies a CIT texture into the new pack under textures/<kind>/ and returns its id (without .png)."""
		value = value.strip()
		if value.endswith(".png"):
			value = value[:-4]
		if "/" not in value or value.startswith("./"):
			source = os.path.join(rule.dir, value[2:] if value.startswith("./") else value)
		elif value.startswith("~/"):
			source = os.path.join(rule.root, "..", value[2:])
		else:
			source = os.path.join(rule.root, "..", "..", value)
		source = os.path.normpath(source) + ".png"
		if not os.path.isfile(source):
			warn(f"{rule.rel}: texture {value!r} not found")
			return None

		rel = os.path.relpath(source, rule.root)[:-4]
		rel = re.sub(r"^(\.\./)+", "", rel.replace("\\", "/"))
		rel = re.sub(r"^(mcpatcher|optifine)/cit/", "", rel.replace("\\", "/"))
		rel = re.sub(r"^equipment/armor/", "", rel)
		rel = re.sub(r"/(models?|icons?)/", "/", rel)
		rel = sanitize(rel)
		target = os.path.join(self.out, "assets", self.ns, "textures", kind, rel + ".png")
		if target not in self.copied:
			os.makedirs(os.path.dirname(target), exist_ok=True)
			copy_png(source, target)
			self.copied[target] = source
		return rel


def copy_png(source, target):
	try:
		from PIL import Image
		with Image.open(source) as image:
			image.convert("RGBA").save(target, optimize=True)
	except ImportError:
		shutil.copyfile(source, target)


def vanilla_item(item):
	"""The 26.4.1 vanilla definition of an armor item (trims, and the leather dye)."""
	def model(name):
		node = {"type": "minecraft:model", "model": "minecraft:item/" + name}
		if item.startswith("leather_"):
			node["tints"] = [{"type": "minecraft:dye", "default": LEATHER}]
		return node
	return {
		"type": "minecraft:select",
		"cases": [{"model": model(f"{item}_{trim}_trim"), "when": "minecraft:" + trim} for trim in TRIMS],
		"fallback": model(item),
		"property": "minecraft:trim_material",
	}


def ordered(rules):
	return sorted(rules, key=lambda r: (-r.weight, r.rel))


def decide(rules):
	"""OptiFine's choice for one item+id: color cases (color -> rule) checked first, then a fallback rule or None."""
	cases = {}
	for rule in ordered(rules):
		if rule.color is None:
			return cases, rule
		cases.setdefault(rule.color, rule)
	return cases, None


def convert(src, out, namespace):
	cit_roots = [p for p in (os.path.join(src, "assets/minecraft/mcpatcher/cit"), os.path.join(src, "assets/minecraft/optifine/cit")) if os.path.isdir(p)]
	if not cit_roots:
		sys.exit("No assets/minecraft/mcpatcher/cit or optifine/cit folder in " + src)
	rules = load_rules(cit_roots)
	resolve_ids(rules)
	writer = Writer(out, namespace)

	# ---- icons
	item_models = {}

	def icon_model(rule, item):
		name = item[: -len("_" + slot_of(item))]
		material_name = name.replace("golden", "gold")
		slot = slot_of(item)
		props = rule.props
		base = props.get(f"texture.{item}") or props.get(f"texture.{material_name}_{slot}") or props.get("texture")
		overlay = props.get(f"texture.{item}_overlay") or props.get(f"texture.{material_name}_{slot}_overlay")
		if not base:
			return None
		leather = item.startswith("leather_")
		base_id = writer.texture(rule, base, "item")
		if base_id is None:
			return None
		layers = [f"{namespace}:item/{base_id}"]
		tinted = False
		if leather and overlay != base:
			tinted = True
			if overlay:
				overlay_id = writer.texture(rule, overlay, "item")
				layers.append(f"{namespace}:item/{overlay_id}" if overlay_id else f"minecraft:item/{item}_overlay")
			else:
				layers.append(f"minecraft:item/{item}_overlay")
		key = tuple(layers)
		if key not in item_models:
			model_name = base_id
			taken = {v for v in item_models.values()}
			n = 2
			while model_name in taken:
				model_name = f"{base_id}_{n}"
				n += 1
			item_models[key] = model_name
			writer.write_json(f"assets/{namespace}/models/item/{model_name}.json", {
				"parent": "minecraft:item/generated",
				"textures": {f"layer{i}": layer for i, layer in enumerate(layers)},
			})
		node = {"type": "minecraft:model", "model": f"{namespace}:item/{item_models[key]}"}
		if tinted:
			node["tints"] = [{"type": "minecraft:dye", "default": LEATHER}]
		return node

	icon_rules = [r for r in rules if r.kind == "item"]
	by_item = {}
	for rule in icon_rules:
		for item in rule.items:
			for sb_id in rule.ids:
				by_item.setdefault(item, {}).setdefault(sb_id, []).append(rule)

	icon_count = 0
	for item in sorted(by_item):
		node = vanilla_item(item)
		for sb_id in sorted(by_item[item], reverse=True):
			cases, fallback = decide(by_item[item][sb_id])
			inner = (icon_model(fallback, item) if fallback else None) or vanilla_item(item)
			case_nodes = []
			for color, rule in cases.items():
				model = icon_model(rule, item)
				if model:
					case_nodes.append({"model": model, "when": color})
			if case_nodes:
				inner = {"type": "minecraft:select", "property": "minecraft:component", "component": "minecraft:dyed_color", "cases": case_nodes, "fallback": inner}
			node = {
				"type": "minecraft:condition",
				"property": "minecraft:component",
				"predicate": "minecraft:custom_data",
				"value": {"id": sb_id},
				"on_true": inner,
				"on_false": node,
			}
			icon_count += 1
		writer.write_json(f"assets/minecraft/items/{item}.json", {"model": node})

	# ---- worn armor
	assets = {}

	def armor_asset(rule, item):
		material = material_of(item)
		cit_material = "gold" if material == "gold" else material
		props = rule.props

		def tex(layer, overlay=False):
			for name in (cit_material, "golden" if material == "gold" else cit_material):
				value = props.get(f"texture.{name}_layer_{layer}{'_overlay' if overlay else ''}")
				if value:
					return value
			return None

		def layers(layer, folder):
			base = tex(layer)
			overlay = tex(layer, True)
			if not base:
				return None
			base_id = writer.texture(rule, base, f"entity/equipment/{folder}")
			if base_id is None:
				return None
			if material == "leather" and overlay != base:
				result = [{"dyeable": {"color_when_undyed": LEATHER}, "texture": f"{namespace}:{base_id}"}]
				overlay_id = writer.texture(rule, overlay, f"entity/equipment/{folder}") if overlay else None
				result.append({"texture": f"{namespace}:{overlay_id}" if overlay_id else "minecraft:leather_overlay"})
				return result
			return [{"texture": f"{namespace}:{base_id}"}]

		humanoid = layers(1, "humanoid")
		leggings = layers(2, "humanoid_leggings")
		if not humanoid and not leggings:
			return None
		data = {"layers": {}}
		if humanoid:
			data["layers"]["humanoid"] = humanoid
		if leggings:
			data["layers"]["humanoid_leggings"] = leggings
		key = json.dumps(data, sort_keys=True)
		if key not in assets:
			first = (humanoid or leggings)[0]["texture"].split(":", 1)[1]
			name = re.sub(r"_layer_[12]", "", first)
			taken = set(assets.values())
			candidate, n = name, 2
			while candidate in taken:
				candidate = f"{name}_{n}"
				n += 1
			assets[key] = candidate
			writer.write_json(f"assets/{namespace}/equipment/{candidate}.json", data)
		return f"{namespace}:{assets[key]}"

	armor_rules = [r for r in rules if r.kind == "armor"]
	ids = sorted({i for r in armor_rules for i in r.ids})
	icon_slots = {}
	for rule in icon_rules:
		for sb_id in rule.ids:
			icon_slots.setdefault(sb_id, set()).update(slot_of(i) for i in rule.items)

	def color_predicate(color):
		return {"firmament:component": {"component": "minecraft:dyed_color", "path": [], "int": color}}

	override_count = 0
	for sb_id in ids:
		slots = icon_slots.get(sb_id) or {s for s in SLOTS if sb_id.endswith("_" + s.upper())} or set(SLOTS)
		per_item = {}
		for rule in armor_rules:
			if sb_id in rule.ids:
				for item in rule.items:
					if slot_of(item) in slots:
						per_item.setdefault(item, []).append(rule)
		tables = {}
		for item, item_rules in per_item.items():
			cases, fallback = decide(item_rules)
			resolved = []
			for color, rule in cases.items():
				asset = armor_asset(rule, item)
				if asset:
					resolved.append((color, asset))
			fallback_asset = (armor_asset(fallback, item) if fallback else None) or "minecraft:" + material_of(item)
			tables[item] = (tuple(resolved), fallback_asset)
		if not tables:
			continue
		if all(not cases and fallback.startswith("minecraft:") for cases, fallback in tables.values()):
			continue

		items = sorted(tables, key=lambda i: (i.startswith("leather_"), i))
		overrides = []
		if len(set(tables.values())) == 1:
			cases, top = tables[items[0]]
			overrides = [{"predicate": color_predicate(c), "model": a} for c, a in cases]
		else:
			top = tables[items[0]][1]
			for item in items:
				cases, fallback = tables[item]
				for color, asset in cases:
					overrides.append({"predicate": {"firmament:item": "minecraft:" + item, **color_predicate(color)}, "model": asset})
				if fallback != top:
					overrides.append({"predicate": {"firmament:item": "minecraft:" + item}, "model": fallback})
		data = {"item_ids": [sb_id], "model": top}
		if overrides:
			data["overrides"] = overrides
		writer.write_json(f"assets/firmskyblock/overrides/armor_models/{sanitize(sb_id)}.json", data)
		override_count += 1

	return rules, icon_count, override_count, len(assets)


def main():
	parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("source", help="the CIT pack: a folder or a .zip")
	parser.add_argument("output", help="folder to write the 26.4.1 pack to (must not exist yet)")
	parser.add_argument("--namespace", default="skyblock_armor", help="namespace for the converted textures")
	parser.add_argument("--description", help="pack description (default: the old one)")
	parser.add_argument("--zip", help="also write the pack as this .zip")
	args = parser.parse_args()

	if os.path.exists(args.output):
		sys.exit(f"{args.output} already exists")
	namespace = sanitize(args.namespace).replace("/", "_")

	with tempfile.TemporaryDirectory() as tmp:
		src = args.source
		if os.path.isfile(src):
			with zipfile.ZipFile(src) as archive:
				for member in archive.infolist():
					target = os.path.realpath(os.path.join(tmp, member.filename))
					if not target.startswith(os.path.realpath(tmp) + os.sep):
						sys.exit(f"Unsafe path in zip: {member.filename}")
				archive.extractall(tmp)
			# the pack may sit in a folder inside the zip
			src = tmp
			if not os.path.isfile(os.path.join(src, "pack.mcmeta")):
				inner = [d for d in os.listdir(tmp) if os.path.isfile(os.path.join(tmp, d, "pack.mcmeta"))]
				if inner:
					src = os.path.join(tmp, inner[0])

		os.makedirs(args.output)
		rules, icons, overrides, assets = convert(src, args.output, namespace)

		description = args.description
		if description is None:
			try:
				with open(os.path.join(src, "pack.mcmeta"), encoding="utf-8-sig") as f:
					old = json.load(f)["pack"].get("description", "")
				if isinstance(old, dict):
					old = old.get("text", "")
				first, _, rest = str(old).partition("\n")
				description = f"{first} (26.4.1)" + ("\n" + rest if rest else "")
			except (OSError, ValueError, KeyError):
				description = "SkyBlock armor (26.4.1)"
		with open(os.path.join(args.output, "pack.mcmeta"), "w", encoding="utf-8") as f:
			json.dump({"pack": {"description": description, "min_format": PACK_FORMAT, "max_format": PACK_FORMAT}}, f, indent=1, ensure_ascii=False)
			f.write("\n")
		for extra in ("pack.png", "credits.txt", "LICENSE", "LICENSE.txt", "license.txt"):
			if os.path.isfile(os.path.join(src, extra)):
				shutil.copyfile(os.path.join(src, extra), os.path.join(args.output, extra))

	if args.zip:
		with zipfile.ZipFile(args.zip, "w", zipfile.ZIP_DEFLATED) as archive:
			for dirpath, _, files in os.walk(args.output):
				for name in sorted(files):
					path = os.path.join(dirpath, name)
					archive.write(path, os.path.relpath(path, args.output))

	print(f"{len(rules)} CIT rules -> {icons} icon cases, {overrides} worn-armor overrides, {assets} armor assets")
	for message in warnings:
		print("warning:", message)


if __name__ == "__main__":
	main()
