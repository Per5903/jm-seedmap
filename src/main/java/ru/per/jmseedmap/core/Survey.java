package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.gen.FoundStructure;
import ru.per.jmseedmap.gen.GenContext;

/** Horizontal survey. Only centres are clipped to the selected area; neighbours may straddle its boundary. */
public record Survey(Area area, Mode mode, StructureStyles.@Nullable Group group, int radius, int minimum,
		String biome, List<String> nearby, int excludeOutposts, Feature feature, int side, int tolerance, List<Condition> conditions) {
	public enum Mode { BASE, CLUSTER, INSIDE }
	public enum Priority { REQUIRED, PREFERRED, EXCLUDED }
	public record Condition(int radius, Priority priority) {
		public Condition {
			if (radius < 32 || radius > 1024 || priority == null) throw new IllegalArgumentException();
		}
	}

	// The structure, when selected, comes first, then the biomes in selection order.
	static int score(List<Condition> rules, List<Integer> distances, boolean fixedBiome) {
		int wanted = 0, matched = 0;
		boolean constrained = fixedBiome;
		for (int i = 0; i < rules.size(); i++) {
			var rule = rules.get(i);
			int d = distances.get(i);
			boolean present = d >= 0 && d <= rule.radius;
			switch (rule.priority) {
				case REQUIRED, EXCLUDED -> {
					if (present != (rule.priority == Priority.REQUIRED)) return -1;
					constrained = true;
				}
				case PREFERRED -> {
					wanted++;
					if (present) matched++;
				}
			}
		}
		if (wanted == 0) return 100;
		if (!constrained && matched == 0) return -1;
		return Math.round(100f * matched / wanted);
	}

	public enum Feature {
		SMITH("village"), BEDS("village"), HOUSES("village"), VAULTS("trial_chambers"),
		OMINOUS("trial_chambers"), BLAZE("fortress"), LIBRARIES("stronghold"), GOLD("bastion_remnant");
		public final String type;
		Feature(String type) { this.type = type; }
	}
	public record Area(ResourceKey<Level> dimension, int x1, int z1, int x2, int z2, int circle) {
		public int x() { return x1 + (x2 - x1) / 2; }
		public int z() { return z1 + (z2 - z1) / 2; }
		public double range() { return circle > 0 ? circle : Math.hypot(x2 - x(), z2 - z()); }
		boolean inside(int x, int z) {
			return x >= x1 && x <= x2 && z >= z1 && z <= z2 && (circle == 0 || Math.hypot(x - x(), z - z()) <= circle);
		}
	}
	public record Hit(int x, int z, int value, List<Integer> distances, @Nullable FoundStructure structure, @Nullable BuildingSite site, String biome) {
		Hit(int x, int z, int value, List<Integer> distances, @Nullable FoundStructure structure) {
			this(x, z, value, distances, structure, null, "");
		}
	}
	public record Cell(int x, int z, int size, int count) {}
	public record Result(Area area, List<Hit> hits, List<Cell> heat, int checked, boolean limited,
			List<FoundStructure> sources, @Nullable Plots plots) {
		Result(Area area, List<Hit> hits, List<Cell> heat, int checked, boolean limited, List<FoundStructure> sources) {
			this(area, hits, heat, checked, limited, sources, null);
		}
		public List<FoundStructure> members(Hit hit, int radius) {
			return sources.stream().filter(s -> s.distanceSqr(hit.x + 0.5, hit.z + 0.5) <= sq(radius))
				.sorted(Comparator.comparingDouble(s -> s.distanceSqr(hit.x + 0.5, hit.z + 0.5))).toList();
		}
	}
	public Survey {
		if (area.x2 < area.x1 || area.z2 < area.z1 || area.x2 - area.x1 > 4096 || area.z2 - area.z1 > 4096
				|| radius < 32 || radius > 1024 || minimum < 1 || nearby.size() > 3) throw new IllegalArgumentException();
		nearby = List.copyOf(nearby);
		conditions = List.copyOf(conditions);
		if (mode == Mode.BASE && conditions.size() != nearby.size() + (group == null ? 0 : 1))
			throw new IllegalArgumentException("Expected one condition per selection");
	}

	boolean includes(String id) {
		return group != null && group.contains(id) || mode == Mode.BASE && excludeOutposts > 0 && id.equals("minecraft:pillager_outpost");
	}

	Result evaluate(List<FoundStructure> found, GenContext ctx, StructureDetails details, BooleanSupplier cancel, java.util.function.IntConsumer progress) {
		if (mode == Mode.INSIDE) {
			List<Hit> hits = new ArrayList<>();
			int checked = 0;
			boolean limited = false;
			for (var s : found) {
				if (cancel.getAsBoolean()) break;
				if (!area.inside(s.pos().getX(), s.pos().getZ())) continue;
				if (checked == 48) { limited = true; break; }
				checked++;
				var data = details.inspect(ctx, s);
				progress.accept(checked);
				int count = data.counts().getOrDefault(feature, 0);
				if (count >= minimum) hits.add(new Hit(s.pos().getX(), s.pos().getZ(), count, List.of(), s));
			}
			hits.sort(order());
			return new Result(area, List.copyOf(hits), List.of(), checked, limited, List.of());
		}
		boolean base = mode == Mode.BASE;
		int step = base ? 32 : 64;
		int w = 1 + (area.x2 - area.x1) / step, h = 1 + (area.z2 - area.z1) / step;
		int x0 = area.x() - (w - 1) * step / 2, z0 = area.z() - (h - 1) * step / 2;
		int[] counts = new int[w * h], nearest = new int[w * h];
		boolean[] excluded = new boolean[w * h];
		java.util.Arrays.fill(nearest, Integer.MAX_VALUE);
		for (var s : found) {
			if (cancel.getAsBoolean()) break;
			boolean avoid = group == null || !group.contains(s.displayId());
			int r = avoid ? excludeOutposts : base ? conditions.getFirst().radius() : radius;
			int dx = s.pos().getX() - x0, dz = s.pos().getZ() - z0;
			for (int j = Math.max(0, (dz-r)/step); j <= Math.min(h-1, (dz+r)/step); j++) {
				for (int i = Math.max(0, (dx-r)/step); i <= Math.min(w-1, (dx+r)/step); i++) {
					int d = sq(i * step - dx) + sq(j * step - dz);
					if (d > sq(r)) continue;
					int k = j * w + i;
					if (avoid) excluded[k] = true;
					else {
						counts[k]++;
						nearest[k] = Math.min(nearest[k], d);
					}
				}
			}
		}
		List<Hit> candidates = new ArrayList<>();
		List<Cell> heat = new ArrayList<>();
		int checked = 0;
		int offset = group == null ? 0 : 1;
		int reach = conditions.stream().skip(offset).mapToInt(Condition::radius).max().orElse(0);
		var grid = base ? new BiomeGrid(ctx, x0, z0, w, h, step, reach, nearby, cancel) : null;
		for (int j = 0; j < h && !cancel.getAsBoolean(); j++) {
			for (int i = 0; i < w; i++) {
				int x = x0+i*step, z = z0+j*step, k = j*w+i;
				if (!area.inside(x, z) || excluded[k]) continue;
				checked++;
				if (grid == null) {
					if (counts[k] > 0) heat.add(new Cell(x, z, step, counts[k]));
					if (counts[k] >= minimum) candidates.add(new Hit(x, z, counts[k], List.of(), null));
					continue;
				}
				int center = grid.index(i, j);
				String actual = grid.at(center);
				if (!acceptsBiome(biome, actual)) continue;
				var distances = new ArrayList<Integer>();
				if (group != null) distances.add(nearest[k] == Integer.MAX_VALUE ? -1 : (int) Math.round(Math.sqrt(nearest[k])));
				for (int n = 0; n < nearby.size(); n++)
					distances.add(grid.nearest(center, n, conditions.get(n + offset).radius()));
				int score = score(conditions, distances, !biome.isEmpty() || side > 0 || excludeOutposts > 0);
				if (score < 0) continue;
				candidates.add(new Hit(x, z, score, List.copyOf(distances), null, null, actual));
			}
		}
		candidates.sort(order());
		var hits = new ArrayList<Hit>();
		if (base && side > 0) {
			return new Plots(this, List.copyOf(candidates), 0, 0, 0, List.of()).next(ctx, cancel, progress);
		}
		for (var hit : candidates) {
			if (!separated(hits, hit)) continue;
			hits.add(hit);
			if (hits.size() == 24) break;
		}
		return new Result(area, List.copyOf(hits), List.copyOf(heat), checked, false, base ? List.of() : List.copyOf(found));
	}

	static boolean acceptsBiome(String chosen, String actual) {
		if (!chosen.isEmpty()) return chosen.equals(actual);
		if (actual.isEmpty()) return false;
		if (!actual.startsWith("minecraft:")) return true;
		return !actual.endsWith("ocean") && !actual.endsWith("river");
	}

	private boolean separated(List<Hit> hits, Hit hit) {
		int spacing = sq(Math.max(128, radius / 2));
		return hits.stream().noneMatch(p -> sq(p.x - hit.x) + sq(p.z - hit.z) < spacing);
	}

	public record Plots(Survey spec, List<Hit> candidates, int cursor, int checked, int unsuitable, List<Hit> hits) {
		public int steep() { return checked - unsuitable - hits.size(); }

		Result next(GenContext ctx, BooleanSupplier cancel, java.util.function.IntConsumer progress) {
			return next(new BuildingSite.Sampler(ctx), cancel, progress);
		}

		Result next(BuildingSite.Sampler sampler, BooleanSupplier cancel, java.util.function.IntConsumer progress) {
			var accepted = new ArrayList<>(hits);
			int index = cursor, tested = checked;
			while (index < candidates.size() && accepted.size() < 24) {
				if (cancel.getAsBoolean()) throw new java.util.concurrent.CancellationException();
				var hit = candidates.get(index);
				if (!spec.separated(accepted, hit)) {
					index++;
					continue;
				}
				if (tested - checked == 96) break;
				index++;
				progress.accept(++tested);
				var site = sampler.check(hit.x, hit.z, spec.side, spec.tolerance, cancel);
				if (site != null) accepted.add(new Hit(hit.x, hit.z, hit.value, hit.distances, null, site, hit.biome));
			}
			boolean more = index < candidates.size() && accepted.size() < 24;
			var state = new Plots(spec, more ? candidates : List.of(), more ? index : 0, tested,
				unsuitable + sampler.unsuitable(), List.copyOf(accepted));
			return new Result(spec.area, state.hits, List.of(), tested, more, List.of(), state);
		}
	}

	private Comparator<Hit> order() {
		return Comparator.comparingInt(Hit::value).reversed().thenComparingInt(p -> sq(p.x-area.x()) + sq(p.z-area.z()));
	}

	private static int sq(int value) { return value * value; }
}
