package ru.per.jmseedmap.core;

import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import ru.per.jmseedmap.gen.GenContext;

/** Directional light from the northwest using vanilla's preliminary surface, not exact block heights. */
final class TerrainShade {
	private TerrainShade() {}

	static BiomeLayer.Tile shade(GenContext ctx, BiomeLayer.Tile tile) {
		int step = Math.max(16, 2 * tile.cell());
		int n = tile.size() * tile.cell() / step;
		int stride = n + 3;
		double[] h = new double[stride * stride];
		if (!(ctx.generator() instanceof NoiseBasedChunkGenerator noise)) return tile;
		var surface = noise.generatorSettings().value().noiseRouter().chunkSurfaceLevel();
		// Adjacent tiles share their boundary samples and the one-sample halo used by the gradient.
		for (int z = -1; z <= n + 1; z++) {
			for (int x = -1; x <= n + 1; x++) {
				h[(z + 1) * stride + x + 1] = ctx.randomState().sampleBlockValueUncached(surface, (tile.tileX() * n + x) * step, 0,
					(tile.tileZ() * n + z) * step);
			}
		}
		double[] light = new double[(n + 1) * (n + 1)];
		for (int z = 0; z <= n; z++) {
			for (int x = 0; x <= n; x++) {
				int i = (z + 1) * stride + x + 1;
				double dx = (h[i + 1] - h[i - 1]) / (2 * step);
				double dz = (h[i + stride] - h[i - stride]) / (2 * step);
				double slope = (0.72 * dx + 0.54 * dz) / Math.sqrt(1 + dx * dx + dz * dz);
				light[z * (n + 1) + x] = Math.clamp(slope, -0.46, 0.38);
			}
		}
		boolean[] water = new boolean[tile.palette().length];
		for (int i = 0; i < water.length; i++) {
			String path = tile.palette()[i].getPath();
			water[i] = path.endsWith("ocean") || path.endsWith("river");
		}
		int[] colors = tile.colors().clone();
		double scale = (double) tile.cell() / step;
		for (int z = 0; z < tile.size(); z++) {
			double v = (z + 0.5) * scale;
			int row = (int) v * (n + 1);
			for (int x = 0; x < tile.size(); x++) {
				int i = z * tile.size() + x;
				if (water[tile.cells()[i]]) continue;
				double u = (x + 0.5) * scale;
				int start = row + (int) u;
				double a = mix(light[start], light[start + 1], u - (int) u);
				double b = mix(light[start + n + 1], light[start + n + 2], u - (int) u);
				double s = mix(a, b, v - (int) v);
				int rgb = colors[i];
				colors[i] = 0xFF000000 | channel(rgb >> 16, s) << 16 | channel(rgb >> 8, s) << 8 | channel(rgb, s);
			}
		}
		return new BiomeLayer.Tile(tile.tileX(), tile.tileZ(), tile.cell(), tile.size(), colors, tile.cells(), tile.palette());
	}

	private static double mix(double a, double b, double t) {
		return a + (b - a) * t;
	}

	private static int channel(int rgb, double light) {
		int value = rgb & 255;
		return (int) Math.round(value + light * (light < 0 ? value : (255 - value) * 0.72));
	}
}
