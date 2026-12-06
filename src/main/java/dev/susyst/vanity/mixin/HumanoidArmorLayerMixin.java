package dev.susyst.vanity.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

import dev.susyst.vanity.render.PackArmor;

/** Worn SkyBlock armor uses the armor texture a resource pack gives its SkyBlock id (on everyone, not just you). */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
	@ModifyExpressionValue(method = "renderArmorPiece", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
	private Object vanity$packArmor(Object original, @Local(argsOnly = true) ItemStack stack) {
		return original instanceof Equippable equippable ? PackArmor.equippable(stack, equippable) : original;
	}
}
