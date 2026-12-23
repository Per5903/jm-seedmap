package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.Identifier;
import ru.per.jmseedmap.gen.FoundStructure;
import ru.per.jmseedmap.gen.GenContext;

public record SeedReport(int x, int z, int radius, int total, int biomes, List<Landmark> landmarks, List<Cover> cover) {
	public record Landmark(StructureStyles.Group group, int count, FoundStructure nearest, long distance) {}
	public record Cover(Identifier biome, int percent) {}

	static SeedReport scan(GenContext ctx, int x, int z, int radius, List<FoundStructure> found, BooleanSupplier cancel) {
		var nearest = new LinkedHashMap<String, FoundStructure>();
		var counts = new HashMap<String, Integer>();
		for (var point : found) {
			String type = StructureStyles.groupOf(point.displayId()).key();
			nearest.putIfAbsent(type, point);
			counts.merge(type, 1, Integer::sum);
		}
		var landmarks = new ArrayList<Landmark>();
		nearest.forEach((type, point) -> landmarks.add(new Landmark(StructureStyles.groupOf(point.displayId()),
			counts.get(type), point, Math.round(Math.sqrt(point.distanceSqr(x + 0.5, z + 0.5))))));
		var source = ctx.generator().getBiomeSource();
		var resolver = source.createUncachedResolver(ctx.randomState());
		int qy = ctx.heightAccessor().getMaxY() >> 2;
		var samples = new HashMap<Identifier, Integer>();
		for (int dz = -radius; dz <= radius; dz += 64) {
			if (cancel.getAsBoolean()) throw new java.util.concurrent.CancellationException();
			for (int dx = -radius; dx <= radius; dx += 64) {
				if (dx * dx + dz * dz > radius * radius) continue;
				resolver.getNoiseBiome((x + dx) >> 2, qy, (z + dz) >> 2).unwrapKey()
					.ifPresent(key -> samples.merge(key.identifier(), 1, Integer::sum));
			}
		}
		int total = samples.values().stream().mapToInt(Integer::intValue).sum();
		var cover = samples.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
			.limit(5).map(e -> new Cover(e.getKey(), Math.round(100f * e.getValue() / total))).toList();
		return new SeedReport(x, z, radius, found.size(), samples.size(), List.copyOf(landmarks), cover);
	}
}
