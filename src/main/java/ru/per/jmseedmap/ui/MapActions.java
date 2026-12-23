package ru.per.jmseedmap.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.TravelLog.Gate;
import ru.per.jmseedmap.core.WorldData;
import ru.per.jmseedmap.map.RouteLayer;

final class MapActions {
	private record Action(String label, Runnable run) {}
	private final List<Action> actions = new ArrayList<>();
	private static final int ROW = 14;
	private int left, top, width;
	private String title;
	private WorldData world;

	boolean visible() { return !actions.isEmpty(); }
	void close() { actions.clear(); }

	private void add(String key, Runnable action) {
		actions.add(new Action(I18n.get("jm_seedmap.action." + key), action));
	}

	boolean open(Screen screen, RouteLayer view, double mx, double my) {
		var mc = Minecraft.getInstance();
		var map = SeedMap.get();
		world = map.world();
		if (world == null || mc.level == null || view.dimension() != mc.level.dimension()) return false;
		int x = (int)Math.floor(view.minX() + mx * (view.maxX()-view.minX()) / screen.width);
		int z = (int)Math.floor(view.minZ() + my * (view.maxZ()-view.minZ()) / screen.height);
		if (Math.abs((long)x) > 29999984 || Math.abs((long)z) > 29999984) return false;
		close();
		String coords = x + " " + z;
		title = "X " + x + "   Z " + z;
		String dim = view.dimension().identifier().toString();
		String key = "manual|" + dim + "|" + coords;
		var pin = world.pin(key);
		add(pin == null ? "pin" : "unpin", () -> {
			if (pin != null) map.removePin(pin);
			else {
				world.addPin(new WorldData.Pin(key, dim, x, 64, z, "minecraft:compass", coords, 0xFFD477, false));
				map.pinsChanged();
			}
		});
		add("go", () -> {
			map.setTarget(view.dimension(), new BlockPos(x, 64, z), "minecraft:compass", coords, 0xFFD477);
		});
		boolean nether = view.dimension() == Level.NETHER;
		if (nether || view.dimension() == Level.OVERWORLD) {
			add("via", () -> NetherScreen.preview(screen, x, 64, z, nether));
			var gate = new Gate(nether, x, 64, z);
			if (!world.tunnelStops().contains(gate)) add("network", () -> {
				if (world.network().base() == null && mc.player != null)
					world.network().base(new Gate(nether, mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()));
				world.toggleStop(gate);
				if (map.portalGuide.network() != null) map.portalGuide.stop();
				mc.gui.setScreen(new NetherScreen(screen).network(world));
			});
		}
		add("near", () -> mc.gui.setScreen(SearchScreen.nearbyAt(screen, x, z)));
		add("copy", () -> {
			mc.keyboardHandler.setClipboard(coords);
			if (mc.player != null) mc.player.sendOverlayMessage(Component.translatable("jm_seedmap.trip.copied"));
		});
		width = mc.font.width(title) + 10;
		for (Action a : actions) width = Math.max(width, mc.font.width(a.label()) + 10);
		left = Math.clamp((int)mx, 1, Math.max(1, screen.width - width - 2));
		top = Math.clamp((int)my, 1, Math.max(1, screen.height - ROW*(actions.size()+1) - 2));
		return true;
	}

	void select(double x, double y, int button) {
		int row = (int)Math.floor((y-top)/ROW) - 1;
		Action item = row >= 0 && row < actions.size() ? actions.get(row) : null;
		close();
		if (item != null && x >= left && x < left+width && button == 0 && world == SeedMap.get().world())
			item.run().run();
	}

	void draw(GuiGraphicsExtractor g, int mx, int my) {
		if (!visible()) return;
		var font = Minecraft.getInstance().font;
		boolean compact = SeedScreen.compact();
		int bottom = top + ROW * (actions.size()+1);
		if (!compact) g.fill(left-1, top-1, left+width+1, bottom+1, 0xFF818181);
		g.fill(left, top, left+width, bottom, compact ? 0xF0111111 : 0xFF303030);
		g.text(font, title, left+5, top+3, 0xFFFFD477);
		for (int i = 0; i < actions.size(); i++) {
			int y = top + ROW*(i+1);
			boolean hover = mx >= left && mx < left+width && my >= y && my < y+ROW;
			if (hover) g.fill(left, y, left+width, y+ROW, 0x55FFFFFF);
			g.text(font, actions.get(i).label(), left+5, y+3, -1);
		}
	}
}
