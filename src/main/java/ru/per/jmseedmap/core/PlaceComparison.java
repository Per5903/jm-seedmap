package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class PlaceComparison {
	public static final int LIMIT = 3;
	public enum Order { ADDED, DISTANCE, SCORE, RISE }
	public record Neighbor(String id, boolean structure) {}
	public record Place(Survey.Hit hit, List<Neighbor> neighbors, List<Survey.Condition> conditions,
			BuildingSite.@Nullable Profile profile) {
		public Place {
			neighbors = List.copyOf(neighbors);
			conditions = List.copyOf(conditions);
			if (neighbors.size() != conditions.size() || neighbors.size() != hit.distances().size())
				throw new IllegalArgumentException("Incomplete comparison data");
		}

		public boolean ranked() {
			return conditions.stream().anyMatch(c -> c.priority() == Survey.Priority.PREFERRED);
		}

		public int rise() {
			if (profile != null) return profile.dry() == 0 ? Integer.MAX_VALUE : profile.rise();
			return hit.site() == null ? Integer.MAX_VALUE : hit.site().rise();
		}

		public double distance(double x, double z) {
			return Math.hypot(hit.x() + 0.5 - x, hit.z() + 0.5 - z);
		}
	}

	private final List<Place> saved = new ArrayList<>();
	private final List<Place> view = java.util.Collections.unmodifiableList(saved);
	private Survey.@Nullable Result layer;

	public List<Place> entries() { return view; }
	public void clear() { saved.clear(); layer = null; }
	public boolean active(Survey.@Nullable Result data) { return layer != null && layer == data; }

	public int indexOf(Survey.Hit hit) {
		for (int i = 0; i < saved.size(); i++) {
			var h = saved.get(i).hit();
			if (h.x() == hit.x() && h.z() == hit.z()) return i;
		}
		return -1;
	}

	public boolean add(Place place) {
		if (saved.size() == LIMIT || indexOf(place.hit()) >= 0) return false;
		saved.add(place);
		return true;
	}

	public void update(Survey.Hit hit, BuildingSite.Profile profile) {
		int i = indexOf(hit);
		if (i < 0 || !hit.equals(saved.get(i).hit())) return;
		var old = saved.get(i);
		saved.set(i, new Place(hit, old.neighbors(), old.conditions(), profile));
	}

	public void remove(int i) { saved.remove(i); }

	public List<Place> sorted(Order order, double x, double z) {
		Comparator<Place> by = switch (order) {
			case ADDED -> null;
			case DISTANCE -> Comparator.comparingDouble(p -> p.distance(x, z));
			case SCORE -> Comparator.comparingInt((Place p) -> p.ranked() ? p.hit.value() : -1).reversed();
			case RISE -> Comparator.comparingInt(Place::rise);
		};
		return by == null ? List.copyOf(saved) : saved.stream().sorted(by).toList();
	}

	public Survey.Result layer(Survey.Area area, List<Place> ordered) {
		layer = new Survey.Result(area, ordered.stream().map(Place::hit).toList(), List.of(), 0, false, List.of());
		return layer;
	}
}
