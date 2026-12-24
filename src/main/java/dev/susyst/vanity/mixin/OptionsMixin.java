package dev.susyst.vanity.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;

import dev.susyst.vanity.ServerPacks;

/**
 * Movable server packs still aren't saved in options.txt: they come from the server each time you join. Vanilla only
 * reloads when the saved list changed, so moving just a server pack asks for the reload itself.
 */
@Mixin(Options.class)
public abstract class OptionsMixin {
	@Shadow
	public List<String> resourcePacks;

	@Inject(method = "updateResourcePacks", at = @At("HEAD"))
	private void vanity$savedPacksBefore(PackRepository repository, CallbackInfo ci, @Share("before") LocalRef<List<String>> before) {
		before.set(List.copyOf(this.resourcePacks));
	}

	@WrapOperation(method = "updateResourcePacks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/repository/Pack;isFixedPosition()Z"))
	private boolean vanity$dontSaveServerPacks(Pack pack, Operation<Boolean> original) {
		return ServerPacks.isServerPack(pack.getId()) || original.call(pack);
	}

	@Inject(method = "updateResourcePacks", at = @At("TAIL"))
	private void vanity$reloadMovedServerPack(PackRepository repository, CallbackInfo ci, @Share("before") LocalRef<List<String>> before) {
		boolean moved = ServerPacks.takeMoved();
		// If the saved list changed too, vanilla has already started the reload
		if (moved && before.get().equals(this.resourcePacks)) Minecraft.getInstance().reloadResourcePacks();
	}
}
