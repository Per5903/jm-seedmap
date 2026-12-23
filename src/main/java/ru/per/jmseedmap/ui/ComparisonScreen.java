package ru.per.jmseedmap.ui;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.core.PlaceComparison;
import ru.per.jmseedmap.core.PlaceComparison.Order;
import ru.per.jmseedmap.core.PlaceComparison.Place;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.StructureStyles;
import ru.per.jmseedmap.core.Survey;

final class ComparisonScreen extends SeedScreen {
	private final SeedMap map = SeedMap.get();
	private final PlaceComparison saved = map.comparison;
	private Order order = Order.ADDED;
	private List<Place> columns = List.of();
	private int selected;
	private double x, z;

	ComparisonScreen(Screen parent) {
		super(parent, Minecraft.getInstance().options, tr("title"));
	}

	private static Component tr(String id, Object... args) {
		return Component.translatable("jm_seedmap.compare." + id, args);
	}

	private static String biome(Place place) {
		return SearchScreen.biomeNameOf(Identifier.parse(place.hit().biome()));
	}

	@Override
	protected void init() {
		layout.removeChildren();
		var player = Minecraft.getInstance().player;
		if (player != null) {
			x = player.getX();
			z = player.getZ();
		}
		columns = saved.sorted(order, x, z);
		selected = Math.clamp(selected, 0, Math.max(0, columns.size() - 1));
		if (saved.active(map.places) && !map.places.hits().equals(columns.stream().map(Place::hit).toList())) showMap();
		super.init();
	}

	@Override
	public void tick() {
		super.tick();
		if (saved.entries().isEmpty()) {
			Minecraft.getInstance().gui.setScreen(null);
			return;
		}
		var player = Minecraft.getInstance().player;
		if (player != null && Math.hypot(player.getX() - x, player.getZ() - z) >= 1) {
			var current = columns.get(selected);
			selected = saved.sorted(order, player.getX(), player.getZ()).indexOf(current);
			double scroll = list.scrollAmount();
			rebuildWidgets();
			list.setScrollAmount(scroll);
		}
	}

	private void showMap() {
		map.places = columns.isEmpty() ? null : saved.layer(new Survey.Area(Level.OVERWORLD, 0, 0, 0, 0, 0), columns);
	}

	private void changeOrder() {
		var current = columns.get(selected);
		var values = Order.values();
		do {
			order = values[(order.ordinal() + 1) % values.length];
		} while (order == Order.RISE && columns.stream().noneMatch(p -> p.hit().site() != null)
			|| order == Order.SCORE && columns.stream().noneMatch(Place::ranked));
		selected = saved.sorted(order, x, z).indexOf(current);
		rebuildWidgets();
	}

	private void removeSelected() {
		saved.remove(saved.indexOf(columns.get(selected).hit()));
		if (saved.entries().isEmpty()) {
			if (saved.active(map.places)) map.places = null;
			onClose();
		} else rebuildWidgets();
	}

	private void navigate() {
		var place = columns.get(selected);
		var hit = place.hit();
		var pos = new BlockPos(hit.x(), hit.site() == null ? 64 : hit.site().center() + 1, hit.z());
		map.setTarget(Level.OVERWORLD, pos, "survey", biome(place), 0xFFCE68);
		Minecraft.getInstance().gui.setScreen(null);
	}

	@Override
	protected void addTitle() {
		layout.setHeaderHeight(54);
		if (columns.isEmpty()) return;
		var header = layout.addToHeader(LinearLayout.vertical().spacing(3));
		var top = header.addChild(LinearLayout.horizontal().spacing(3));
		var sort = top.addChild(Button.builder(tr(order.name().toLowerCase(Locale.ROOT)), b -> changeOrder()).width(100).build());
		sort.active = columns.size() > 1;
		int width = 207 / columns.size() - 3;
		for (int i = 0; i < columns.size(); i++) {
			int index = i;
			var label = Component.literal((i + 1) + ". " + biome(columns.get(i)));
			if (i == selected) label.withColor(0xB6F894);
			top.addChild(Button.builder(label, b -> {
				selected = index;
				rebuildWidgets();
			}).width(width).build());
		}
		var actions = header.addChild(LinearLayout.horizontal().spacing(3));
		actions.addChild(Button.builder(tr("go", selected + 1), b -> navigate()).width(100).build());
		var marks = actions.addChild(Button.builder(tr(saved.active(map.places) ? "hide" : "show"), b -> {
			if (saved.active(map.places)) map.places = null;
			else showMap();
			rebuildWidgets();
		}).width(100).build());
		marks.active = map.hasWorldMap();
		actions.addChild(Button.builder(tr("remove", selected + 1), b -> removeSelected()).width(100).build());
	}

	@Override
	protected void addOptions() {
		if (columns.isEmpty()) return;
		row(tr("coords"), p -> p.hit().x() + ", " + p.hit().z());
		row(tr("fromPlayer"), p -> metres(Math.round(p.distance(x, z))));
		if (columns.stream().anyMatch(Place::ranked))
			row(tr("scoreLabel"), p -> p.ranked() ? p.hit().value() + "%" : "—");
		var neighbors = new LinkedHashSet<PlaceComparison.Neighbor>();
		for (var p : columns) neighbors.addAll(p.neighbors());
		for (var n : neighbors) {
			String title = n.structure() ? StructureStyles.group(n.id()).displayName()
				: SearchScreen.biomeNameOf(Identifier.parse(n.id()));
			row(Component.literal(title), p -> {
				int i = p.neighbors().indexOf(n);
				if (i < 0) return "—";
				int distance = p.hit().distances().get(i);
				return distance < 0 ? ">" + metres(p.conditions().get(i).radius()) : "≈" + metres(distance);
			});
		}
		if (columns.stream().anyMatch(p -> p.hit().site() != null)) {
			row(tr("size"), p -> p.hit().site() == null ? "—" : p.hit().site().side() + "×" + p.hit().site().side());
			row(tr("riseLabel"), p -> p.rise() == Integer.MAX_VALUE ? "—" : metres(p.rise()));
		}
		addLine(tr("legend"));
	}

	private static String metres(long distance) { return tr("metres", distance).getString(); }

	private void row(Component label, Function<Place, String> value) {
		var values = columns.stream().map(value).map(Component::literal).toList();
		var row = new Button(0, 0, 310, 20, label, b -> {}, b -> b.get()) {
			@Override
			protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float tick) {
				int w = 207 / values.size();
				g.fill(getX(), getY(), getX() + 310, getY() + 20, compact() ? 0x66000000 : 0x30000000);
				FitText.draw(g, label, getX() + 3, getY(), 96, 0xFFDDDDDD, false);
				for (int i = 0; i < values.size(); i++) {
					int left = getX() + 103 + i * w;
					if (i == selected) g.fill(left, getY(), left + w - 2, getY() + 20, 0x80356838);
					FitText.draw(g, values.get(i), left + 1, getY(), w - 4, i == selected ? 0xFFBEF199 : -1, true);
				}
			}
		};
		row.active = false;
		list.addBig(row);
	}
}
