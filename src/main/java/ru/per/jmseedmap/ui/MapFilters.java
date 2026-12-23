package ru.per.jmseedmap.ui;

import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.StructureStyles;

public final class MapFilters {
	private static final int TOP = 35, ROW = 13, SETTINGS = 8;
	private static final List<Integer> SIZES = List.of(50, 75, 100, 125, 150);
	private final MapSurvey survey = new MapSurvey();
	private boolean open, structures;
	private int offset;
	private int typeWidth = 148;
	private final List<StructureStyles.Group> groups = StructureStyles.groups();

	public static void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			String type = screen.getClass().getName();
			if (!type.equals("xaero.map.gui.GuiMap") && !type.equals("journeymap.client.ui.fullscreen.Fullscreen")) return;
			MapFilters filters = new MapFilters();
			ScreenEvents.afterExtract(screen).register((s, g) -> {
				int x = g.mouseX(), y = g.mouseY();
				var cfg = SeedMapConfig.get();
				var world = SeedMap.get().world();
				filters.survey.draw(s, g, x, y, filters.open);
				if (cfg.enabled && cfg.routeLine && world != null && (world.preview != null || world.target() != null || SeedMap.get().portalGuide.active() || (mc.level != null && world.routes(mc.level.dimension()).previewing()))) {
					for (var backend : SeedMap.get().backends()) backend.drawRoute(type, g);
				}
				filters.draw(s, g, x, y);
				filters.survey.actions.draw(g, x, y);
			});
			net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!filters.survey.actions.visible() || event.key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) return true;
				filters.survey.actions.close();
				return false;
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (event.button() == 1 && event.hasShiftDown()) {
					filters.survey.actions.close();
					return true;
				}
				return filters.click(s, event.x(), event.y(), event.button());
			});
			ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, dx, dy) -> {
				if (filters.survey.actions.visible()) return false;
				if (!filters.open || !filters.inside(s, x, y)) return true;
				filters.offset = Math.clamp(filters.offset - (int) Math.signum(dy), 0, filters.total() - filters.rows(s));
				return false;
			});
		});
	}

	private int total() {
		return structures ? groups.size() : SETTINGS;
	}

	private int rows(Screen s) {
		return Math.clamp((s.height - TOP - 36) / ROW, 1, Math.min(8, total()));
	}

	private int width() {
		return !open ? 58 : structures ? typeWidth : 132;
	}

	private boolean inside(Screen s, double x, double y) {
		return x >= 6 && x < 6 + width() && y >= TOP && y < TOP + ROW * (open ? rows(s) + 1 : 1);
	}

	private boolean click(Screen s, double x, double y, int button) {
		if (survey.actions.visible()) {
			survey.actions.select(x, y, button);
			return false;
		}
		if (!open && survey.click(s, x, y, button)) return false;
		if (!inside(s, x, y)) return true;
		if (button != 0) return false;
		int row = (int) (y - TOP) / ROW - 1;
		if (row < 0) {
			if (structures && x < 6 + width() - 22) structures = false;
			else {
				open = !open;
				structures = false;
			}
			offset = 0;
			return false;
		}
		int i = row + offset + (structures ? SETTINGS : 0);
		var cfg = SeedMapConfig.get();
		switch (i) {
			case 0 -> cfg.clusterMarkers = !cfg.clusterMarkers;
			case 1 -> cfg.showBiomes = !cfg.showBiomes;
			case 2 -> cfg.routeLine = !cfg.routeLine;
			case 3 -> {
				var modes = SeedMapConfig.VisitedMode.values();
				cfg.visitedMode = modes[(cfg.visitedMode.ordinal() + 1) % modes.length];
			}
			case 4 -> cfg.markerPercent = SIZES.get((SIZES.indexOf(cfg.markerPercent) + 1) % SIZES.size());
			case 5 -> {
				cfg.relief = !(cfg.showBiomes && cfg.relief);
				if (cfg.relief) cfg.showBiomes = true;
			}
			case 6 -> {
				var font = Minecraft.getInstance().font;
				int widest = groups.stream().mapToInt(g -> font.width(g.displayName())).max().orElse(0);
				typeWidth = Math.clamp(widest + 60, 148, 196);
				structures = true;
				offset = 0;
				return false;
			}
			case 7 -> {
				Minecraft.getInstance().gui.setScreen(new ExpeditionScreen(s));
				return false;
			}
			default -> {
				var group = groups.get(i - SETTINGS);
				if (x < width() - 30) group.setEnabled(!group.isEnabled());
				else {
					int next = SIZES.indexOf(cfg.markerSizes.getOrDefault(group.key(), 0)) + 1;
					if (next == SIZES.size()) cfg.markerSizes.remove(group.key());
					else cfg.markerSizes.put(group.key(), SIZES.get(next));
				}
			}
		}
		SeedMap.get().invalidateVisuals();
		SeedMapConfig.save();
		return false;
	}

	private void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my) {
		var font = Minecraft.getInstance().font;
		var cfg = SeedMapConfig.get();
		g.fill(6, TOP, 6 + width(), TOP + ROW, 0xEF171717);
		String title = structures ? "< " + I18n.get("jm_seedmap.search.tab_structures") : "SeedMap";
		g.text(font, title, 10, TOP + 3, -1);
		g.text(font, open ? "−" : "+", width() - 5, TOP + 3, -1);
		if (!open) return;
		int n = rows(screen);
		if (n < total()) {
			String page = (offset + 1) + "-" + (offset + n) + "/" + total();
			g.text(font, page, width() - 16 - font.width(page), TOP + 3, 0xFFBBBBBB);
		}
		for (int r = 0; r < n; r++) {
			int i = offset + r + (structures ? SETTINGS : 0), y = TOP + (r + 1) * ROW;
			var group = i < SETTINGS ? null : groups.get(i - SETTINGS);
			String name = switch (i) {
				case 0 -> I18n.get("jm_seedmap.cluster");
				case 1 -> I18n.get("jm_seedmap.opt.biomes");
				case 2 -> I18n.get("jm_seedmap.line");
				case 3 -> I18n.get("jm_seedmap.opt.visited");
				case 4 -> I18n.get("jm_seedmap.marker_size");
				case 5 -> I18n.get("jm_seedmap.relief");
				case 6 -> I18n.get("jm_seedmap.search.tab_structures");
				case 7 -> I18n.get("jm_seedmap.trip");
				default -> group.displayName();
			};
			boolean on = switch (i) {
				case 0 -> cfg.clusterMarkers;
				case 1 -> cfg.showBiomes;
				case 2 -> cfg.routeLine;
				case 5 -> cfg.relief && cfg.showBiomes;
				default -> group == null || group.isEnabled();
			};
			String value = switch (i) {
				case 3 -> I18n.get("jm_seedmap.visited." + cfg.visitedMode.name().toLowerCase(Locale.ROOT));
				case 4 -> cfg.markerPercent + "%";
				case 6, 7 -> ">";
				default -> on ? "✔" : "–";
			};
			boolean hover = inside(screen, mx, my) && my >= y && my < y + ROW;
			g.fill(6, y, 6 + width(), y + ROW, hover ? 0xF0404040 : 0xE9111111);
			int edge = group == null ? width() : width() - 34;
			int room = edge - 15 - font.width(value);
			boolean clipped = font.width(name) > room;
			String text = clipped ? font.plainSubstrByWidth(name, room - font.width("…")) + "…" : name;
			if (clipped && hover) {
				g.fill(width() + 8, y, width() + 16 + font.width(name), y + ROW, 0xEF111111);
				g.text(font, name, width() + 12, y + 3, -1);
			}
			g.text(font, text, 10, y + 3, on ? -1 : 0xFFAAAAAA);
			g.text(font, value, edge - font.width(value), y + 3, on ? 0xFFB4EBA0 : 0xFFAAAAAA);
			if (group != null) {
				Integer size = cfg.markerSizes.get(group.key());
				String label = size == null ? cfg.markerPercent + "%" : size + "%";
				g.fill(width() - 30, y, width() + 6, y + ROW, hover && mx >= width() - 30 ? 0x70999999 : 0x33111111);
				g.text(font, label, width() - font.width(label), y + 3, size == null ? 0xFFB6B6B6 : 0xFFFFCF52);
			}
		}
	}
}
