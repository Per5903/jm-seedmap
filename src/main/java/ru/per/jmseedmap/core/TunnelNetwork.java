package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import ru.per.jmseedmap.core.NetherRoute.Point;

/** Two orthogonal layouts through the same hub. Shared branches are built only once. */
public record TunnelNetwork(Point hub, boolean alongX, List<Span> spans, long length, long separate) {
	public record Span(Point a, Point b) {
		public long length() { return Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()); }
	}

	public Point turn(Point end) {
		return alongX ? new Point(end.x(), hub.z()) : new Point(hub.x(), end.z());
	}

	public static TunnelNetwork layout(Point hub, List<Point> ends, boolean alongX) {
		int origin = alongX ? hub.x() : hub.z();
		int baseline = alongX ? hub.z() : hub.x();
		int first = origin, last = origin;
		long separate = 0;
		var branches = new TreeMap<Integer, java.util.IntSummaryStatistics>();
		for (Point end : ends) {
			int at = alongX ? end.x() : end.z();
			first = Math.min(first, at);
			last = Math.max(last, at);
			var range = branches.computeIfAbsent(at, key -> new java.util.IntSummaryStatistics());
			range.accept(baseline);
			range.accept(alongX ? end.z() : end.x());
			separate += new Span(hub, end).length();
		}
		var spans = new ArrayList<Span>();
		if (first != last) spans.add(alongX
			? new Span(new Point(first, baseline), new Point(last, baseline))
			: new Span(new Point(baseline, first), new Point(baseline, last)));
		branches.forEach((at, range) -> {
			int min = range.getMin(), max = range.getMax();
			if (min != max) spans.add(alongX
				? new Span(new Point(at, min), new Point(at, max))
				: new Span(new Point(min, at), new Point(max, at)));
		});
		return new TunnelNetwork(hub, alongX, List.copyOf(spans), spans.stream().mapToLong(Span::length).sum(), separate);
	}

	public long remaining(List<Span> built) {
		long placed = 0;
		for (Span span : spans) {
			if (!built.contains(span)) continue;
			placed += span.length() + 1;
			boolean branch = alongX ? span.a.x() == span.b.x() : span.a.z() == span.b.z();
			if (branch && !spans.isEmpty() && built.contains(spans.getFirst())) {
				Span trunk = spans.getFirst();
				if (alongX ? trunk.a.x() != trunk.b.x() : trunk.a.z() != trunk.b.z()) placed--;
			}
		}
		return floor() - placed;
	}

	// One block wide, including both endpoints. Every branch intersects the trunk once.
	public long floor() { return length + 1; }
}
