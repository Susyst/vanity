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

/** Rune shapes you draw yourself: the pixels of config/vanity/shapes/<name>.png become points behind your back. */
public final class PictureShapes {
	private static final Logger LOGGER = LoggerFactory.getLogger("vanity");
	private static final int MAX_SHAPES = 64;
	private static final int MAX_SIZE = 64;
	/** The most points one picture is drawn with. */
	public static final int MAX_POINTS = 240;

	/** A pixel: x from the middle (right is +), y up from the middle, both -0.5 to 0.5; its color, or -1 for gray and white. */
	public record Dot(float x, float y, int color) {
	}

	/** Dots are ordered so that the first n of them always cover the whole picture evenly. */
	public record Shape(String id, String name, List<Dot> dots) {
	}

	private static final List<Shape> SHAPES = new ArrayList<>();
	private static String lastScan = "";

	private PictureShapes() {
	}

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("vanity").resolve("shapes");
	}

	public static List<Shape> all() {
		return List.copyOf(SHAPES);
	}

	public static int indexOf(String id) {
		for (int i = 0; i < SHAPES.size(); i++) {
			if (SHAPES.get(i).id().equals(id)) return i;
		}
		return -1;
	}

	public static Shape find(String id) {
		int index = indexOf(id);
		return index < 0 ? null : SHAPES.get(index);
	}

	/** Looks for shape PNGs, making the folder with a note and two examples the first time. Cheap when nothing changed. */
	public static void reload() {
		Path folder = folder();

		try {
			if (!Files.isDirectory(folder)) createFolder(folder);
			List<Path> files;

			try (Stream<Path> list = Files.list(folder)) {
				files = list.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png") && Files.isRegularFile(path)).sorted().limit(MAX_SHAPES).toList();
			}

			StringBuilder scan = new StringBuilder("v1;");
			for (Path file : files) scan.append(file.getFileName()).append(Files.getLastModifiedTime(file).toMillis()).append(';');
			if (scan.toString().equals(lastScan)) return;
			lastScan = scan.toString();
			SHAPES.clear();
			for (Path file : files) load(file);
		} catch (IOException e) {
			LOGGER.warn("Vanity: couldn't read rune shapes from {}", folder, e);
		}
	}

	private static void load(Path file) {
		String fileName = file.getFileName().toString();
		String stem = fileName.substring(0, fileName.length() - 4);

		try (InputStream in = Files.newInputStream(file); NativeImage image = NativeImage.read(in)) {
			int w = image.getWidth();
			int h = image.getHeight();

			if (w > MAX_SIZE || h > MAX_SIZE) {
				LOGGER.warn("Vanity: {} is {}x{}; rune shapes can be up to {}x{}", file, w, h, MAX_SIZE, MAX_SIZE);
				return;
			}

			float scale = Math.max(w, h);
			List<Dot> dots = new ArrayList<>();

			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					int argb = image.getPixel(x, y);
					if ((argb >>> 24) < 128) continue;
					int r = argb >> 16 & 0xFF;
					int g = argb >> 8 & 0xFF;
					int b = argb & 0xFF;
					boolean gray = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 24;
					dots.add(new Dot((x + 0.5F - w / 2.0F) / scale, (h / 2.0F - y - 0.5F) / scale, gray ? -1 : argb & 0xFFFFFF));
				}
			}

			if (dots.isEmpty()) {
				LOGGER.warn("Vanity: {} has no visible pixels", file);
				return;
			}

			SHAPES.add(new Shape(stem.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_"), CustomParticles.prettyName(stem), spread(dots)));
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Vanity: couldn't load rune shape {}", file, e);
		}
	}

	/** Picks each next dot as far as possible from the ones already picked. */
	private static List<Dot> spread(List<Dot> dots) {
		int n = dots.size();
		float[] distance = new float[n];
		java.util.Arrays.fill(distance, Float.MAX_VALUE);
		List<Dot> picked = new ArrayList<>();
		int next = 0;

		while (picked.size() < Math.min(n, MAX_POINTS)) {
			Dot dot = dots.get(next);
			picked.add(dot);
			distance[next] = -1.0F;
			int best = -1;

			for (int i = 0; i < n; i++) {
				if (distance[i] < 0) continue;
				float dx = dots.get(i).x - dot.x;
				float dy = dots.get(i).y - dot.y;
				distance[i] = Math.min(distance[i], dx * dx + dy * dy);
				if (best < 0 || distance[i] > distance[best]) best = i;
			}

			if (best < 0) break;
			next = best;
		}

		return List.copyOf(picked);
	}

	private static void createFolder(Path folder) throws IOException {
		Files.createDirectories(folder);
		Files.writeString(folder.resolve("README.txt"), """
				Your own rune shapes for Vanity.

				Put PNG images here, then pick them in the wardrobe: Rune page -> Shape -> "Yours: <name>".
				- Every visible pixel becomes a particle, floating behind your back. 16x16 to 32x32 works best,
				  up to 64x64. Outlines read better than filled drawings.
				- White and gray pixels take the rune's color. Colored pixels keep their own color (with the
				  Dust effect, Vanity's drawn particles and your own particles).
				- More Detail on the Rune page means more of the pixels are drawn.
				Reopen the wardrobe after adding or changing a file.
				""", StandardCharsets.UTF_8);
		write(folder.resolve("bat.png"), List.of(
				"X...............X",
				"XX.....X.X.....XX",
				"X.XX...XXX...XX.X",
				"X...XXX...XXX...X",
				"X...............X",
				"X..XX.......XX..X",
				"XXX..XX...XX..XXX",
				".......X.X.......",
				"........X........"), 0xFFFFFFFF);
		write(folder.resolve("smile.png"), List.of(
				"....XXXXX....",
				"..XX.....XX..",
				".X.........X.",
				".X..X...X..X.",
				"X...X...X...X",
				"X...........X",
				"X..X.....X..X",
				"X...X...X...X",
				".X...XXX...X.",
				".X.........X.",
				"..XX.....XX..",
				"....XXXXX...."), 0xFFFFD23C);
	}

	private static void write(Path file, List<String> rows, int color) throws IOException {
		try (NativeImage image = new NativeImage(rows.getFirst().length(), rows.size(), true)) {
			for (int y = 0; y < rows.size(); y++) {
				for (int x = 0; x < rows.get(y).length(); x++) {
					if (rows.get(y).charAt(x) == 'X') image.setPixel(x, y, color);
				}
			}
			image.writeToFile(file);
		}
	}
}
