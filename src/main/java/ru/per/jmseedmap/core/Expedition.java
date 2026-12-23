package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.gen.FoundStructure;

public record Expedition(List<FoundStructure> stops, List<Long> legs, long distance, List<String> missing) {
	public static CompletableFuture<Expedition> plan(SeedMap map, ResourceKey<Level> dimension, double x, double z,
			List<StructureStyles.Group> groups, boolean optimize) {
		if (groups.isEmpty() || groups.size() > 10) throw new IllegalArgumentException("Expected 1–10 stops");
		var searches = groups.stream().map(g -> map.index.nearest(dimension, x, z, g::contains,
			s -> !map.isVisited(s), 40)).toList();
		return CompletableFuture.allOf(searches.toArray(CompletableFuture[]::new)).thenApply(done -> {
			List<FoundStructure> stops = new ArrayList<>();
			List<String> missing = new ArrayList<>();
			for (int i = 0; i < searches.size(); i++) {
				var result = searches.get(i).join();
				if (result.isPresent()) stops.add(result.get());
				else missing.add(groups.get(i).key());
			}
			return measure(stops, x, z, optimize, missing);
		});
	}

	public static Expedition measure(List<FoundStructure> stops, double x, double z, boolean optimize, List<String> missing) {
		if (optimize) stops = RouteOrder.shortest(stops, x, z, s -> s.pos().getX() + 0.5, s -> s.pos().getZ() + 0.5);
		double px = x, pz = z, total = 0;
		List<Long> legs = new ArrayList<>();
		for (var s : stops) {
			double leg = Math.hypot(s.pos().getX() + 0.5 - px, s.pos().getZ() + 0.5 - pz);
			legs.add(Math.round(leg));
			total += leg;
			px = s.pos().getX() + 0.5;
			pz = s.pos().getZ() + 0.5;
		}
		return new Expedition(List.copyOf(stops), List.copyOf(legs), Math.round(total), List.copyOf(missing));
	}
}
