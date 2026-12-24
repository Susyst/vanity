package dev.susyst.vanity.config;

/** How a drawn particle (Vanity's or your own) appears and disappears. */
public enum RuneFade {
	OUT("Fade out"),
	IN_OUT("In and out"),
	TWINKLE("Twinkle"),
	NONE("None");

	public final String label;

	RuneFade(String label) {
		this.label = label;
	}

	/** Opacity at {@code age} (0 = just made, 1 = about to go). */
	public float alpha(float age, int seed) {
		return switch (this) {
			case OUT -> Math.min(1.0F, (1.0F - age) * 3.0F);
			case IN_OUT -> (float) Math.sin(Math.PI * Math.max(0.0F, Math.min(1.0F, age)));
			case TWINKLE -> Math.min(1.0F, (1.0F - age) * 3.0F) * (0.6F + 0.4F * (float) Math.sin(age * 16.0F + seed));
			case NONE -> 1.0F;
		};
	}
}
