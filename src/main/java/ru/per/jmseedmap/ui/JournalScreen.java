package ru.per.jmseedmap.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.core.LootSources;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.StructureStyles;
import ru.per.jmseedmap.core.TravelLog;

final class JournalScreen extends SeedScreen {
	enum Page { TRAVEL, LOOT, GROUPS, STATS }
	private Page page = Page.TRAVEL;
	private final SeedMapConfig cfg = SeedMapConfig.get();
	private final SeedMap map = SeedMap.get();
	private String query = "", item = "", folder = "*", title = "";
	private boolean editing, confirm;
	private EditBox filter;
	private TravelLog.Crossing selected;

	JournalScreen(Screen parent, Page page) {
		this(parent);
		this.page = page;
	}

	JournalScreen(Screen parent) {
		super(parent, Minecraft.getInstance().options, text("journal"));
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("jm_seedmap.travel." + key, args);
	}

	@Override
	protected void init() {
		layout.removeChildren();
		filter = null;
		super.init();
		if (filter != null) {
			setInitialFocus(filter);
			filter.moveCursorToEnd(false);
		}
	}

	@Override
	protected void addTitle() {
		layout.setHeaderHeight(30);
		var tabs = layout.addToHeader(net.minecraft.client.gui.layouts.LinearLayout.horizontal().spacing(3));
		for (Page value : Page.values()) {
			var button = Button.builder(text(value.name().toLowerCase(Locale.ROOT)), b -> {
				page = value;
				confirm = false;
				rebuildWidgets();
			}).width(75).build();
			button.active = value != page;
			tabs.addChild(button);
		}
	}

	@Override
	protected void addOptions() {
		var mc = Minecraft.getInstance();
		if (map.world() == null || mc.player == null || mc.level == null) return;
		switch (page) {
			case TRAVEL -> portals(mc);
			case LOOT -> loot();
			case GROUPS -> collections();
			case STATS -> stats(mc);
		}
	}

	private void portals(Minecraft mc) {
		var travel = map.world().travel;
		list.addBig(NetherScreen.open(this));
		list.addSmall(toggle("record", cfg.recordPortals, () -> cfg.recordPortals = !cfg.recordPortals),
			toggle("use", cfg.usePortals, () -> cfg.usePortals = !cfg.usePortals));
		var target = map.world().target();
		if (target != null && target.dimensionKey().equals(Level.OVERWORLD) && mc.level.dimension().equals(Level.OVERWORLD)) {
			var via = travel.shortcut(mc.player.getX(), mc.player.getZ(), target.x()+0.5, target.z()+0.5);
			if (via != null) list.addHeader(text("compare", via.distance(), via.saved()));
		}
		list.addHeader(text("links", travel.links().size()));
		if (travel.links().isEmpty()) {
			addLine(text("walk"));
			addLine(text("both"));
		}
		for (var link : travel.links()) {
			var gate = link.from();
			var row = new IconButton(StructureStyles.itemIcon("minecraft:ruined_portal"), 310,
				text(gate.nether() ? "return" : "enter"), Component.literal(gate.coords()), b -> {
					selected = selected == link ? null : link;
					confirm = false;
					rebuildWidgets();
				});
			list.addBig(row);
			if (selected != link) continue;
			addLine(text("exit", link.to().coords()));
			var go = Button.builder(text("guide"), b -> {
				map.setTarget(gate.dimension(), new BlockPos(gate.x(), gate.y(), gate.z()), "portal", text("gate").getString(), 0xC080FF);
				mc.gui.setScreen(null);
			}).build();
			go.active = mc.level.dimension().equals(gate.dimension());
			list.addSmall(go, Button.builder(text(confirm ? "sure" : "forget"), b -> {
				if (confirm) {
					travel.forget(link);
					map.world().markDirty();
					selected = null;
				}
				confirm = !confirm;
				rebuildWidgets();
			}).build());
		}
	}

	private Button toggle(String key, boolean value, Runnable change) {
		return new ToggleIconButton(null, 150, text(key), () -> value, b -> {
			change.run();
			SeedMapConfig.save();
			rebuildWidgets();
		});
	}

	private void loot() {
		if (!item.isEmpty()) {
			var findAll = Button.builder(text("all"), b -> find(new ArrayList<>(LootSources.items().get(item)), LootSources.name(item))).build();
			var here = SearchScreen.groupsHere();
			findAll.active = here.stream().anyMatch(g -> LootSources.items().get(item).contains(g.key()));
			list.addSmall(Button.builder(text("back"), b -> {
				item = "";
				rebuildWidgets();
			}).build(), findAll);
			addLine(Component.literal(LootSources.name(item)));
			addLine(text("possible"));
			for (String key : LootSources.items().get(item)) {
				var group = StructureStyles.group(key);
				var row = new IconButton(StructureStyles.itemIcon(group.iconId()), 310, Component.literal(group.displayName()),
					text(here.contains(group) ? "nearest" : "elsewhere"), b -> find(List.of(key), group.displayName()));
				row.active = here.contains(group);
				list.addBig(row);
			}
			return;
		}
		filter = new EditBox(font, 0, 0, 310, 20, text("hint"));
		if (query.isEmpty()) filter.setSuggestion("  " + text("hint").getString());
		filter.setValue(query);
		filter.setResponder(input -> {
			query = input;
			rebuildWidgets();
		});
		list.addBig(filter);
		addLine(text("possible"));
		var q = query.strip().toLowerCase(Locale.ROOT);
		var matches = LootSources.items().keySet().stream().filter(id ->
			id.contains(q) || LootSources.name(id).toLowerCase(Locale.ROOT).contains(q)).sorted(Comparator.comparing(LootSources::name)).toList();
		if (matches.isEmpty()) list.addHeader(text("none"));
		for (String id : matches) {
			list.addBig(Button.builder(Component.literal(LootSources.name(id)), b -> {
				item = id;
				rebuildWidgets();
			}).build());
		}
	}

	private void find(List<String> keys, String name) {
		var groups = keys.stream().map(StructureStyles::group).toList();
		Minecraft.getInstance().gui.setScreen(null);
		map.findNearest(id -> groups.stream().anyMatch(g -> g.contains(id)), name);
	}

	private void collections() {
		var names = new ArrayList<>(cfg.collections.keySet());
		names.remove("*");
		names.addFirst("*");
		if (editing) {
			var keys = cfg.collections.computeIfAbsent(folder, k -> new ArrayList<>());
			list.addBig(Button.builder(text("toLists"), b -> {
				editing = false;
				rebuildWidgets();
			}).build());
			for (var group : SearchScreen.groupsHere()) {
				list.addBig(new ToggleIconButton(on -> StructureStyles.itemIcon(group.iconId()), 310,
					Component.literal(group.displayName()), () -> keys.contains(group.key()), b -> {
						if (!keys.remove(group.key())) keys.add(group.key());
						SeedMapConfig.save();
					}));
			}
			return;
		}
		var name = new EditBox(font, 0, 0, 150, 20, text("folder"));
		name.setHint(text("folder"));
		name.setMaxLength(24);
		name.setValue(title);
		var create = Button.builder(text("create"), b -> {
			folder = title.strip();
			title = "";
			editing = true;
			confirm = false;
			cfg.collections.put(folder, new ArrayList<>());
			SeedMapConfig.save();
			rebuildWidgets();
		}).build();
		create.active = !title.isBlank() && !names.contains(title.strip());
		name.setResponder(value -> {
			title = value;
			create.active = !value.isBlank() && !names.contains(value.strip());
		});
		list.addSmall(name, create);
		var here = SearchScreen.groupsHere();
		for (var key : names) {
			var keys = cfg.collections.getOrDefault(key, List.of());
			var label = key.equals("*") ? text("stars") : Component.literal(key);
			var go = Button.builder(label.copy().append(" (" + keys.size() + ")"), b -> find(keys, label.getString())).build();
			go.active = here.stream().anyMatch(g -> keys.contains(g.key()));
			list.addSmall(go, Button.builder(text("edit"), b -> {
				folder = key;
				editing = true;
				confirm = false;
				rebuildWidgets();
			}).build());
			if (key.equals("*")) continue;
			list.addBig(Button.builder(text(confirm && folder.equals(key) ? "sure" : "delete"), b -> {
				if (confirm && folder.equals(key)) {
					cfg.collections.remove(key);
					SeedMapConfig.save();
					confirm = false;
				} else {
					folder = key;
					confirm = true;
				}
				rebuildWidgets();
			}).build());
		}
		addLine(text("groupHint"));
	}

	private void stats(Minecraft mc) {
		var world = map.world();
		var book = world.routes(mc.level.dimension());
		list.addHeader(text("world"));
		addLine(text("visited", world.visitedCount()));
		addLine(text("links", world.travel.links().size()));
		addLine(text("ships", world.travel.checked(), world.travel.available()));
		list.addHeader(text("dimension"));
		addLine(text("plans", book.names().size(), book.draft().size()));
		addLine(text("progress", book.visited(), book.skipped(), book.remaining().size()));
		list.addBig(toggle("compass", cfg.compass, () -> cfg.compass = !cfg.compass));
	}
}
