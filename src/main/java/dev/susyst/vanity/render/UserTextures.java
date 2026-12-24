package dev.susyst.vanity.render;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Textures made from your own PNGs (custom armors, custom particles). Call on the render thread. */
final class UserTextures {
	private UserTextures() {
	}

	/** Uploads the image and makes it available under the id, replacing whatever was there. */
	static void register(Minecraft client, Identifier id, NativeImage image, String label) {
		client.getTextureManager().registerProvider(id, new ExternalTextureProvider(TextureResources.from2dImage(() -> label + " " + id, image)));
	}

	static void release(Minecraft client, Identifier id) {
		client.getTextureManager().release(id);
	}
}
