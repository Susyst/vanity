package dev.susyst.vanity.render;

import java.lang.reflect.Method;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.susyst.vanity.config.CosmeticSlot;

/**
 * Works alongside Catharsis, the mod FurfSky Reborn's modern pack runs on. Catharsis picks its armor textures from
 * the armor you really wear; when Vanity shows a look instead (or hides a piece), Catharsis's choice is redone with
 * what Vanity shows, and Vanity's see-through and glowing armor are drawn with Catharsis's textures.
 *
 * Catharsis is optional and not a compile dependency, so everything goes through reflection. If its internals
 * change, this turns itself off and logs one warning.
 */
public final class CatharsisCompat {
	private static final Logger LOGGER = LoggerFactory.getLogger("vanity");
	private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("catharsis");
	/** What Vanity shows in each slot while Catharsis's armor lookup reruns (null = the real item). */
	private static ItemStack[] shown;

	private static boolean ready;
	private static boolean broken;
	private static Object event;
	private static Method setEntity;
	private static Method setState;
	private static Method clear;
	private static Object handler;
	private static Method onExtract;
	private static Method armorState;
	private static Method fromSlot;
	private static Class<?> textureState;
	private static Class<?> modelState;
	private static Method textures;
	private static Method colors;

	/** Catharsis's flat armor textures for a slot: one texture and color per layer. */
	public record Layers(Identifier[] textures, int[] colors) {
	}

	/** Catharsis draws a 3D model in this slot (like FurfSky's helmets). */
	public static final Layers MODEL = new Layers(new Identifier[0], new int[0]);

	/** Times Catharsis's armor lookup was redone for a Vanity look, and Catharsis textures Vanity drew (for tests). */
	public static int refreshes;
	public static int drawn;
	/** What Catharsis showed in each slot after the last refresh: "texture", "model" or "none" (for tests). */
	public static final String[] lastShown = {"none", "none", "none", "none"};

	private CatharsisCompat() {
	}

	public static boolean active() {
		return LOADED && !broken && init();
	}

	private static boolean init() {
		if (ready) return true;

		try {
			Class<?> eventClass = Class.forName("tech.thatgravyboat.skyblockapi.api.events.render.LivingEntityRenderEvent");
			event = eventClass.getField("INSTANCE").get(null);
			setEntity = setter(eventClass, "setEntity", LivingEntity.class);
			setState = setter(eventClass, "setState", LivingEntityRenderState.class);
			clear = eventClass.getMethod("clear");

			Class<?> handlerClass = Class.forName("me.owdding.catharsis.features.armor.ArmorDefinitionRenderStateHandler");
			handler = handlerClass.getField("INSTANCE").get(null);
			onExtract = handlerClass.getDeclaredMethod("onExtractHumanoidState", eventClass);
			onExtract.setAccessible(true);

			armorState = Class.forName("me.owdding.catharsis.hooks.armor.LivingEntityRenderStateHook").getMethod("catharsis$getArmorDefinitionRenderState");
			fromSlot = Class.forName("me.owdding.catharsis.features.armor.ArmorDefinitionRenderState").getMethod("fromSlot", EquipmentSlot.class);
			textureState = Class.forName("me.owdding.catharsis.features.armor.models.ArmorModelState$Texture");
			modelState = Class.forName("me.owdding.catharsis.features.armor.models.ArmorModelState$Bedrock");
			textures = textureState.getMethod("getTextures");
			colors = textureState.getMethod("getColors");
			ready = true;
			LOGGER.info("Vanity: Catharsis found, its armor textures will follow your Vanity looks");
			return true;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			fail(e);
			return false;
		}
	}

	private static Method setter(Class<?> type, String name, Class<?> argument) throws NoSuchMethodException {
		for (Method method : type.getMethods()) {
			if (method.getName().equals(name) && method.getParameterCount() == 1 && method.getParameterTypes()[0].isAssignableFrom(argument)) {
				return method;
			}
		}
		throw new NoSuchMethodException(type.getName() + "." + name);
	}

	private static void fail(Throwable e) {
		broken = true;
		LOGGER.warn("Vanity: couldn't hook into Catharsis ({}); Vanity looks may show Catharsis textures of your real armor", e.toString());
	}

	/**
	 * Redoes Catharsis's armor choice with what Vanity shows in each slot. Called after Vanity has set up its looks
	 * for this frame; does nothing if Vanity shows the real armor everywhere.
	 */
	public static void refresh(LivingEntity entity, LivingEntityRenderState state, ItemStack[] slots) {
		if (!LOADED || broken) return;
		boolean changed = false;
		for (ItemStack stack : slots) changed |= stack != null;
		if (!changed || !init()) return;

		try {
			shown = slots;
			setEntity.invoke(event, entity);
			setState.invoke(event, state);
			onExtract.invoke(handler, event);
			refreshes++;

			for (CosmeticSlot slot : CosmeticSlot.values()) {
				Layers layers = layers(state, slot.equipmentSlot);
				lastShown[slot.ordinal()] = layers == null ? "none" : layers == MODEL ? "model" : "texture";
			}
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			fail(e);
		} finally {
			shown = null;
			try {
				clear.invoke(event);
			} catch (ReflectiveOperationException | RuntimeException ignored) {
			}
		}
	}

	/** Catharsis asks which item is worn in a slot; while refreshing, it gets the one Vanity shows. */
	public static ItemStack itemBySlot(EquipmentSlot slot, ItemStack real) {
		ItemStack[] slots = shown;
		if (slots == null) return real;

		for (CosmeticSlot cosmetic : CosmeticSlot.values()) {
			if (cosmetic.equipmentSlot == slot) {
				ItemStack stack = slots[cosmetic.ordinal()];
				return stack != null ? stack : real;
			}
		}

		return real;
	}

	/** Catharsis's armor in a slot this frame: its textures, {@link #MODEL} for a 3D model, or null for none. */
	public static Layers layers(LivingEntityRenderState state, EquipmentSlot slot) {
		if (!active()) return null;

		try {
			if (!armorState.getDeclaringClass().isInstance(state)) return null;
			Object armor = armorState.invoke(state);
			Object model = armor == null ? null : fromSlot.invoke(armor, slot);
			if (model == null) return null;
			if (modelState.isInstance(model)) return MODEL;
			if (!textureState.isInstance(model)) return null;
			return new Layers((Identifier[]) textures.invoke(model), (int[]) colors.invoke(model));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			fail(e);
			return null;
		}
	}
}
