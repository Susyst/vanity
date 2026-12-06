package dev.susyst.vanity.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.susyst.vanity.render.CatharsisCompat;

/** Catharsis (FurfSky Reborn's mod), if installed: its armor lookup sees the armor your Vanity look shows. */
@Pseudo
@Mixin(targets = "me.owdding.catharsis.features.armor.ArmorDefinitionRenderStateHandler", remap = false)
public abstract class CatharsisArmorMixin {
	@WrapOperation(method = "updateState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"), require = 0)
	private ItemStack vanity$shownItem(LivingEntity entity, EquipmentSlot slot, Operation<ItemStack> original) {
		return CatharsisCompat.itemBySlot(slot, original.call(entity, slot));
	}
}
