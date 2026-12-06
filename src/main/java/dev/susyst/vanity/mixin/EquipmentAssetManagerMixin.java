package dev.susyst.vanity.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.equipment.EquipmentAsset;

import dev.susyst.vanity.render.CustomArmors;
import dev.susyst.vanity.render.PackArmor;

/**
 * Armor you draw yourself (config/vanity/armors) and 1.8-style resource-pack armor layers aren't equipment assets in
 * a pack, so their model layers come from here. Pack armor files are (re)read whenever the armor assets are.
 */
@Mixin(EquipmentAssetManager.class)
public abstract class EquipmentAssetManagerMixin {
	@Inject(method = "get", at = @At("HEAD"), cancellable = true)
	private void vanity$userArmor(ResourceKey<EquipmentAsset> id, CallbackInfoReturnable<EquipmentClientInfo> cir) {
		EquipmentClientInfo info = CustomArmors.userInfo(id);
		if (info == null) info = PackArmor.info(id);
		if (info != null) cir.setReturnValue(info);
	}

	@Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("TAIL"))
	private void vanity$reloadPackArmor(Map<Identifier, EquipmentClientInfo> preparations, ResourceManager manager, ProfilerFiller profiler, CallbackInfo ci) {
		PackArmor.reload(manager);
	}
}
