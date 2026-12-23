package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CancellationException;

public final class PlotCheck {
	private static void require(boolean ok) {
		if (!ok) throw new AssertionError();
	}

	private static void batches(int size, int every) {
		var spec = new Survey(new Survey.Area(null, -2048, -2048, 2048, 2048, 0), Survey.Mode.BASE,
			null, 256, 1, "", List.of(), 0, Survey.Feature.SMITH, 32, 4, List.of());
		var input = new ArrayList<Survey.Hit>();
		var expected = new ArrayList<Integer>();
		int checked = 0;
		for (int i = 0; i < size; i++) {
			int x = (i % 32 - 16) * 96;
			int z = (i / 32 - 3) * 256;
			input.add(new Survey.Hit(x, z, i, List.of(), null));
			if (expected.size() == 24) continue;
			if (i % 32 != 0 && expected.contains(i - 1)) continue;
			checked++;
			if (i % every == 0) expected.add(i);
		}
		var plots = new Survey.Plots(spec, List.copyOf(input), 0, 0, 0, List.of());
		int[] last = {0};
		while (true) {
			var sampler = new BuildingSite.Sampler((x, z) -> {
				int i = Math.floorDiv(x + 48, 96) + 16 + (Math.floorDiv(z + 128, 256) + 3) * 32;
				return i % every == 0 ? 70 : BuildingSite.UNSUITABLE;
			});
			if (plots.checked() == 96) {
				int[] calls = {0};
				try {
					plots.next(sampler, () -> ++calls[0] == 2, n -> {});
					throw new AssertionError("cancel ignored");
				} catch (CancellationException expectedCancel) {
					require(plots.checked() == 96);
				}
			}
			var result = plots.next(sampler, () -> false, n -> require(n == ++last[0]));
			require(result.checked() - plots.checked() <= 96);
			plots = result.plots();
			require(plots.steep() == 0);
			if (!result.limited()) break;
			require(plots.checked() % 96 == 0);
		}
		require(plots.checked() == checked);
		require(plots.hits().stream().map(Survey.Hit::value).toList().equals(expected));
	}

	private static void grid(int side) {
		var site = new BuildingSite(side, 0, 0, 0);
		var cells = new HashSet<String>();
		var p = site.profile(-50, 37, (x, z) -> {
			int dx = x + 50, dz = z - 37;
			require(dx >= -side / 2 && dx < side / 2 && dz >= -side / 2 && dz < side / 2);
			require(cells.add(dx + "," + dz));
			if (dx == 0 && dz == 0) return BuildingSite.MISSING;
			if (dx == -side / 2 && dz == -side / 2) return BuildingSite.UNSUITABLE;
			return dx;
		}, () -> false, n -> require(n >= 0 && n <= 100));
		for (int x : new int[]{-side / 2, -side / 4, 0, side / 4, side / 2 - 1})
			for (int z : new int[]{-side / 2, -side / 4, 0, side / 4, side / 2 - 1})
				require(cells.contains(x + "," + z));
		require(p.total() == cells.size() && p.dry() == p.total() - 2 && p.known() == p.total() - 1);
		require(p.rise() == side - 1 && !p.fits(side));
		var level = site.profile(0, 0, (x, z) -> x < 0 ? 70 : 76, () -> false, n -> {});
		require(level.fits(6) && !level.fits(5));
		var empty = site.profile(0, 0, (x, z) -> BuildingSite.MISSING, () -> false, n -> {});
		require(empty.known() == 0 && !empty.fits(6) && !empty.exceeds(6));
		require(new BuildingSite.Profile(100, 2, 2, 45, 64).exceeds(6));
		require(new BuildingSite.Profile(100, 2, 1, 45, 45).exceeds(6));
		int[] done = {0};
		try {
			site.profile(0, 0, (x, z) -> 70, () -> done[0] >= 50, n -> done[0] = n);
			throw new AssertionError("profile cancellation ignored");
		} catch (CancellationException expected) {
			require(done[0] < 100);
		}
	}

	public static void main(String[] args) {
		var river = new Survey.Condition(100, Survey.Priority.REQUIRED);
		var forest = new Survey.Condition(300, Survey.Priority.PREFERRED);
		var village = new Survey.Condition(500, Survey.Priority.PREFERRED);
		var avoid = new Survey.Condition(1000, Survey.Priority.EXCLUDED);
		var rules = List.of(village, river, forest, avoid);
		require(Survey.score(rules, List.of(500, 100, 300, -1), false) == 100);
		require(Survey.score(rules, List.of(501, 100, 300, -1), false) == 50);
		require(Survey.score(rules, List.of(-1, 100, -1, -1), false) == 0);
		require(Survey.score(rules, List.of(10, 101, 2, -1), false) == -1);
		require(Survey.score(rules, List.of(10, 100, 2, 1000), false) == -1);
		require(Survey.score(List.of(forest), List.of(-1), false) == -1);
		require(Survey.score(List.of(avoid), List.of(-1), false) == 100);
		int[] rows = {10, 10, 3, 10, 10, 10, 10};
		require(BiomeGrid.nearest(rows, 3, 1, 32, 3, 100) == -1);
		require(BiomeGrid.nearest(rows, 3, 1, 32, 3, 102) == 101);
		require(Survey.acceptsBiome("", "minecraft:forest"));
		require(!Survey.acceptsBiome("", "minecraft:deep_ocean"));
		require(!Survey.acceptsBiome("", "minecraft:frozen_river"));
		require(Survey.acceptsBiome("minecraft:river", "minecraft:river"));
		require(!Survey.acceptsBiome("minecraft:forest", "minecraft:plains"));
		for (int count : new int[]{0, 95, 96, 97, 193, 224})
			for (int every : new int[]{1, 2, 11, 97, 999}) batches(count, every);
		for (int side : new int[]{32, 50, 64, 100, 128}) grid(side);
		System.out.println("PlotCheck passed: 30 batch scenarios, 5 grids");
	}
}
