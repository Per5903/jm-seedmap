package ru.per.jmseedmap.core;

import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;

final class RouteOrder {
	private RouteOrder() {}

	// Shortest open path from the player through the selected stops, at most ten.
	static <T> List<T> shortest(List<T> stops, double x, double z, ToDoubleFunction<T> px, ToDoubleFunction<T> pz) {
		int n = stops.size();
		if (n < 2) return stops;
		if (n > 10) throw new IllegalArgumentException("Too many stops");
		int full = (1 << n) - 1;
		double[][] costs = new double[full + 1][n];
		int[][] previous = new int[full + 1][n];
		for (double[] row : costs) Arrays.fill(row, Double.POSITIVE_INFINITY);
		double[][] distances = new double[n][n];
		for (int i = 0; i < n; i++) {
			double xi = px.applyAsDouble(stops.get(i)), zi = pz.applyAsDouble(stops.get(i));
			costs[1 << i][i] = Math.hypot(xi - x, zi - z);
			for (int j = 0; j < n; j++) {
				distances[i][j] = Math.hypot(xi - px.applyAsDouble(stops.get(j)), zi - pz.applyAsDouble(stops.get(j)));
			}
		}
		for (int mask = 1; mask < full; mask++) {
			for (int i = 0; i < n; i++) {
				if ((mask & (1 << i)) == 0) continue;
				for (int j = 0; j < n; j++) {
					int next = mask | (1 << j);
					if (next == mask) continue;
					double cost = costs[mask][i] + distances[i][j];
					if (cost < costs[next][j]) {
						costs[next][j] = cost;
						previous[next][j] = i;
					}
				}
			}
		}
		int last = 0;
		for (int i = 1; i < n; i++) if (costs[full][i] < costs[full][last]) last = i;
		var path = new java.util.ArrayList<T>(n);
		while (full != 0) {
			path.add(stops.get(last));
			int prev = previous[full][last];
			full ^= 1 << last;
			last = prev;
		}
		return List.copyOf(path.reversed());
	}
}
