package ru.per.jmseedmap.map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.core.SeedMap;

/** Screen-space guide between waypoints, with a fixed dash size at every zoom. */
public record RouteLayer(ResourceKey<Level> dimension, double minX, double minZ, double maxX, double maxZ) {
	public void draw(GuiGraphicsExtractor g) {
		var player = Minecraft.getInstance().player;
		var map = SeedMap.get();
		var target = map.navigation();
		if (player == null || map.world() == null || !dimension.equals(player.level().dimension())
				|| maxX <= minX || maxZ <= minZ) return;
		double sx = g.guiWidth() / (maxX - minX), sy = g.guiHeight() / (maxZ - minZ);
		var network = map.world().preview != null ? map.world().preview : map.portalGuide.network();
		if (dimension == Level.NETHER && network != null) {
			for (var span : network.spans()) {
				int left = (int) Math.floor((span.a().x() + 0.5 - minX) * sx);
				int top = (int) Math.floor((span.a().z() + 0.5 - minZ) * sy);
				int right = (int) Math.floor((span.b().x() + 0.5 - minX) * sx);
				int bottom = (int) Math.floor((span.b().z() + 0.5 - minZ) * sy);
				if (right < 0 || bottom < 0 || left >= g.guiWidth() || top >= g.guiHeight()) continue;
				g.fill(Math.max(0, left), Math.max(0, top), Math.min(g.guiWidth()-1, right)+1,
					Math.min(g.guiHeight()-1, bottom)+1, map.world().network().built(span) ? 0xFF94DC88 : 0xFFCE91FF);
			}
		}
		if (target == null) {
			var book = map.world().routes(dimension);
			if (!book.previewing()) return;
			double x = (player.getX() - minX) * sx, y = (player.getZ() - minZ) * sy;
			int number = 0;
			for (var point : book.draft()) {
				double u = (point.pos().getX() + 0.5 - minX) * sx, v = (point.pos().getZ() + 0.5 - minZ) * sy;
				segment(g, x, y, u, v, 0xFFA8DF9A);
				badge(g, u, v, ++number, 0xFFA8DF9A);
				x = u;
				y = v;
			}
			return;
		}
		if (!dimension.equals(target.dimensionKey())) return;
		double x = (target.x() + 0.5 - minX) * sx, y = (target.z() + 0.5 - minZ) * sy;
		segment(g, (player.getX() - minX) * sx, (player.getZ() - minZ) * sy, x, y, 0xFFFFCF52);
		if (target == map.portalGuide.waypoint() && ru.per.jmseedmap.SeedMapConfig.get().showPins
				&& x >= 0 && x < g.guiWidth() && y >= 0 && y < g.guiHeight()) {
			int px = (int) Math.round(x), py = (int) Math.round(y);
			g.fill(px-4, py-4, px+5, py+5, 0xEE20142A);
			g.fill(px-3, py-3, px+4, py+4, 0xFFCE91FF);
			g.fill(px-1, py-1, px+2, py+2, 0xFFFFFFFF);
		}
		if (!map.farm.active()) return;
		var pins = map.farm.pins();
		if (pins.isEmpty() || !pins.getFirst().key().equals(target.key())) return;
		for (int i = 1; i < pins.size(); i++) {
			var pin = pins.get(i);
			if (!dimension.equals(pin.dimensionKey())) break;
			double nextX = (pin.x() + 0.5 - minX) * sx, nextY = (pin.z() + 0.5 - minZ) * sy;
			segment(g, x, y, nextX, nextY, 0xFFF3F3EB);
			x = nextX;
			y = nextY;
		}
		if (map.farm.isExpedition()) {
			int number = map.farm.count() - pins.size();
			for (var pin : pins) {
				badge(g, (pin.x() + 0.5 - minX) * sx, (pin.z() + 0.5 - minZ) * sy,
					++number, pin == pins.getFirst() ? 0xFFFFCF52 : 0xFFFFFFFF);
			}
		}
	}

	private static void badge(GuiGraphicsExtractor g, double x, double y, int number, int color) {
		var font = Minecraft.getInstance().font;
		String label = Integer.toString(number);
		int left = (int) Math.round(x) + 5, top = (int) Math.round(y) - 13;
		if (left < 0 || top < 0 || left + 14 > g.guiWidth() || top + 10 > g.guiHeight()) return;
		g.fill(left - 1, top - 1, left + font.width(label) + 1, top + 9, 0xDD141414);
		g.text(font, label, left, top, color);
	}

	public static void segment(GuiGraphicsExtractor g, double x, double y, double u, double v, int color) {
		double length = Math.hypot(u - x, v - y);
		if (!Double.isFinite(length) || length < 14) return;
		double dx = (u - x) / length, dy = (v - y) / length;
		// Project the screen centre on the line. Never iterate over off-screen kilometres.
		double radius = Math.hypot(g.guiWidth(), g.guiHeight()) / 2 + 5;
		double center = (g.guiWidth() * 0.5 - x) * dx + (g.guiHeight() * 0.5 - y) * dy;
		double start = Math.max(8, Math.floor((center - radius) / 8) * 8);
		double end = Math.min(length - 6, center + radius);
		float rotation = (float) Math.atan2(dy, dx);
		for (double d = start; d < end; d += 8) {
			double px = x + d * dx, py = y + d * dy;
			if (px < -5 || px > g.guiWidth() + 5 || py < -5 || py > g.guiHeight() + 5) continue;
			g.pose().pushMatrix();
			g.pose().translate((float) px, (float) py);
			g.pose().rotate(rotation);
			g.fill(-1, -1, 6, 2, 0xA0000000);
			g.fill(0, 0, 5, 1, color);
			g.pose().popMatrix();
		}
	}
}
