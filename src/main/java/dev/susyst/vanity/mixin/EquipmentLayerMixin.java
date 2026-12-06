package dev.susyst.vanity.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;

import dev.susyst.vanity.render.PackArmor;

/** Resource-pack armor given as 1.8-style layers reads its PNGs from textures/models/armor, like 1.8 did. */
@Mixin(EquipmentClientInfo.Layer.class)
public abstract class EquipmentLayerMixin {
	@Inject(method = "getTextureLocation", at = @At("HEAD"), cancellable = true)
	private void vanity$packLayerTexture(EquipmentClientInfo.LayerType type, CallbackInfoReturnable<Identifier> cir) {
		Identifier location = PackArmor.layerTexture(((EquipmentClientInfo.Layer) (Object) this).textureId(), type);
		if (location != null) cir.setReturnValue(location);
	}
}
