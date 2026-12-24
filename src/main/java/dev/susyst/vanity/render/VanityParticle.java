package dev.susyst.vanity.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;

/** A particle drawn with one of your own images (config/vanity/particles), animated if it has several frames. */
public final class VanityParticle extends SingleQuadParticle {
	/** Particles made so far (for tests). */
	public static int spawned;
	private final CustomParticles.Entry entry;
	private int frame;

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
		this.lifetime = 20;
		this.setColor(((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F);
	}

	@Override
	public void tick() {
		super.tick();
		int frames = this.entry.frames();
		this.frame = frames <= 1 ? 0 : Math.min(frames - 1, this.age * frames / Math.max(1, this.lifetime));
		// Fade out over the last third
		float left = 1.0F - (float) this.age / Math.max(1, this.lifetime);
		this.setAlpha(Math.min(1.0F, left * 3.0F));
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
