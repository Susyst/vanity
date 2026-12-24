package dev.susyst.vanity.render;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Render types for Vanity's own armor passes: a full-bright glow and see-through armor. */
public final class VanityRenderTypes {
	private VanityRenderTypes() {
	}

	/** Lit and translucent: see-through armor, and trims redrawn over a glow. */
	public static RenderType armorTranslucent(Identifier texture) {
		return RenderTypes.entityTranslucent(texture);
	}

	/** Full-bright and translucent, drawn over the armor the game already drew. */
	public static RenderType armorGlow(Identifier texture) {
		return RenderTypes.entityTranslucentEmissive(texture);
	}
}
