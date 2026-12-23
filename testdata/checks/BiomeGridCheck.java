package ru.per.jmseedmap.core;

import java.util.Random;

public final class BiomeGridCheck {
	public static void main(String[] args) {
		Random random = new Random(12345);
		int checks = 0;
		for (int pad = 0; pad <= 12; pad++) {
			int stride = 9 + pad * 2;
			String[] samples = new String[stride * (5 + pad * 2)];
			int[] distances = new int[samples.length];
			for (int trial = 0; trial < 40; trial++) {
				for (int i = 0; i < samples.length; i++) {
					samples[i] = random.nextInt(80) < trial ? "river" : "forest";
				}
				for (int row = 0; row < samples.length; row += stride) {
					BiomeGrid.measureRow(samples, distances, row, stride, "river");
				}
				for (int z = pad; z < pad + 5; z++) {
					for (int x = pad; x < pad + 9; x++) {
						double best = Double.POSITIVE_INFINITY;
						for (int i = 0; i < samples.length; i++) {
							if (samples[i].equals("river")) {
								best = Math.min(best, Math.hypot(i % stride - x, i / stride - z));
							}
						}
						int expected = best > pad ? -1 : (int) Math.round(32 * best);
						int actual = BiomeGrid.nearest(distances, z * stride + x, stride, 32, pad);
						if (actual != expected) throw new AssertionError(actual + " != " + expected);
						checks++;
					}
				}
			}
		}
		System.out.println("BiomeGrid checks passed: " + checks);
	}
}
