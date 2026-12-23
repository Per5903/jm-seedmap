package ru.per.jmseedmap.core;

import java.util.List;
import java.util.function.BooleanSupplier;
import ru.per.jmseedmap.gen.GenContext;

/** Horizontal distances to requested biomes, in grid cells. */
final class BiomeGrid {
	private final int stride, pad, step;
	private final String[] samples;
	private final int[][] horizontal;

	BiomeGrid(GenContext ctx, int x, int z, int width, int height, int step, int radius,
			List<String> targets, BooleanSupplier cancel) {
		this.step = step;
		pad = targets.isEmpty() ? 0 : radius / step;
		stride = width + 2 * pad;
		samples = new String[stride * (height + 2 * pad)];
		horizontal = new int[targets.size()][samples.length];
		var source = ctx.generator().getBiomeSource();
		var resolver = source.createUncachedResolver(ctx.randomState());
		int qy = ctx.heightAccessor().getMaxY() >> 2;
		for (int j = -pad; j < height + pad; j++) {
			if (cancel.getAsBoolean()) throw new java.util.concurrent.CancellationException();
			int row = (j + pad) * stride;
			for (int i = -pad; i < width + pad; i++) {
				samples[row + i + pad] = resolver.getNoiseBiome((x + i * step) >> 2, qy, (z + j * step) >> 2)
					.unwrapKey().map(key -> key.identifier().toString()).orElse("");
			}
			for (int k = 0; k < targets.size(); k++) measureRow(samples, horizontal[k], row, stride, targets.get(k));
		}
	}

	static void measureRow(String[] samples, int[] distances, int row, int width, String target) {
		int d = width;
		for (int i = row; i < row + width; i++) {
			d = target.equals(samples[i]) ? 0 : d + 1;
			distances[i] = d;
		}
		for (int i = row + width - 2; i >= row; i--) {
			distances[i] = Math.min(distances[i], distances[i + 1] + 1);
		}
	}

	int index(int i, int j) { return (j + pad) * stride + i + pad; }
	String at(int index) { return samples[index]; }

	int nearest(int index, int target, int radius) {
		return nearest(horizontal[target], index, stride, step, radius / step, radius);
	}

	static int nearest(int[] distances, int index, int stride, int step, int pad) {
		return nearest(distances, index, stride, step, pad, pad * step);
	}

	static int nearest(int[] distances, int index, int stride, int step, int pad, int radius) {
		int limit = radius * radius / (step * step);
		int best = limit + 1;
		for (int dz = -pad; dz <= pad; dz++) {
			int dx = distances[index + dz * stride];
			best = Math.min(best, dx * dx + dz * dz);
		}
		return best > limit ? -1 : (int) Math.round(step * Math.sqrt(best));
	}
}
