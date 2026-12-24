package dev.susyst.vanity.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;

import dev.susyst.vanity.ServerPacks;

/** Movable server packs still aren't saved in options.txt: they come from the server each time you join. */
@Mixin(Options.class)
public abstract class OptionsMixin {
	@Shadow
	public List<String> resourcePacks;
	@Shadow
	public List<String> incompatibleResourcePacks;

	@Inject(method = "updateResourcePacks", at = @At("TAIL"))
	private void vanity$skipServerPacks(PackRepository repository, CallbackInfo ci) {
		this.resourcePacks.removeIf(ServerPacks::isServerPack);
		this.incompatibleResourcePacks.removeIf(ServerPacks::isServerPack);
	}
}
