package ru.per.jmseedmap.core;

public final class ProfileMatchCheck {
	public static void main(String[] args) {
		if (!ProfileMatch.confident(100, 95, 80, true)
				|| ProfileMatch.confident(100, 94, 10, true)
				|| ProfileMatch.confident(100, 100, 100, true)
				|| ProfileMatch.confident(100, 99, 85, true)
				|| ProfileMatch.confident(47, 47, 0, true)
				|| ProfileMatch.confident(100, 100, 0, false)) throw new AssertionError("ambiguous profile");
		for (long value : new long[]{0L, -10L, Long.MIN_VALUE, Long.MAX_VALUE}) {
			if (ProfileMatch.readSeed("[" + value + "]").orElseThrow() != value) throw new AssertionError(value);
		}
		for (String text : new String[]{"", "123 456", "seed 12", "[0] x", "9223372036854775808"}) {
			if (ProfileMatch.readSeed(text).isPresent()) throw new AssertionError(text);
		}
		System.out.println("ProfileMatchCheck passed");
	}
}
