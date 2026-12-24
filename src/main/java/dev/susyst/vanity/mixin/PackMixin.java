package dev.susyst.vanity.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.packs.repository.Pack;

import dev.susyst.vanity.ServerPacks;

/** Server resource packs aren't pinned to the top, so the Resource Packs screen lets you move them. */
@Mixin(Pack.class)
public abstract class PackMixin {
	@Inject(method = "isFixedPosition", at = @At("HEAD"), cancellable = true)
	private void vanity$movableServerPack(CallbackInfoReturnable<Boolean> cir) {
		if (ServerPacks.movable((Pack) (Object) this)) cir.setReturnValue(false);
	}
}
