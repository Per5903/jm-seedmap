package ru.per.jmseedmap.core;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntBinaryOperator;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.gen.GenContext;

public record BuildingSite(int side, int low, int high, int center) {
	public int rise() { return high - low; }

	public static final int MISSING = Integer.MAX_VALUE;
	public static final int UNSUITABLE = Integer.MIN_VALUE;
	public static final int STEP = 8;

	public record Profile(int total, int known, int dry, int low, int high) {
		public int rise() { return dry == 0 ? 0 : high - low; }
		public boolean exceeds(int limit) { return known > dry || rise() > limit; }
		public boolean fits(int limit) { return known == total && !exceeds(limit); }
	}

	private static int[] offsets(int side) {
		return new int[] {-side / 2, (side - 1) / 2, 0, -side / 4, side / 4};
	}

	// Keep all the original probes, including the last block of an even-sized plot.
	public Profile profile(int x, int z, IntBinaryOperator height, BooleanSupplier cancel, IntConsumer progress) {
		int[] axis = IntStream.concat(IntStream.of(offsets(side)),
			IntStream.iterate(-side / 2, i -> i <= (side - 1) / 2, i -> i + STEP)).distinct().toArray();
		int total = axis.length * axis.length;
		int known = 0, dry = 0, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, done = 0;
		for (int dx : axis) {
			for (int dz : axis) {
				if (cancel.getAsBoolean()) throw new java.util.concurrent.CancellationException();
				int y = height.applyAsInt(x + dx, z + dz);
				progress.accept(++done * 100 / total);
				if (y == MISSING) continue;
				known++;
				if (y == UNSUITABLE) continue;
				dry++;
				low = Math.min(low, y);
				high = Math.max(high, y);
			}
		}
		return new Profile(total, known, dry, dry == 0 ? 0 : low, dry == 0 ? 0 : high);
	}

	/** One search owns this cache. Corners are checked first to reject steep slopes early. */
	static final class Sampler {
		private final IntBinaryOperator height;
		private int unsuitable;

		int unsuitable() { return unsuitable; }
		private final Map<Long, Integer> heights = new HashMap<>();

		Sampler(GenContext ctx) { this((x, z) -> ground(ctx, x, z)); }
		Sampler(IntBinaryOperator height) { this.height = height; }

		static int ground(GenContext ctx, int x, int z) {
			int floor = ctx.generator().getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, ctx.heightAccessor(), ctx.randomState());
			if (floor <= ctx.heightAccessor().getMinY()) return Integer.MIN_VALUE;
			if (floor <= ctx.generator().getSeaLevel()) {
				int surface = ctx.generator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState());
				if (surface > floor) return Integer.MIN_VALUE;
			}
			return floor - 1;
		}

		@Nullable BuildingSite check(int x, int z, int side, int tolerance, BooleanSupplier cancel) {
			int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, center = 0;
			int[] offsets = offsets(side);
			for (int dx : offsets) {
				for (int dz : offsets) {
					if (cancel.getAsBoolean()) throw new java.util.concurrent.CancellationException();
					long key = ((long) (x + dx) << 32) | ((z + dz) & 0xFFFFFFFFL);
					int y = heights.computeIfAbsent(key, k -> height.applyAsInt(x + dx, z + dz));
					if (y == Integer.MIN_VALUE) {
						unsuitable++;
						return null;
					}
					if (dx == 0 && dz == 0) center = y;
					low = Math.min(low, y);
					high = Math.max(high, y);
					if (high - low > tolerance) return null;
				}
			}
			return new BuildingSite(side, low, high, center);
		}
	}
}
