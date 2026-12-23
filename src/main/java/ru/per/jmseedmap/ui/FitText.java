package ru.per.jmseedmap.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class FitText {
	private FitText() {}

	public static void draw(GuiGraphicsExtractor g, Component label, int x, int y, int width, int color, boolean center) {
		if (width <= 0) return;
		var font = Minecraft.getInstance().font;
		int full = font.width(label);
		if (full <= width) {
			g.text(font, label, x + (center ? (width - full) / 2 : 0), y + 6, color);
			return;
		}
		if (full <= width * 1.12) {
			float scale = (float) width / full;
			g.pose().pushMatrix();
			g.pose().translate(x, y + 6f);
			g.pose().scale(scale, 1f);
			g.text(font, label, 0, 0, color);
			g.pose().popMatrix();
			return;
		}
		float scale = 0.88f;
		var lines = font.split(label, (int) (width / scale));
		if (lines.size() > 2) {
			scale = 0.76f;
			lines = font.split(label, (int) (width / scale));
		}
		if (lines.size() > 2) {
			String raw = label.getString();
			int room = (int) (width / scale);
			String first = font.plainSubstrByWidth(raw, room);
			String rest = raw.substring(first.length()).stripLeading();
			if (font.width(rest) > room) rest = font.plainSubstrByWidth(rest, room - font.width("…")) + "…";
			lines = java.util.List.of(Component.literal(first).getVisualOrderText(), Component.literal(rest).getVisualOrderText());
		}
		int count = Math.min(2, lines.size());
		g.pose().pushMatrix();
		g.pose().translate(x, y + (20 - count * 10 * scale) / 2 + 1);
		g.pose().scale(scale);
		for (int i = 0; i < count; i++) {
			var line = lines.get(i);
			g.text(font, line, center ? Math.max(0, ((int) (width / scale) - font.width(line)) / 2) : 0, i * 10, color);
		}
		g.pose().popMatrix();
	}
}
