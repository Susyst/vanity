package dev.susyst.vanity.mixin;

import java.util.Collection;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;

import dev.susyst.vanity.ServerPacks;

/** Remembers where you put server packs, and puts them back there whenever the pack list is rebuilt (like on join). */
@Mixin(PackRepository.class)
public abstract class PackRepositoryMixin {
	@Inject(method = "setSelected", at = @At("HEAD"))
	private void vanity$rememberServerPackSpot(Collection<String> ids, CallbackInfo ci) {
		ServerPacks.remember(ids);
	}

	@Inject(method = "rebuildSelected", at = @At("RETURN"), cancellable = true)
	private void vanity$placeServerPacks(Collection<String> ids, CallbackInfoReturnable<List<Pack>> cir) {
		cir.setReturnValue(ServerPacks.reorder(cir.getReturnValue()));
	}
}
