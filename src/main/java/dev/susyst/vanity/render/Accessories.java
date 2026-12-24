package dev.susyst.vanity.render;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Matrix4f;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;

import dev.susyst.vanity.VanityClient;
import dev.susyst.vanity.config.Accessory;
import dev.susyst.vanity.config.Cosmetics;

/** Draws the 3D cosmetics: hats and face pieces on the head, wings and packs on the back, and a pet by the shoulder. */
public final class Accessories {
	private static final float PIXEL = 1.0F / 16.0F;
	private static final Map<String, ItemStack> STACKS = new HashMap<>();

	private Accessories() {
	}

	/** The models to draw this frame. */
	public static final class Data {
		private static final int SPOTS = Accessory.Spot.values().length;
		public final ItemStackRenderState[] models = new ItemStackRenderState[SPOTS];
		/** The left wing. */
		public final ItemStackRenderState leftWing = new ItemStackRenderState();
		public final Cosmetics.Piece[] pieces = new Cosmetics.Piece[SPOTS];

		public Data() {
			for (int i = 0; i < SPOTS; i++) this.models[i] = new ItemStackRenderState();
		}

		public void clear() {
			for (int i = 0; i < SPOTS; i++) {
				this.models[i].clear();
				this.pieces[i] = null;
			}
			this.leftWing.clear();
		}
	}

	private static ItemStack model(String name, int color) {
		if (STACKS.size() > 256) STACKS.clear();
		return STACKS.computeIfAbsent(name + "#" + color, key -> {
			ItemStack stack = new ItemStack(Items.PAPER);
			stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("vanity", "cosmetic/" + name));
			stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
			return stack;
		});
	}

	/** The first weapon on the hotbar that isn't in your hand, with its skin. */
	private static ItemStack sheathed(LivingEntity entity) {
		if (!(entity instanceof Player player)) return ItemStack.EMPTY;
		Inventory inventory = player.getInventory();

		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack != player.getMainHandItem() && SwingTrails.isWeapon(stack)) return ItemSkins.skinned(stack);
		}

		return ItemStack.EMPTY;
	}

	public static void extract(Data data, LivingEntity entity, ItemModelResolver resolver) {
		data.clear();
		if (!VanityClient.config().enabled) return;

		for (Accessory.Spot spot : Accessory.Spot.values()) {
			Cosmetics.Piece piece = VanityClient.config().cosmetics.get(spot);
			if (piece.item == null) continue;
			int i = spot.ordinal();
			String name = piece.item.name().toLowerCase(Locale.ROOT);

			if (piece.item.wings()) {
				resolver.updateForLiving(data.models[i], model(name + "_right", piece.shownColor()), ItemDisplayContext.NONE, entity);
				resolver.updateForLiving(data.leftWing, model(name + "_left", piece.shownColor()), ItemDisplayContext.NONE, entity);
			} else {
				ItemStack stack = piece.item == Accessory.SHEATHED ? sheathed(entity) : model(name, piece.shownColor());
				if (stack.isEmpty()) continue;
				resolver.updateForLiving(data.models[i], stack, ItemDisplayContext.NONE, entity);
			}

			data.pieces[i] = piece;
		}
	}

	public static void submit(Data data, PlayerModel model, PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state) {
		if (state.isInvisible) return;

		for (Accessory.Spot spot : Accessory.Spot.values()) {
			Cosmetics.Piece piece = data.pieces[spot.ordinal()];
			if (piece == null) continue;
			ItemStackRenderState item = data.models[spot.ordinal()];
			pose.pushPose();
			model.root().translateAndRotate(pose);

			// The models are drawn around their center (8 8 8), so move that to the top of the head or middle of the body
			switch (spot) {
				case HAT, FACE -> attach(pose, model.head, -8.0F);
				case BACK -> attach(pose, model.body, 6.0F);
				case PET -> {
					float bob = (float) Math.sin(state.ageInTicks * 0.09F);
					pose.translate(14 * PIXEL, (-9 + bob * 1.5F) * PIXEL, 2 * PIXEL);
					pose.mulPose(new Matrix4f().rotation(Axis.ZP.rotationDegrees(180.0F + 5.0F * (float) Math.sin(state.ageInTicks * 0.05F))));
				}
			}

			pose.translate(0.0F, piece.height * PIXEL, -piece.forward * PIXEL);
			float size = piece.size * (spot == Accessory.Spot.PET ? 0.6F : 1.0F);
			pose.scale(size, size, size);

			if (piece.item.wings()) {
				// Half open at rest, beating wider the faster you move
				float beat = (float) Math.sin(state.ageInTicks * 0.16F) * (9.0F + 14.0F * Math.min(1.0F, state.walkAnimationSpeed));
				wing(pose, collector, item, -(28.0F + beat), light, state);
				wing(pose, collector, data.leftWing, 28.0F + beat, light, state);
			} else {
				if (piece.item == Accessory.SHEATHED) {
					// Handle over the shoulder, blade pointing down
					pose.translate(0.0F, 0.0F, 3.7F * PIXEL);
					pose.mulPose(new Matrix4f().rotation(Axis.ZP.rotationDegrees(180.0F)));
					pose.scale(1.15F, 1.15F, 1.15F);
				}
				item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
			}

			pose.popPose();
		}
	}

	private static void attach(PoseStack pose, ModelPart part, float y) {
		part.translateAndRotate(pose);
		pose.translate(0.0F, y * PIXEL, 0.0F);
		// Player models are upside down compared to item models
		pose.mulPose(new Matrix4f().rotation(Axis.ZP.rotationDegrees(180.0F)));
	}

	/** One wing turned around its hinge at the middle of the back. */
	private static void wing(PoseStack pose, SubmitNodeCollector collector, ItemStackRenderState wing, float degrees, int light, AvatarRenderState state) {
		pose.pushPose();
		pose.translate(0.0F, 0.0F, 3.0F * PIXEL);
		pose.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(degrees)));
		pose.translate(0.0F, 0.0F, -3.0F * PIXEL);
		wing.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
	}
}
