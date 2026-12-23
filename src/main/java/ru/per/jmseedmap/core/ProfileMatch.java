package ru.per.jmseedmap.core;

import java.util.OptionalLong;

final class ProfileMatch {
	private ProfileMatch() {}

	// A uniform ocean or a close tie is not enough evidence to change the player's profile.
	static boolean confident(int samples, int best, int second, boolean varied) {
		return varied && samples >= 48 && best * 100 >= 95 * samples && (best - second) * 100 >= 15 * samples;
	}

	static OptionalLong readSeed(String text) {
		if (text.startsWith("[") && text.endsWith("]")) text = text.substring(1, text.length() - 1);
		try {
			return OptionalLong.of(Long.parseLong(text));
		} catch (NumberFormatException ignored) {
			return OptionalLong.empty();
		}
	}
}
