package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.gen.FoundStructure;

/** Exchange only coordinates and structure IDs. Resolve every stop against the receiving world. */
public final class RouteCode {
	private RouteCode() {}

	public static String encode(List<FoundStructure> points) {
		var out = new StringBuilder("SM1 ").append(points.getFirst().dimension().identifier());
		for (var s : points) out.append(' ').append(s.displayId()).append('@').append(s.chunk().x()).append(',').append(s.chunk().z());
		return out.toString();
	}

	private record Point(String id, int x, int z) {}

	public static CompletableFuture<List<FoundStructure>> resolve(StructureIndex index, ResourceKey<Level> dim, String text) {
		if (text.length() > 4096) throw new IllegalArgumentException();
		var tokens = text.strip().split("\\s+");
		if (tokens.length < 3 || tokens.length > 12 || !tokens[0].equals("SM1")
				|| !tokens[1].equals(dim.identifier().toString())) throw new IllegalArgumentException();
		var points = new ArrayList<Point>();
		for (int i = 2; i < tokens.length; i++) {
			var fields = tokens[i].split("[@,]", -1);
			if (fields.length != 3 || Identifier.tryParse(fields[0]) == null) throw new IllegalArgumentException();
			var point = new Point(fields[0], Integer.parseInt(fields[1]), Integer.parseInt(fields[2]));
			if (Math.abs((long) point.x) > 1875000 || Math.abs((long) point.z) > 1875000 || points.contains(point))
				throw new IllegalArgumentException();
			points.add(point);
		}
		var lookups = points.stream().map(p -> index.nearest(dim, p.x * 16 + 8, p.z * 16 + 8, p.id::equals,
			s -> s.chunk().x() == p.x && s.chunk().z() == p.z, 1)).toList();
		return CompletableFuture.allOf(lookups.toArray(CompletableFuture[]::new)).thenApply(done ->
			lookups.stream().map(f -> f.join().orElseThrow()).toList());
	}
}
