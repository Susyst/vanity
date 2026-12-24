package dev.susyst.vanity.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;

import dev.susyst.vanity.config.Rune;
import dev.susyst.vanity.config.RuneFade;

/** A particle drawn with one of your own images (config/vanity/particles), animated if it has several frames. */
public final class VanityParticle extends SingleQuadParticle {
	/** Particles made so far (for tests). */
	public static int spawned;
	private final CustomParticles.Entry entry;
	private int frame;
	private float baseSize;
	private float spin;
	private float grow;
	private RuneFade fade = RuneFade.OUT;

	VanityParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, CustomParticles.Entry entry, int color, float size) {
		super(level, x, y, z, vx, vy, vz, null);
		this.entry = entry;
		spawned++;
		this.xd = vx;
		this.yd = vy;
		this.zd = vz;
		this.friction = 0.92F;
		this.gravity = 0.0F;
		this.hasPhysics = false;
		this.quadSize = 0.12F * size;
		this.baseSize = this.quadSize;
		this.lifetime = 20;
		this.setColor(((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F);
	}

	/** How it turns, grows and fades. */
	void motion(Rune rune) {
		this.spin = rune.spin * 0.45F;
		this.grow = rune.grow;
		this.fade = rune.fade;
		if (this.spin != 0.0F) this.roll = this.random.nextFloat() * 6.2832F;
		this.oRoll = this.roll;
		this.setAlpha(this.fade.alpha(0.0F, 0));
	}

	@Override
	public void tick() {
		super.tick();
		this.oRoll = this.roll;
		this.roll += this.spin;
		int frames = this.entry.frames();
		this.frame = frames <= 1 ? 0 : Math.min(frames - 1, this.age * frames / Math.max(1, this.lifetime));
		float life = Math.min(1.0F, (float) this.age / Math.max(1, this.lifetime));
		this.quadSize = this.baseSize * Math.max(0.05F, 1.0F + this.grow * life);
		this.setAlpha(Math.max(0.0F, Math.min(1.0F, this.fade.alpha(life, this.hashCode() & 7))));
	}

	@Override
	protected Layer getLayer() {
		return this.entry.layer();
	}

	@Override
	protected float getU0() {
		return 0.0F;
	}

	@Override
	protected float getU1() {
		return 1.0F;
	}

	@Override
	protected float getV0() {
		return (float) this.frame / this.entry.frames();
	}

	@Override
	protected float getV1() {
		return (float) (this.frame + 1) / this.entry.frames();
	}
}
