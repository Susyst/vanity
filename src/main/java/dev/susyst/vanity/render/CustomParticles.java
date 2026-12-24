package dev.susyst.vanity.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.mojang.blaze3d.platform.NativeImage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.resources.Identifier;

/**
 * Particles you draw yourself, loaded from config/vanity/particles/<name>.png and usable as a rune effect. A square
 * image is one frame; a tall image of square frames stacked top to bottom plays as an animation.
 */
public final class CustomParticles {
	private static final Logger LOGGER = LoggerFactory.getLogger("vanity");
	private static final int MAX_PARTICLES = 64;
	private static final int MAX_SIZE = 256;
	private static final int MAX_FRAMES = 64;

	/** One of your particles: its id (file name), display name, texture and frame count. */
	public record Entry(String id, String name, Identifier texture, int frames, SingleQuadParticle.Layer layer, boolean user) {
	}

	/** Vanity's own drawn particles (assets/vanity/particle_art), listed before yours with ids starting "vanity.". */
	private static final String[] BUILT_IN = {"sparkle", "heart", "snowflake", "petal", "bubble", "feather", "butterfly", "moon", "pixel"};
	private static final List<Entry> PARTICLES = new ArrayList<>();
	private static String lastScan = "";

	private CustomParticles() {
	}

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("vanity").resolve("particles");
	}

	public static List<Entry> all() {
		return List.copyOf(PARTICLES);
	}

	public static int indexOf(String id) {
		for (int i = 0; i < PARTICLES.size(); i++) {
			if (PARTICLES.get(i).id().equals(id)) return i;
		}
		return -1;
	}

	public static Entry find(String id) {
		int index = indexOf(id);
		return index < 0 ? null : PARTICLES.get(index);
	}

	/** Looks for particle PNGs (making the folder with a note and two examples the first time). Cheap when nothing changed. */
	public static void reload(Minecraft client) {
		Path folder = folder();

		try {
			if (!Files.isDirectory(folder)) createFolder(folder);
			List<Path> files = new ArrayList<>();

			try (Stream<Path> list = Files.list(folder)) {
				list.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png") && Files.isRegularFile(path))
						.sorted().limit(MAX_PARTICLES).forEach(files::add);
			}

			StringBuilder scan = new StringBuilder("v1;");
			for (Path file : files) scan.append(file.getFileName()).append(Files.getLastModifiedTime(file).toMillis()).append(';');
			if (scan.toString().equals(lastScan)) return;
			lastScan = scan.toString();

			for (Entry entry : PARTICLES) UserTextures.release(client, entry.texture());
			PARTICLES.clear();

			for (String name : BUILT_IN) loadBuiltIn(client, name);
			for (Path file : files) load(client, file);
			LOGGER.info("Vanity: loaded {} custom particle(s) from {}", PARTICLES.size() - BUILT_IN.length, folder);
		} catch (IOException e) {
			LOGGER.warn("Vanity: couldn't read custom particles from {}", folder, e);
		}
	}

	private static void loadBuiltIn(Minecraft client, String name) {
		try (InputStream in = CustomParticles.class.getResourceAsStream("/assets/vanity/particle_art/" + name + ".png")) {
			if (in == null) throw new IOException("missing");
			add(client, "vanity." + name, prettyName(name), NativeImage.read(in), false);
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Vanity: couldn't load built-in particle {}", name, e);
		}
	}

	private static void add(Minecraft client, String id, String name, NativeImage image, boolean user) {
		int frames = image.getHeight() / image.getWidth();
		Identifier texture = Identifier.fromNamespaceAndPath("vanity", "textures/particle/user/" + id + ".png");
		UserTextures.register(client, texture, image, "Vanity custom particle");
		SingleQuadParticle.Layer layer = new SingleQuadParticle.Layer(true, texture, SingleQuadParticle.Layer.TRANSLUCENT.pipelineProvider());
		PARTICLES.add(new Entry(id, name, texture, frames, layer, user));
	}

	private static void load(Minecraft client, Path file) {
		String fileName = file.getFileName().toString();
		String stem = fileName.substring(0, fileName.length() - 4);
		String id = stem.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");

		try (InputStream in = Files.newInputStream(file)) {
			NativeImage image = NativeImage.read(in);
			int width = image.getWidth();
			int height = image.getHeight();

			if (width > MAX_SIZE || height % width != 0 || height / width > MAX_FRAMES) {
				LOGGER.warn("Vanity: {} is {}x{}; particles must be square (up to {}px), or square frames stacked top to bottom", file, width, height, MAX_SIZE);
				image.close();
				return;
			}

			add(client, id, prettyName(stem), image, true);
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Vanity: couldn't load custom particle {}", file, e);
		}
	}

	static String prettyName(String stem) {
		String spaced = stem.replace('_', ' ').replace('-', ' ').trim();
		return spaced.isEmpty() ? stem : Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
	}

	/** Spawns one of your particles. Returns null if it isn't loaded (the file was removed). */
	public static VanityParticle spawn(Minecraft client, String id, double x, double y, double z, double vx, double vy, double vz, int color, float size) {
		Entry entry = find(id);
		ClientLevel level = client.level;
		if (entry == null || level == null) return null;
		VanityParticle particle = new VanityParticle(level, x, y, z, vx, vy, vz, entry, color, size);
		client.particleEngine.add(particle);
		return particle;
	}

	private static void createFolder(Path folder) throws IOException {
		Files.createDirectories(folder);
		Files.writeString(folder.resolve("README.txt"), """
				Your own particles for Vanity runes.

				Put PNG images here, then pick them in the wardrobe: Rune page -> Effect -> "Yours: <name>".
				- A square image (16x16 is plenty, up to 256x256) is one particle.
				- A tall image of square frames stacked top to bottom (16x64 = 4 frames) plays as an animation
				  over each particle's life.
				- Transparent pixels stay see-through. The rune's color tints the image; white keeps your colors.
				- The file name is the name in the list (star_burst.png -> "Star burst").
				Reopen the wardrobe after adding or changing a file.
				""", StandardCharsets.UTF_8);
		writeExample(folder.resolve("star.png"), false);
		writeExample(folder.resolve("pulse.png"), true);
	}

	/** Two starter particles: a four-point star, and a ring that pulses over 4 frames. */
	private static void writeExample(Path file, boolean animated) throws IOException {
		int size = 16;
		int frames = animated ? 4 : 1;

		try (NativeImage image = new NativeImage(size, size * frames, true)) {
			for (int f = 0; f < frames; f++) {
				for (int y = 0; y < size; y++) {
					for (int x = 0; x < size; x++) {
						double dx = x - 7.5;
						double dy = y - 7.5;
						double d = Math.sqrt(dx * dx + dy * dy);
						int alpha;

						if (animated) {
							double radius = 2.5 + f * 1.6;
							alpha = (int) Math.max(0, 255 * (1.0 - Math.abs(d - radius) / 1.3) * (1.0 - f * 0.18));
						} else {
							double star = Math.min(Math.abs(dx), Math.abs(dy)) * 2.2 + d * 0.35;
							alpha = (int) Math.max(0, Math.min(255, 255 * (1.0 - star / 4.0)));
						}

						// NativeImage stores ABGR
						image.setPixel(x, f * size + y, (alpha << 24) | 0xFFFFFF);
					}
				}
			}

			image.writeToFile(file);
		}
	}
}
