package ru.per.jmseedmap.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.core.Perf;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.gen.FoundStructure;

public final class MarkerClusters {
	private MarkerClusters() {}

	public record Marker(FoundStructure structure, int count) {}

	// World-anchored cells keep the symbols stable while panning.
	public static List<Marker> collect(SeedMap map, List<FoundStructure> input, double scale, double x, double z) {
		List<Marker> result = new ArrayList<>();
		Map<Long, Marker> cells = new LinkedHashMap<>();
		int step = scale >= 1 || !SeedMapConfig.get().clusterMarkers ? 0
			: Integer.highestOneBit((int) (90 / Math.max(0.001, scale)));
		var target = map.world() == null ? null : map.world().target();
		for (FoundStructure s : input) {
			if (map.isHidden(s)) continue;
			if (step == 0 || map.isPinned(s) || (target != null && target.key().equals(s.key()))) {
				result.add(new Marker(s, 1));
				continue;
			}
			long cell = ((long) Math.floorDiv(s.pos().getX(), step) << 32)
				| Integer.toUnsignedLong(Math.floorDiv(s.pos().getZ(), step));
			Marker prev = cells.get(cell);
			cells.put(cell, prev == null ? new Marker(s, 1) : new Marker(prev.structure(), prev.count() + 1));
		}
		result.addAll(cells.values());
		int limit = Perf.current().maxMarkers;
		if (result.size() > limit) {
			result.sort(Comparator.comparingDouble(m -> m.structure().distanceSqr(x, z)));
			return List.copyOf(result.subList(0, limit));
		}
		return result;
	}
}
