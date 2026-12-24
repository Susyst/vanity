package dev.susyst.vanity.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.phys.AABB;

import dev.susyst.vanity.VanityClient;
import dev.susyst.vanity.config.CosmeticSlot;
import dev.susyst.vanity.config.SlotSettings;
import dev.susyst.vanity.config.TrimLayer;
import dev.susyst.vanity.config.Trims;

/**
 * Draws what the vanilla armor layer can't: see-through and glowing armor, glowing trims, custom trim designs, and
 * fitted cosmetic items (attached to the body parts so they follow animations).
 */
public final class VanityLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	/** Draw order after the vanilla armor and trim: see-through armor, glow, trim, shine, then designs on top. */
	private static final int ARMOR_ORDER = 6;
	private static final int GLOW_ORDER = 10;
	private static final int TRIM_ORDER = 11;
	private static final int GLINT_ORDER = 12;
	private static final int DESIGN_ORDER = 14;
	private static final int DESIGN_GLOW_ORDER = 20;
	/** Custom armor glow parts (over the armor, under the trim). */
	private static final int CUSTOM_GLOW_ORDER = 9;
	/** Trim glow is a soft full-bright layer blended over the normal trim; 100% on the slider is this much. */
	private static final float MAX_TRIM_GLOW = 0.45F;

	private final ArmorModelSet<PlayerModel> armorModels;
	private final EquipmentAssetManager equipmentAssets;

	public VanityLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, ArmorModelSet<PlayerModel> armorModels, EquipmentAssetManager equipmentAssets) {
		super(parent);
		this.armorModels = armorModels;
		this.equipmentAssets = equipmentAssets;
	}

	private static int withAlpha(int color, float alpha) {
		int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
		return a << 24 | (color & 0xFFFFFF);
	}

	private static EquipmentClientInfo.LayerType layerType(CosmeticSlot slot) {
		return slot == CosmeticSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
	}

	/** The grayscale vanilla trim pattern texture, tinted by color when drawn. */
	private static Identifier trimTexture(Identifier pattern, EquipmentClientInfo.LayerType layerType) {
		return pattern.withPath(path -> "textures/" + layerType.trimAssetPrefix() + "/" + path + ".png");
	}

	/** Same coloring rule as vanilla: dyeable layers use the dye (or their undyed color), others are white. */
	private static int layerColor(EquipmentClientInfo.Layer layer, int dyeColor) {
		Optional<EquipmentClientInfo.Dyeable> dyeable = layer.dyeable();
		if (dyeable.isEmpty()) return 0xFFFFFFFF;
		if (dyeColor != 0) return 0xFF000000 | dyeColor;
		return dyeable.get().colorWhenUndyed().map(c -> 0xFF000000 | c).orElse(0);
	}

	private static int trimColor(ArmorTrim trim) {
		for (String name : Trims.MATERIALS) {
			if (trim.material().is(Identifier.withDefaultNamespace(name))) return Trims.materialColor(name);
		}

		return 0xFFFFFF;
	}

	/**
	 * See-through armor (drawn instead of the vanilla pass) and glowing armor (a full-bright copy on top). Whenever the
	 * armor is redrawn, its trim and enchantment shine are redrawn on top too, so the glow doesn't hide them.
	 */
	private void submitArmor(CosmeticSlot slot, VanityRenderData data, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, AvatarRenderState state) {
		int i = slot.ordinal();
		ItemStack stack = data.armor[i];
		EquipmentClientInfo.LayerType layerType = layerType(slot);
		int dye = DyedItemColor.getOrDefault(stack, 0);

		// The textures to redraw, with their colors: Catharsis's (FurfSky Reborn) if it textures this piece,
		// otherwise the armor's own layers
		List<Identifier> textures = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		CatharsisCompat.Layers catharsis = CatharsisCompat.layers(state, slot.equipmentSlot);

		if (catharsis == CatharsisCompat.MODEL) {
			return; // a 3D model Catharsis draws itself
		} else if (catharsis != null) {
			for (int k = 0; k < catharsis.textures().length; k++) {
				textures.add(catharsis.textures()[k]);
				colors.add(ARGB.opaque(catharsis.colors()[k]));
			}
			CatharsisCompat.drawn++;
		} else {
			Equippable equippable = PackArmor.equippable(stack, stack.get(DataComponents.EQUIPPABLE));
			if (equippable == null || equippable.assetId().isEmpty()) return;

			for (EquipmentClientInfo.Layer layer : this.equipmentAssets.get(equippable.assetId().get()).getLayers(layerType)) {
				int color = layerColor(layer, dye);
				if (color == 0) continue;
				textures.add(layer.getTextureLocation(layerType));
				colors.add(color);
			}
		}

		PlayerModel model = this.armorModels.get(slot.equipmentSlot);
		ArmorTrim trim = stack.get(DataComponents.TRIM);
		float opacity = data.opacity[i];
		float glow = data.glow[i];
		boolean seeThrough = opacity < 0.995F;
		boolean glowing = glow > 0.005F;

		if (seeThrough) {
			for (int k = 0; k < textures.size(); k++) {
				RenderType type = VanityRenderTypes.armorTranslucent(textures.get(k));
				collector.order(ARMOR_ORDER).submitModel(model, state, poseStack, type, lightCoords, OverlayTexture.NO_OVERLAY, withAlpha(colors.get(k), opacity), (UvMapping) null, state.outlineColor);
			}
		}

		int tint = data.glowTint[i];

		if (glowing) {
			for (int k = 0; k < textures.size(); k++) {
				int color = tint >= 0 ? tint : colors.get(k);
				RenderType type = VanityRenderTypes.armorGlow(textures.get(k));
				collector.order(GLOW_ORDER).submitModel(model, state, poseStack, type, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, withAlpha(color, glow * opacity), (UvMapping) null, 0);
			}
		}

		if (trim != null) {
			Identifier texture = trimTexture(trim.pattern().value().assetId(), layerType);
			int color = trimColor(trim);

			// The game's own trim is under the see-through/glowing armor, so draw it again on top
			if (seeThrough || glowing) {
				collector.order(TRIM_ORDER).submitModel(model, state, poseStack, VanityRenderTypes.armorTranslucent(texture), lightCoords, OverlayTexture.NO_OVERLAY, withAlpha(color, opacity), (UvMapping) null, 0);
			}

			float trimGlow = data.trimGlow[i];

			if (trimGlow > 0.005F) {
				collector.order(TRIM_ORDER + 1).submitModel(model, state, poseStack, VanityRenderTypes.armorGlow(texture), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, withAlpha(tint >= 0 ? tint : color, trimGlow * MAX_TRIM_GLOW * opacity), (UvMapping) null, 0);
			}
		}

		if (stack.hasFoil() && (seeThrough || glowing)) {
			collector.order(GLINT_ORDER).submitModel(model, state, poseStack, RenderTypes.trimmedArmorGlint(), lightCoords, OverlayTexture.NO_OVERLAY, -1, (UvMapping) null, 0);
		}
	}

	/** Each design layer is a vanilla trim pattern texture tinted with the layer's color; glowing if trim glow is on. */
	private void submitDesign(CosmeticSlot slot, VanityRenderData data, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, AvatarRenderState state) {
		int i = slot.ordinal();
		TrimLayer[] layers = data.designs[i];
		PlayerModel model = this.armorModels.get(slot.equipmentSlot);
		EquipmentClientInfo.LayerType layerType = layerType(slot);
		float opacity = data.opacity[i];
		float glow = data.trimGlow[i];

		for (int k = 0; k < layers.length; k++) {
			Identifier pattern = Identifier.tryParse(layers[k].pattern);
			if (pattern == null) continue;

			Identifier texture = trimTexture(pattern, layerType);
			RenderType type = opacity < 0.995F ? VanityRenderTypes.armorTranslucent(texture) : RenderTypes.armorTrim(texture, false);
			collector.order(DESIGN_ORDER + k).submitModel(model, state, poseStack, type, lightCoords, OverlayTexture.NO_OVERLAY, withAlpha(layers[k].color, opacity), (UvMapping) null, state.outlineColor);

			if (glow > 0.005F) {
				collector.order(DESIGN_GLOW_ORDER + k).submitModel(model, state, poseStack, VanityRenderTypes.armorGlow(texture), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, withAlpha(layers[k].color, glow * MAX_TRIM_GLOW * opacity), (UvMapping) null, 0);
			}
		}
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, AvatarRenderState state, float yRot, float xRot) {
		VanityRenderData data = state.getData(VanityClient.RENDER_DATA);
		if (data == null) return;

		PlayerModel model = this.getParentModel();
		Accessories.submit(data.accessories, model, poseStack, submitNodeCollector, lightCoords, state);

		for (CosmeticSlot slot : CosmeticSlot.values()) {
			int i = slot.ordinal();

			if (!data.armor[i].isEmpty()) {
				this.submitArmor(slot, data, poseStack, submitNodeCollector, lightCoords, state);
			}

			CustomArmors.Armor custom = data.custom[i];

			if (custom != null) {
				float opacity = data.opacity[i];

				// The design's glowing parts, full-bright over the armor (some breathe slowly)
				if (custom.glow()) {
					float pulse = custom.pulse() ? 0.78F + 0.22F * net.minecraft.util.Mth.sin(state.ageInTicks * 0.12F) : 1.0F;
					EquipmentClientInfo.LayerType layerType = layerType(slot);
					submitNodeCollector.order(CUSTOM_GLOW_ORDER).submitModel(this.armorModels.get(slot.equipmentSlot), state, poseStack,
							VanityRenderTypes.armorGlow(custom.glowTexture(layerType)), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
							withAlpha(0xFFFFFF, pulse * opacity), (UvMapping) null, 0);
				}
			}

			if (data.designs[i].length > 0) {
				this.submitDesign(slot, data, poseStack, submitNodeCollector, lightCoords, state);
			}

			if (!data.active[i]) continue;

			ItemStackRenderState item = data.items[i];
			SlotSettings settings = data.settings[i];
			AABB bounds = item.getModelBoundingBox();

			for (ArmorFit.Target target : ArmorFit.targets(slot, settings.mode)) {
				ModelPart part = target.part(model);
				if (!part.visible) continue;

				poseStack.pushPose();
				model.root().translateAndRotate(poseStack);
				part.translateAndRotate(poseStack);
				ArmorFit.apply(poseStack, target.box(part), bounds, settings);
				item.submit(poseStack, submitNodeCollector, lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
				poseStack.popPose();
			}
		}
	}
}
