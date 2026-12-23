package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.List;
import ru.per.jmseedmap.core.PlaceComparison.Order;
import ru.per.jmseedmap.core.PlaceComparison.Place;

public final class ComparisonCheck {
	private static void require(boolean value) {
		if (!value) throw new AssertionError();
	}

	private static Place place(int x, int score, int rise) {
		var site = rise < 0 ? null : new BuildingSite(50, 64, 64 + rise, 64);
		var hit = new Survey.Hit(x, 0, score, List.of(80), null, site, "minecraft:forest");
		var rules = new ArrayList<>(List.of(new Survey.Condition(100, Survey.Priority.PREFERRED)));
		var result = new Place(hit, List.of(new PlaceComparison.Neighbor("minecraft:river", false)), rules, null);
		rules.clear();
		require(result.conditions().size() == 1);
		return result;
	}

	public static void main(String[] args) {
		var saved = new PlaceComparison();
		var a = place(-200, 80, 5);
		var b = place(5, 50, -1);
		var c = place(100, 100, 2);
		require(saved.add(a) && !saved.add(place(-200, 0, 0)));
		require(saved.add(b) && saved.add(c) && !saved.add(place(80, 50, 1)));
		require(saved.sorted(Order.DISTANCE, 0, 0).equals(List.of(b, c, a)));
		require(saved.sorted(Order.DISTANCE, -180, 0).equals(List.of(a, b, c)));
		require(saved.sorted(Order.SCORE, 0, 0).equals(List.of(c, a, b)));
		require(saved.sorted(Order.RISE, 0, 0).equals(List.of(c, a, b)));
		require(saved.sorted(Order.ADDED, 0, 0).equals(List.of(a, b, c)));
		var layer = saved.layer(new Survey.Area(null, 0, 0, 0, 0, 0), List.of(b, c, a));
		require(saved.active(layer) && layer.hits().equals(List.of(b.hit(), c.hit(), a.hit())));
		saved.update(c.hit(), new BuildingSite.Profile(25, 25, 25, 55, 75));
		require(saved.sorted(Order.RISE, 0, 0).getFirst().equals(a));
		saved.remove(0);
		require(saved.indexOf(a.hit()) == -1 && saved.add(a));
		saved.clear();
		require(saved.entries().isEmpty() && !saved.active(layer) && !saved.active(null));
		System.out.println("ComparisonCheck passed");
	}
}
