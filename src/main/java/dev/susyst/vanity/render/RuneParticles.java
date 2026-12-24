package dev.susyst.vanity.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import dev.susyst.vanity.VanityClient;
import dev.susyst.vanity.config.CosmeticSlot;
import dev.susyst.vanity.config.Rune;
import dev.susyst.vanity.config.RuneEffect;
import dev.susyst.vanity.config.RuneShape;
import dev.susyst.vanity.config.SlotSettings;
import dev.susyst.vanity.config.VanityConfig;

/**
 * Armor runes: particle shapes (halo, orbit rings, spiral, wings, aura, trail) around your armor.
 *
 * <p>A shape is a fixed set of evenly spaced points ({@link Rune#detail}). Each point is redrawn once every
 * {@link Rune#length} ticks, staggered so a few are redrawn each tick. So the whole shape is always there and the
 * number of particles stays steady: low detail is a clean dotted outline, high detail a solid one.
 *
 * <p>Particles go straight into the particle engine with their lifetime set, so only you see them and they show even on
 * low particle settings.
 */
public final class RuneParticles {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final double GOLDEN_ANGLE = 2.399963;
	/** Particles in a hit burst, per piece. */
	private static final int BURST_POINTS = 28;

	private static int lastHurtTime;
	/** Animation time per piece; runs faster while sprinting without jumping. */
	private static final float[] PHASE = new float[CosmeticSlot.values().length];
	/** How many particles the last hit burst made (for tests). */
	public static int lastBurstParticles;

	private RuneParticles() {
	}

	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null || client.isPaused()) return;
		if (player.isInvisible() || player.isSpectator()) return;

		VanityConfig config = VanityClient.config();
		if (!config.enabled) return;
		if (!config.runesInFirstPerson && client.options.getCameraType().isFirstPerson()) return;

		// hurtTime jumps up to hurtDuration the tick you take damage, then counts down
		boolean hit = player.hurtTime > lastHurtTime;
		lastHurtTime = player.hurtTime;
		int burst = 0;

		for (CosmeticSlot slot : CosmeticSlot.values()) {
			SlotSettings settings = config.get(slot);
			Rune rune = settings.rune;
			if (!rune.enabled) continue;
			if (settings.onlyWhenWorn && player.getItemBySlot(slot.equipmentSlot).isEmpty()) continue;
			spawn(client, player, slot, rune);
			if (hit && rune.react.hit) burst += burst(client, player, slot, rune);
		}

		if (hit) lastBurstParticles = burst;
	}

	/** Height of a piece's middle, as a share of the player's height. */
	private static double pieceHeight(CosmeticSlot slot) {
		return switch (slot) {
			case HEAD -> 0.85;
			case CHEST -> 0.6;
			case LEGS -> 0.35;
			case FEET -> 0.08;
		};
	}

	/** A ring-and-sphere of the rune's particles flying out from the piece. */
	private static int burst(Minecraft client, LocalPlayer player, CosmeticSlot slot, Rune rune) {
		double cx = player.getX();
		double cy = player.getY() + player.getBbHeight() * pieceHeight(slot);
		double cz = player.getZ();
		float time = player.tickCount * rune.speed;
		int made = 0;

		for (int k = 0; k < BURST_POINTS; k++) {
			// Evenly spread directions on a sphere, flattened a little so it reads as a ring
			double y = 1.0 - 2.0 * (k + 0.5) / BURST_POINTS;
			double r = Math.sqrt(1.0 - y * y);
			double a = k * GOLDEN_ANGLE;
			double speed = 0.28 * (0.8 + 0.4 * RANDOM.nextDouble());
			double vx = Math.cos(a) * r * speed;
			double vy = y * speed * 0.55;
			double vz = Math.sin(a) * r * speed;

			Particle particle = spawn(client, rune, time, k, BURST_POINTS, 1.35F, rune.color, cx + vx, cy + vy, cz + vz, 0, 0, 0);

			if (particle != null) {
				particle.setParticleSpeed(vx, vy, vz);
				particle.setLifetime(12 + RANDOM.nextInt(6));
				made++;
			}
		}

		return made;
	}

	/** One rune particle: a vanilla particle, or your own image for {@link RuneEffect#CUSTOM}. */
	private static Particle spawn(Minecraft client, Rune rune, float time, int point, int points, float sizeScale, int color, double x, double y, double z, double vx, double vy, double vz) {
		if (rune.effect == RuneEffect.CUSTOM) {
			VanityParticle particle = CustomParticles.spawn(client, rune.particle, x, y, z, vx, vy, vz, color, Math.min(4.0F, rune.size * sizeScale));

			if (particle != null) {
				particle.motion(rune);
				return particle;
			}
		}

		return client.particleEngine.createParticle(particle(rune, time, point, points, sizeScale, color), x, y, z, vx, vy, vz);
	}

	private static ParticleOptions particle(Rune rune, float time, int point, int points, float sizeScale, int color) {
		float size = Math.min(4.0F, rune.size * sizeScale);

		return switch (rune.effect) {
			case DUST, CUSTOM -> new DustParticleOptions(color, size);
			case RAINBOW -> new DustParticleOptions(Mth.hsvToRgb((time * 0.008F + (float) point / points) % 1.0F, 0.85F, 1.0F), size);
			case FLAME -> ParticleTypes.FLAME;
			case SOUL_FLAME -> ParticleTypes.SOUL_FIRE_FLAME;
			case COPPER_FLAME -> ParticleTypes.COPPER_FIRE_FLAME;
			case ENCHANT -> ParticleTypes.ENCHANT;
			case SPARKLE -> ParticleTypes.END_ROD;
			case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
			case HEARTS -> ParticleTypes.HEART;
			case MUSIC -> ParticleTypes.NOTE;
			case SNOW -> ParticleTypes.SNOWFLAKE;
			case PETALS -> ParticleTypes.CHERRY_LEAVES;
			case VOID -> ParticleTypes.REVERSE_PORTAL;
			case TOTEM -> ParticleTypes.TOTEM_OF_UNDYING;
			case GLOW -> ParticleTypes.GLOW;
			case SOULS -> ParticleTypes.SCULK_SOUL;
			case FIREFLIES -> ParticleTypes.FIREFLY;
			case SHINE -> ParticleTypes.WAX_ON;
		};
	}

	/** A point of the shape, in player space: x = right, y = up from the feet, z = forward. */
	private record Point(double x, double y, double z) {
	}

	/** A point of a flat shape floating upright behind the back. */
	private static Point behind(double x, double y, double height) {
		return new Point(x, height * 0.68 + y, -0.5);
	}

	/** The height a shape grows from when it's scaled: the ground, the head or the back. */
	private static double anchor(RuneShape shape, double height) {
		return switch (shape) {
			case HALO, CROWN -> height + 0.2;
			case SPIRAL, AURA, TRAIL, TORNADO, SCANNER, GALAXY, MAGIC_CIRCLE -> 0;
			case ORBIT, SPHERE, CUBE -> height * 0.5;
			case WINGS, HEART, STAR, MOON, INFINITY, BUTTERFLY, PICTURE -> height * 0.68;
		};
	}

	private static Point shapePoint(RuneShape shape, int k, int n, float t, double height) {
		return switch (shape) {
			case HALO -> {
				double a = Math.PI * 2 * k / n + t * 0.06;
				yield new Point(Math.cos(a) * 0.36, height + 0.3, Math.sin(a) * 0.36);
			}
			case ORBIT -> {
				// Two tilted rings spinning in opposite directions
				boolean second = (k & 1) == 1;
				int m = (n + 1) / 2;
				double a = Math.PI * 2 * (k / 2) / m + (second ? -t : t) * 0.05;
				double x = Math.cos(a) * 0.85;
				double z = Math.sin(a) * 0.85;
				double tilt = second ? -0.45 : 0.45;
				yield second
						? new Point(x * Math.cos(tilt), height * 0.6 + x * Math.sin(tilt), z)
						: new Point(x, height * 0.6 + z * Math.sin(tilt), z * Math.cos(tilt));
			}
			case SPIRAL -> {
				// Two strands winding up the body, turning slowly
				boolean second = (k & 1) == 1;
				int m = (n + 1) / 2;
				double s = (k / 2 + 0.5) / m;
				double a = s * Math.PI * 4 + (second ? Math.PI : 0) + t * 0.06;
				yield new Point(Math.cos(a) * 0.55, s * height * 1.02, Math.sin(a) * 0.55);
			}
			case WINGS -> {
				// Outline of two wings behind the back, flapping
				double side = (k & 1) == 0 ? 1 : -1;
				int m = (n + 1) / 2;
				double u = (k / 2 + 0.5) / m;
				double flap = 0.16 * Math.sin(t * 0.12);
				double top = height * 0.76 + 0.55 * Math.sin(Math.PI * u * 0.9) - 0.4 * u * u;
				// Every third point is a feather tip below the top edge
				double feather = (k / 2) % 3 == 2 ? 0.3 * u : 0.0;
				yield new Point(side * (0.18 + u), top - feather, -0.3 - (0.25 + flap) * u);
			}
			case AURA -> {
				// Points spread evenly around the body, slowly turning
				double a = k * GOLDEN_ANGLE + t * 0.03;
				yield new Point(Math.cos(a) * 0.62, (k + 0.5) / n * height, Math.sin(a) * 0.62);
			}
			case TRAIL -> {
				double a = Math.PI * 2 * k / n + t * 0.05;
				yield new Point(Math.cos(a) * 0.62, 0.06, Math.sin(a) * 0.62);
			}
			case HEART -> {
				double a = Math.PI * 2 * (k + 0.5) / n;
				double beat = 1.0 + 0.08 * Math.max(0, Math.sin(t * 0.2));
				double x = 16 * Math.pow(Math.sin(a), 3);
				double y = 13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a);
				yield behind(x / 17 * 0.75 * beat, y / 17 * 0.75 * beat, height);
			}
			case STAR -> {
				// Along the ten edges of a five-pointed star, turning slowly
				double s = (double) k / n * 10;
				int edge = (int) s;
				double part = s - edge;
				double a0 = Math.PI / 5 * edge;
				double a1 = Math.PI / 5 * (edge + 1);
				double r0 = edge % 2 == 0 ? 0.85 : 0.36;
				double r1 = edge % 2 == 0 ? 0.36 : 0.85;
				double x = Math.sin(a0) * r0 * (1 - part) + Math.sin(a1) * r1 * part;
				double y = Math.cos(a0) * r0 * (1 - part) + Math.cos(a1) * r1 * part;
				double turn = t * 0.02;
				yield behind(x * Math.cos(turn) - y * Math.sin(turn), x * Math.sin(turn) + y * Math.cos(turn), height);
			}
			case MOON -> {
				// Outer and inner arc of a crescent
				int outer = Math.max(3, n * 3 / 5);
				boolean out = k < outer;
				double s = out ? (k + 0.5) / outer : (k - outer + 0.5) / (n - outer);
				double limit = out ? 2.35 : 1.93;
				double a = Math.PI + (s * 2 - 1) * limit;
				yield out ? behind(Math.cos(a) * 0.7, Math.sin(a) * 0.7, height) : behind(0.265 + Math.cos(a) * 0.56 * 0.95, Math.sin(a) * 0.532, height);
			}
			case INFINITY -> {
				double a = Math.PI * 2 * k / n + t * 0.03;
				double d = 1 + Math.sin(a) * Math.sin(a);
				yield behind(Math.cos(a) / d * 0.95, Math.sin(a) * Math.cos(a) / d * 1.1, height);
			}
			case BUTTERFLY -> {
				// The butterfly curve, with flapping wings
				double a = Math.PI * 2 * (k + 0.5) / n;
				double r = 0.42 * (Math.exp(Math.sin(a)) - 2 * Math.cos(4 * a)) * 0.62;
				double x = Math.cos(a) * r * 1.25;
				double flap = 0.45 + 0.3 * Math.sin(t * 0.15);
				Point p = behind(x, Math.sin(a) * r, height);
				yield new Point(p.x, p.y, p.z - Math.abs(x) * flap);
			}
			case CROWN -> {
				// Five points zigzagging around the head
				double s = (double) k / n;
				double a = Math.PI * 2 * s + t * 0.04;
				double zigzag = Math.abs((s * 5) % 1.0 * 2 - 1);
				yield new Point(Math.cos(a) * 0.38, height + 0.12 + 0.24 * zigzag, Math.sin(a) * 0.38);
			}
			case TORNADO -> {
				double s = (k + 0.5) / n;
				double a = s * Math.PI * 8 + t * 0.2;
				double r = 0.18 + 0.85 * s * s;
				yield new Point(Math.cos(a) * r, s * height * 1.15, Math.sin(a) * r);
			}
			case SCANNER -> {
				double a = Math.PI * 2 * k / n;
				double up = 0.5 - 0.5 * Math.cos(t * 0.06);
				yield new Point(Math.cos(a) * 0.65, up * height * 1.05, Math.sin(a) * 0.65);
			}
			case GALAXY -> {
				// Three spiral arms on the ground
				int arm = k % 3;
				double s = (k / 3 + 1.0) / (n / 3 + 1.0);
				double a = arm * Math.PI * 2 / 3 + s * 3.6 - t * 0.05;
				yield new Point(Math.cos(a) * s * 1.3, 0.08, Math.sin(a) * s * 1.3);
			}
			case MAGIC_CIRCLE -> {
				// A ring with two turning triangles in it, on the ground
				int ring = n / 2;
				if (k < ring) {
					double a = Math.PI * 2 * k / ring - t * 0.03;
					yield new Point(Math.cos(a) * 1.15, 0.06, Math.sin(a) * 1.15);
				}
				double s = (double) (k - ring) / (n - ring) * 6;
				int edge = Math.min(5, (int) s);
				double part = s - edge;
				double base = (edge / 3) * Math.PI / 3 + t * 0.03;
				double a0 = base + Math.PI * 2 / 3 * (edge % 3);
				double a1 = a0 + Math.PI * 2 / 3;
				yield new Point((Math.cos(a0) * (1 - part) + Math.cos(a1) * part) * 1.1, 0.06, (Math.sin(a0) * (1 - part) + Math.sin(a1) * part) * 1.1);
			}
			case SPHERE -> {
				double y = 1 - 2 * (k + 0.5) / n;
				double r = Math.sqrt(1 - y * y);
				double a = k * GOLDEN_ANGLE + t * 0.04;
				yield new Point(Math.cos(a) * r * 1.15, height * 0.5 + y * 1.15, Math.sin(a) * r * 1.15);
			}
			case CUBE -> {
				// Along the twelve edges of a turning box around you
				double s = (k + 0.5) / n * 12;
				int edge = Math.min(11, (int) s);
				double along = (s - edge) * 2 - 1;
				double p = (edge & 1) == 0 ? -1 : 1;
				double q = (edge & 2) == 0 ? -1 : 1;
				double x = edge < 4 ? along : p;
				double y = edge < 4 ? p : edge < 8 ? along : q;
				double z = edge < 8 ? q : along;
				double turn = t * 0.03;
				yield new Point((x * Math.cos(turn) - z * Math.sin(turn)) * 0.65, height * 0.5 + y * height * 0.55, (x * Math.sin(turn) + z * Math.cos(turn)) * 0.65);
			}
			// Drawn from the picture's own points
			case PICTURE -> behind(0, 0, height);
		};
	}

	private static void spawn(Minecraft client, LocalPlayer player, CosmeticSlot slot, Rune rune) {
		int tick = player.tickCount;
		// Sprinting: twice as dense, bigger and faster
		boolean boosted = rune.react.sprint && player.isSprinting();
		float time = PHASE[slot.ordinal()] += rune.speed * (boosted ? 1.6F : 1.0F);
		double height = player.getBbHeight();
		double yaw = Math.toRadians(player.yBodyRot);
		double fx = -Math.sin(yaw);
		double fz = Math.cos(yaw);
		double rx = -fz;
		double rz = fx;
		RuneShape shape = rune.shapeFor(slot);
		PictureShapes.Shape picture = shape == RuneShape.PICTURE ? PictureShapes.find(rune.picture) : null;
		// The picture's file is gone: show the piece's usual shape
		if (shape == RuneShape.PICTURE && picture == null) shape = RuneShape.defaultFor(slot);
		int points = picture == null ? rune.detail : Math.min(picture.dots().size(), rune.detail * 6);
		double anchor = anchor(shape, height);
		int length = boosted ? Math.max(3, rune.length / 2) : rune.length;
		boolean moving = player.getDeltaMovement().horizontalDistance() > 0.03;

		for (int k = 0; k < points; k++) {
			// Each point is redrawn once per `length` ticks, staggered across the points
			if ((tick + k * length / points) % length != 0) continue;

			Point p;
			int color = rune.color;

			if (shape == RuneShape.TRAIL && moving) {
				// While moving, the trail streams out behind your feet
				p = new Point((RANDOM.nextDouble() - 0.5) * 0.5, 0.08 + RANDOM.nextDouble() * 0.1, -0.25 - RANDOM.nextDouble() * 0.3);
			} else if (picture != null) {
				PictureShapes.Dot dot = picture.dots().get(k);
				p = behind(dot.x() * 1.6, dot.y() * 1.6, height);
				if (dot.color() >= 0) color = dot.color();
			} else {
				p = shapePoint(shape, k, points, time, height);
			}

			double scatter = rune.spread * 0.6;
			p = new Point(p.x * rune.shapeSize + (RANDOM.nextDouble() - 0.5) * scatter,
					anchor + (p.y - anchor) * rune.shapeSize + rune.shapeHeight + (RANDOM.nextDouble() - 0.5) * scatter,
					p.z * rune.shapeSize + (RANDOM.nextDouble() - 0.5) * scatter);

			double x = player.getX() + rx * p.x + fx * p.z;
			double y = player.getY() + p.y;
			double z = player.getZ() + rz * p.x + fz * p.z;
			double vx = 0;
			double vy = shape == RuneShape.AURA ? 0.012 : 0;
			double vz = 0;

			// Note particles use the x speed as their color
			if (rune.effect == RuneEffect.MUSIC) vx = (double) k / points;

			Particle particle = spawn(client, rune, time, k, points, boosted ? 1.3F : 1.0F, color, x, y, z, vx, vy, vz);

			if (particle != null) {
				if (rune.rise != 0.0F) particle.setParticleSpeed(0, rune.rise * 0.12, 0);
				// Boosted points are redrawn twice as often but last as long, so the shape is twice as dense
				particle.setLifetime(rune.length + 2);
			}
		}
	}
}
