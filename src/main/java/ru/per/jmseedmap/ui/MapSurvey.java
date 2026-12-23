package ru.per.jmseedmap.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.Survey;
import ru.per.jmseedmap.map.RouteLayer;

final class MapSurvey {
	private static final int LEFT = 66, TOP = 35;
	final MapActions actions = new MapActions();
	private int stage, ax, az, bx, bz, actionEnd, clearEnd, heatEnd, placesEnd;
	private @Nullable RouteLayer view;
	private Survey.@Nullable Result last;
	private int peak;
	private record Strip(int left, int top, int right, int bottom, int color) {}
	private final java.util.List<Strip> strips = new java.util.ArrayList<>();

	private static String text(String key, Object... args) {
		return I18n.get("jm_seedmap.survey." + key, args);
	}

	private int worldX(Screen s, double x) { return (int) Math.floor(view.minX() + x * (view.maxX()-view.minX())/s.width); }
	private int worldZ(Screen s, double y) { return (int) Math.floor(view.minZ() + y * (view.maxZ()-view.minZ())/s.height); }
	private boolean tooBig() { return Math.abs(ax-bx) > 4096 || Math.abs(az-bz) > 4096; }

	boolean click(Screen screen, double x, double y, int button) {
		if (view == null) return false;
		if (button == 1 && stage != 0) {
			stage = 0;
			return true;
		}
		if (button == 1 && x >= 5 && x < screen.width-5 && y > TOP+13 && y < screen.height-24
				&& ru.per.jmseedmap.SeedMapConfig.get().enabled) return actions.open(screen, view, x, y);
		if (button != 0) return false;
		if (y >= TOP && y < TOP + 13 && x >= LEFT && x < placesEnd) {
			if (x < actionEnd) {
				if (stage == 3 && !tooBig()) {
					var area = new Survey.Area(view.dimension(), Math.min(ax,bx), Math.min(az,bz), Math.max(ax,bx), Math.max(az,bz), 0);
					Minecraft.getInstance().gui.setScreen(new SurveyScreen(screen, area));
				} else stage = stage == 0 ? 1 : 0;
			} else if (x < clearEnd) stage = 0;
			else if (x < heatEnd) SeedMap.get().density = null;
			else SeedMap.get().places = null;
			return true;
		}
		if (stage != 1 && stage != 2 || x < 65 && y >= TOP && y < TOP+13) return false;
		bx = worldX(screen, x);
		bz = worldZ(screen, y);
		if (stage == 1) { ax = bx; az = bz; }
		stage++;
		return true;
	}

	void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my, boolean open) {
		var mc = Minecraft.getInstance();
		var old = view;
		view = null;
		for (var backend : SeedMap.get().backends()) {
			view = backend.viewport(screen.getClass().getName());
			if (view != null) break;
		}
		if (view == null || mc.level == null || !mc.level.dimension().equals(view.dimension())
				|| view.maxX() <= view.minX() || view.maxZ() <= view.minZ()) {
			view = null;
			actions.close();
			stage = 0;
			return;
		}
		if (old != null && !old.dimension().equals(view.dimension())) stage = 0;
		double sx = screen.width/(view.maxX()-view.minX()), sy = screen.height/(view.maxZ()-view.minZ());
		var heat = SeedMap.get().density;
		boolean visible = heat != null && heat.area().dimension().equals(view.dimension());
		if (visible) drawHeat(g, heat, sx, sy);
		else if (last != null) {
			last = null;
			strips.clear();
		}
		var places = SeedMap.get().places;
		boolean marked = places != null && places.area().dimension().equals(view.dimension());
		if (marked) drawPlaces(screen, g, places, sx, sy, mx, my);
		if (!open && my > TOP+13) SeedMap.get().index.focus(view.dimension(), worldX(screen, mx), worldZ(screen, my));
		if (open) return;
		if (stage == 2) {
			bx = worldX(screen, mx);
			bz = worldZ(screen, my);
		}
		if (stage >= 2) {
			int x1 = (int) ((ax-view.minX())*sx), x2 = (int) ((bx-view.minX())*sx);
			int y1 = (int) ((az-view.minZ())*sy), y2 = (int) ((bz-view.minZ())*sy);
			int l = Math.min(x1,x2), r = Math.max(x1,x2), t = Math.min(y1,y2), b = Math.max(y1,y2);
			int color = tooBig() ? 0xFFFF9681 : 0xFFFFD477;
			g.fill(l,t,r,b,0x24FFE599);
			g.fill(l,t,r,t+1,color);
			g.fill(l,b,r,b+1,color);
			g.fill(l,t,l+1,b,color);
			g.fill(r,t,r+1,b,color);
			RouteLayer.segment(g,x1,y1,x2,y2,color);
			String value = text("measure", Math.round(Math.hypot(ax-bx,az-bz)), Math.abs(ax-bx), Math.abs(az-bz));
			chip(g, Math.clamp((l+r-mc.font.width(value))/2, 2, Math.max(2,screen.width-mc.font.width(value)-10)),
				Math.clamp((t+b)/2, 50, screen.height-16), value, color);
		}
		String action = switch (stage) {
			case 1 -> "first";
			case 2 -> "second";
			case 3 -> tooBig() ? "large" : "scanArea";
			default -> "ruler";
		};
		actionEnd = chip(g, LEFT, TOP, text(action), -1);
		clearEnd = stage == 3 ? chip(g, actionEnd, TOP, "×", 0xFFFFBE98) : actionEnd;
		heatEnd = visible ? chip(g, clearEnd, TOP, text("legend", peak), 0xFFFFD477) : clearEnd;
		placesEnd = marked ? chip(g, heatEnd, TOP, text("placeLegend", places.hits().size()), 0xFFA8EDAE) : heatEnd;
	}

	private void drawPlaces(Screen screen, GuiGraphicsExtractor g, Survey.Result results, double sx, double sy, int mx, int my) {
		var font = Minecraft.getInstance().font;
		String hover = null;
		for (int i = results.hits().size() - 1; i >= 0; i--) {
			var hit = results.hits().get(i);
			int x = (int) Math.round((hit.x() + 0.5 - view.minX()) * sx);
			int y = (int) Math.round((hit.z() + 0.5 - view.minZ()) * sy);
			if (x < 0 || y < 0 || x >= screen.width || y >= screen.height) continue;
			boolean over = Math.abs(x - mx) <= 7 && Math.abs(y - my) <= 7;
			if (over) hover = (i + 1) + ". " + SearchScreen.biomeNameOf(net.minecraft.resources.Identifier.parse(hit.biome()))
				+ " · " + hit.x() + ", " + hit.z();
			int color = over ? 0xFFFFD477 : 0xFFAAFFAA;
			if (over && hit.site() != null) {
				int side = hit.site().side();
				int minX = hit.x() - side / 2, minZ = hit.z() - side / 2;
				int l = (int) Math.round((minX - view.minX()) * sx);
				int t = (int) Math.round((minZ - view.minZ()) * sy);
				int r = (int) Math.round((minX + side - view.minX()) * sx);
				int b = (int) Math.round((minZ + side - view.minZ()) * sy);
				if (r > l && b > t) {
					g.fill(l, t, r, b, 0x24FFD477);
					g.fill(l, t, r, t + 1, color);
					g.fill(l, b - 1, r, b, color);
					g.fill(l, t, l + 1, b, color);
					g.fill(r - 1, t, r, b, color);
				}
			}
			if (!over && Math.min(sx, sy) * 128 < 18) {
				g.fill(x-3, y-3, x+3, y+3, 0xFF111111);
				g.fill(x-2, y-2, x+2, y+2, color);
				continue;
			}
			String number = Integer.toString(i + 1);
			int left = x - font.width(number) / 2;
			g.fill(left-2, y-6, left+font.width(number)+2, y+6, 0xED101610);
			g.text(font, number, left, y-4, color);
		}
		if (hover != null) chip(g, Math.clamp(mx + 9, 0, Math.max(0, screen.width - font.width(hover) - 10)),
			Math.clamp(my - 18, 0, screen.height - 13), hover, -1);
	}

	private void drawHeat(GuiGraphicsExtractor g, Survey.Result data, double sx, double sy) {
		if (last != data) prepare(data);
		for (var strip : strips) {
			if (strip.right < view.minX() || strip.left > view.maxX() || strip.bottom < view.minZ() || strip.top > view.maxZ()) continue;
			int x = (int) Math.round((strip.left-view.minX())*sx), y = (int) Math.round((strip.top-view.minZ())*sy);
			int right = (int) Math.round((strip.right-view.minX())*sx), bottom = (int) Math.round((strip.bottom-view.minZ())*sy);
			if (right > x && bottom > y) g.fill(x, y, right, bottom, strip.color);
		}
	}

	private void prepare(Survey.Result data) {
		last = data;
		strips.clear();
		peak = data.heat().stream().mapToInt(Survey.Cell::count).max().orElse(1);
		var cells = data.heat();
		for (int i = 0; i < cells.size(); i++) {
			var cell = cells.get(i);
			int end = cell.x(), half = cell.size()/2;
			while (i+1 < cells.size()) {
				var next = cells.get(i+1);
				if (next.z() != cell.z() || next.x() != end+cell.size() || next.count() != cell.count()) break;
				end = next.x();
				i++;
			}
			int color = cell.count() == peak ? 0xA4EF4936 : cell.count()*2 >= peak ? 0x82FFB52D : 0x50FFEB77;
			strips.add(new Strip(cell.x()-half, cell.z()-half, end+half, cell.z()+half, color));
		}
	}

	private int chip(GuiGraphicsExtractor g, int x, int y, String label, int color) {
		var font = Minecraft.getInstance().font;
		int end = x + font.width(label) + 10;
		g.fill(x,y,end-2,y+13,0xE9161616);
		g.text(font,label,x+4,y+3,color);
		return end;
	}
}
