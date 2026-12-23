package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import ru.per.jmseedmap.core.NetherRoute.Point;

public final class TunnelNetworkCheck {
	private static void walk(Set<Point> blocks, Point p, Point end) {
		blocks.add(p);
		while (!p.equals(end)) {
			p = new Point(p.x() + Integer.compare(end.x(), p.x()), p.z() + Integer.compare(end.z(), p.z()));
			blocks.add(p);
		}
	}

	public static void main(String[] args) {
		var random = new Random(901);
		for (int i = 0; i < 1000; i++) {
			var hub = new Point(random.nextInt(21)-10, random.nextInt(21)-10);
			var ends = new ArrayList<Point>();
			for (int j = 0; j < i % 23; j++) ends.add(new Point(random.nextInt(21)-10, random.nextInt(21)-10));
			for (boolean axis : new boolean[]{true, false}) {
				var plan = TunnelNetwork.layout(hub, ends, axis);
				var expected = new HashSet<Point>();
				var actual = new HashSet<Point>();
				expected.add(hub);
				actual.add(hub);
				long distance = 0;
				for (Point end : ends) {
					Point corner = axis ? new Point(end.x(), hub.z()) : new Point(hub.x(), end.z());
					if (!corner.equals(plan.turn(end))) throw new AssertionError();
					walk(expected, hub, corner);
					walk(expected, corner, end);
					distance += Math.abs(hub.x()-end.x()) + Math.abs(hub.z()-end.z());
				}
				for (var span : plan.spans()) walk(actual, span.a(), span.b());
				var built = new ArrayList<TunnelNetwork.Span>();
				var placed = new HashSet<Point>();
				for (var span : plan.spans()) {
					if (random.nextBoolean()) {
						built.add(span);
						walk(placed, span.a(), span.b());
					}
				}
				if (plan.remaining(built) != expected.size() - placed.size()) throw new AssertionError("floor overlap");
				if (!actual.equals(expected) || plan.floor() != expected.size() || plan.separate() != distance
						|| plan.length() > distance) throw new AssertionError(plan);
			}
		}
		System.out.println("TunnelNetworkCheck passed: 2000 layouts");
	}
}
