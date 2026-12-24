package dev.susyst.vanity.config;

/** A particle effect worn on an armor piece, like a SkyBlock rune but bigger. */
public final class Rune {
	public boolean enabled;
	public RuneEffect effect = RuneEffect.DUST;
	/** Null means the slot's default shape. */
	public RuneShape shape;
	/** Your shape image (file name without .png in config/vanity/shapes), for {@link RuneShape#PICTURE}. */
	public String picture = "";
	/** Your particle image (file name without .png in config/vanity/particles), for {@link RuneEffect#CUSTOM}. */
	public String particle = "";
	/** RGB color for dust, and the tint of your own particles (white keeps their colors). */
	public int color = 0x5BD2FF;
	/** Dust particle size, 0.5 to 3. */
	public float size = 1.2F;
	/** How many evenly spaced points make up the shape, 6 to 40. The whole shape is always drawn. */
	public int detail = 16;
	/** How long each point lasts in ticks before it's redrawn at the shape's new position. */
	public int length = 12;
	/** Animation speed. */
	public float speed = 1.0F;
	/** Burst when you get hit, and/or stronger while sprinting. */
	public RuneReaction react = RuneReaction.BOTH;

	/** Drift up (+) or down (-). */
	public float rise;
	/** How much points scatter away from the shape, 0 to 1. */
	public float spread;
	/** Scale and height of the whole shape. */
	public float shapeSize = 1.0F;
	public float shapeHeight;
	/** Turning speed, growth over its life (-1 shrinks away, +1 doubles) and fade: for drawn particles. */
	public float spin;
	public float grow;
	public RuneFade fade = RuneFade.OUT;

	public void resetMotion() {
		this.rise = 0.0F;
		this.spread = 0.0F;
		this.shapeSize = 1.0F;
		this.shapeHeight = 0.0F;
		this.spin = 0.0F;
		this.grow = 0.0F;
		this.fade = RuneFade.OUT;
	}

	public RuneShape shapeFor(CosmeticSlot slot) {
		return this.shape != null ? this.shape : RuneShape.defaultFor(slot);
	}

	public Rune copy() {
		Rune copy = new Rune();
		copy.enabled = this.enabled;
		copy.effect = this.effect;
		copy.particle = this.particle;
		copy.shape = this.shape;
		copy.picture = this.picture;
		copy.rise = this.rise;
		copy.spread = this.spread;
		copy.shapeSize = this.shapeSize;
		copy.shapeHeight = this.shapeHeight;
		copy.spin = this.spin;
		copy.grow = this.grow;
		copy.fade = this.fade;
		copy.color = this.color;
		copy.size = this.size;
		copy.detail = this.detail;
		copy.length = this.length;
		copy.speed = this.speed;
		copy.react = this.react;
		return copy;
	}

	void sanitize() {
		if (this.effect == null) this.effect = RuneEffect.DUST;
		if (this.react == null) this.react = RuneReaction.BOTH;
		if (this.particle == null) this.particle = "";
		if (this.picture == null) this.picture = "";
		if (this.fade == null) this.fade = RuneFade.OUT;
		this.rise = Cosmetics.clamp(this.rise, -1.0F, 1.0F, 0.0F);
		this.spread = Cosmetics.clamp(this.spread, 0.0F, 1.0F, 0.0F);
		this.shapeSize = Cosmetics.clamp(this.shapeSize, 0.5F, 2.0F, 1.0F);
		this.shapeHeight = Cosmetics.clamp(this.shapeHeight, -1.0F, 1.0F, 0.0F);
		this.spin = Cosmetics.clamp(this.spin, -1.0F, 1.0F, 0.0F);
		this.grow = Cosmetics.clamp(this.grow, -1.0F, 1.0F, 0.0F);
		this.color &= 0xFFFFFF;
		if (!Float.isFinite(this.size)) this.size = 1.2F;
		this.size = Math.max(0.5F, Math.min(3.0F, this.size));
		if (this.detail <= 0) this.detail = 16;
		this.detail = Math.max(6, Math.min(40, this.detail));
		if (this.length <= 0) this.length = 12;
		this.length = Math.max(4, Math.min(40, this.length));
		if (!Float.isFinite(this.speed)) this.speed = 1.0F;
		this.speed = Math.max(0.25F, Math.min(3.0F, this.speed));
	}
}
