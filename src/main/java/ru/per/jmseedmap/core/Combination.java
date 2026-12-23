package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelReader;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.gen.FoundStructure;
import ru.per.jmseedmap.gen.GenContext;

public record Combination(StructureStyles.Group main, StructureStyles.@Nullable Group neighbor,
		@Nullable Identifier biome, boolean smith, int range, int gap, boolean exclude, int minimum, java.util.Set<String> visited) {

	public Combination(StructureStyles.Group main, StructureStyles.@Nullable Group neighbor,
			@Nullable Identifier biome, boolean smith, int range, int gap) {
		this(main, neighbor, biome, smith, range, gap, false, 1, java.util.Set.of());
	}

	public record Match(FoundStructure first, @Nullable FoundStructure second, int count) {}

	boolean includes(String id) {
		return main.contains(id) || neighbor != null && neighbor.contains(id);
	}

	List<Match> select(List<FoundStructure> all, double x, double z, GenContext ctx,
			LevelReader heights, BooleanSupplier cancelled) {
		List<Match> pairs = new ArrayList<>();
		var source = ctx.generator().getBiomeSource();
		var neighbors = neighbor == null ? List.<FoundStructure>of() : all.stream()
			.filter(s -> neighbor.contains(s.displayId()) && (exclude || !visited.contains(s.key()))).toList();
		for (FoundStructure first : all) {
			if (cancelled.getAsBoolean()) break;
			if (visited.contains(first.key()) || !main.contains(first.displayId()) || first.distanceSqr(x, z) > range * range) continue;
			FoundStructure nearest = null;
			int count = 0;
			if (neighbor != null) {
				double best = gap * gap;
				for (FoundStructure other : neighbors) {
					if (first == other) continue;
					double d = other.distanceSqr(first.pos().getX() + 0.5, first.pos().getZ() + 0.5);
					if (d > gap * gap) continue;
					count++;
					if (exclude) break;
					if (d <= best) {
						nearest = other;
						best = d;
					}
				}
				if (exclude ? count != 0 : count < minimum) continue;
			}
			if (smith && !StructureDetails.hasSmith(ctx, first)) continue;
			if (biome != null && source.findClosestBiome3d(first.pos(), gap, 16, 32,
					h -> h.unwrapKey().map(k -> k.identifier().equals(biome)).orElse(false),
					ctx.randomState().sampler(), heights) == null) continue;
			pairs.add(new Match(first, nearest, count));
		}
		return pairs;
	}
}
