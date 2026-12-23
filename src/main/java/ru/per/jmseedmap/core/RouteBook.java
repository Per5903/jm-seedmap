package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.gen.FoundStructure;

/** Exact starts, including variants and chunk identity, scoped to a single world and dimension. */
public final class RouteBook {
	private record Stop(String id, @Nullable String variant, int cx, int cz, int x, int y, int z) {
		static Stop from(FoundStructure s) {
			return new Stop(s.id(), s.variant(), s.chunk().x(), s.chunk().z(), s.pos().getX(), s.pos().getY(), s.pos().getZ());
		}

		FoundStructure restore(ResourceKey<Level> dim) {
			return new FoundStructure(dim, ResourceKey.create(Registries.STRUCTURE, Identifier.parse(id)),
				new ChunkPos(cx, cz), new BlockPos(x, y, z), variant);
		}
	}

	private List<Stop> draft = List.of();
	private final Map<String, List<Stop>> routes = new LinkedHashMap<>();
	private List<Stop> remaining = List.of();
	private int visited, skipped;
	private transient ResourceKey<Level> dimension;
	private transient Runnable changed;
	private transient boolean preview;
	private transient List<FoundStructure> draftCache;

	public boolean previewing() {
		return preview && !draft.isEmpty();
	}

	public void hidePreview() {
		preview = false;
	}

	boolean bound() { return changed != null; }

	void bind(ResourceKey<Level> dimension, Runnable changed) {
		this.dimension = dimension;
		this.changed = changed;
	}

	private List<Stop> snapshot(List<FoundStructure> points) {
		if (points.size() > 10 || points.stream().anyMatch(s -> !s.dimension().equals(dimension))
				|| points.stream().map(FoundStructure::key).distinct().count() != points.size())
			throw new IllegalArgumentException("Invalid route");
		return points.stream().map(Stop::from).toList();
	}

	private List<FoundStructure> read(List<Stop> points) {
		return points.stream().map(s -> s.restore(dimension)).toList();
	}

	public List<FoundStructure> draft() {
		if (draftCache == null) draftCache = read(draft);
		return draftCache;
	}

	public void draft(List<FoundStructure> points) {
		draft = snapshot(points);
		draftCache = List.copyOf(points);
		preview = !draft.isEmpty();
		changed.run();
	}

	public boolean contains(FoundStructure point) {
		return draft().stream().anyMatch(s -> s.key().equals(point.key()));
	}

	public boolean toggle(FoundStructure point) {
		var next = new ArrayList<>(draft());
		if (!next.removeIf(s -> s.key().equals(point.key()))) {
			if (next.size() >= 10) return false;
			next.add(point);
		}
		draft(next);
		return true;
	}

	public List<String> names() {
		return List.copyOf(routes.keySet());
	}

	public List<FoundStructure> load(String name) {
		return read(routes.getOrDefault(name, List.of()));
	}

	public boolean save(String name, List<FoundStructure> points) {
		name = name.strip();
		if (name.isEmpty() || name.length() > 40 || routes.containsKey(name) || points.isEmpty()) return false;
		routes.put(name, snapshot(points));
		changed.run();
		return true;
	}

	public void delete(String name) {
		if (routes.remove(name) != null) changed.run();
	}

	void checkpoint(List<FoundStructure> stops, int visited, int skipped) {
		remaining = snapshot(stops);
		this.visited = visited;
		this.skipped = skipped;
		changed.run();
	}

	public List<FoundStructure> remaining() {
		return read(remaining);
	}

	public int visited() { return visited; }
	public int skipped() { return skipped; }
}
