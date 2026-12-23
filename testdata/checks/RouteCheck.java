package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

public final class RouteCheck {
	record Point(int x, int z) {
		double distance(Point other) {
			return Math.hypot(x - other.x, z - other.z);
		}
	}

	static double exhaustive(Point origin, List<Point> remaining) {
		if (remaining.isEmpty()) return 0;
		double shortest = Double.POSITIVE_INFINITY;
		for (int i = 0; i < remaining.size(); i++) {
			Point next = remaining.remove(i);
			shortest = Math.min(shortest, origin.distance(next) + exhaustive(next, remaining));
			remaining.add(i, next);
		}
		return shortest;
	}

	public static void main(String[] args) {
		Random random = new Random(932);
		for (int n = 0; n <= 10; n++) {
			for (int k = 0; k < 10; k++) {
				var points = new ArrayList<Point>();
				while (points.size() < n) points.add(new Point(random.nextInt(500), random.nextInt(500)));
				Point start = new Point(-15, 17);
				var path = RouteOrder.shortest(points, start.x, start.z, Point::x, Point::z);
				if (path.size() != n || !new HashSet<>(path).equals(new HashSet<>(points))) throw new AssertionError(path);
				double sum = 0;
				Point cursor = start;
				for (Point p : path) {
					sum += cursor.distance(p);
					cursor = p;
				}
				if (n <= 8 && Math.abs(sum - exhaustive(start, points)) > 1e-6) throw new AssertionError(path);
			}
		}
		System.out.println("RouteCheck passed");
	}
}
