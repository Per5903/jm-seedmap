package ru.per.jmseedmap.core;

import java.util.List;
import net.minecraft.resources.Identifier;

public record SearchPreset(String dimension, String main, String neighbor, String biome, boolean smith,
		int range, int gap, boolean exclude, boolean unvisited, int minimum) {
	public SearchPreset {
		if (minimum == 0 || neighbor == null || neighbor.isEmpty() || exclude) minimum = 1;
	}
	public static final List<Integer> RADII = List.of(500, 1000, 2000, 3000, 5000);
	public static final List<Integer> GAPS = List.of(64, 128, 256, 512);

	public boolean valid() {
		return minimum >= 1 && minimum <= 5 && dimension != null && main != null && !main.isBlank() && neighbor != null && biome != null
			&& (biome.isEmpty() || Identifier.tryParse(biome) != null)
			&& RADII.contains(range) && GAPS.contains(gap) && !(exclude && neighbor.isEmpty());
	}
}
