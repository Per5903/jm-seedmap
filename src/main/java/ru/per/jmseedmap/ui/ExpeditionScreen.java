package ru.per.jmseedmap.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import ru.per.jmseedmap.core.RouteBook;
import ru.per.jmseedmap.core.RouteCode;
import ru.per.jmseedmap.gen.FoundStructure;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.Expedition;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.StructureStyles;

final class ExpeditionScreen extends SeedScreen {
	private final List<String> selected = new ArrayList<>();
	private boolean optimize = true, loading, failed;
	private @Nullable Expedition preview;
	private int request;
	private int focus = -1;
	private boolean invalidCode;
	private boolean library, saving, duplicate, editingDraft, clearing;
	private String name = "", deleting = "";
	private @Nullable Component notice;

	private RouteBook book() {
		return SeedMap.get().world().routes(Minecraft.getInstance().level.dimension());
	}

	ExpeditionScreen(Screen parent) {
		super(parent, Minecraft.getInstance().options, Component.translatable("jm_seedmap.trip"));
	}

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
	}

	@Override
	protected void addOptions() {
		var mc = Minecraft.getInstance();
		var map = SeedMap.get();
		if (mc.level == null || mc.player == null || map.world() == null) return;
		var book = book();
		if (library && !loading) {
			showLibrary(book);
			return;
		}
		if (preview != null) {
			showPreview(preview);
			return;
		}
		if (loading) {
			list.addHeader(text("loading"));
			list.addBig(Button.builder(text("edit"), b -> edit()).build());
			return;
		}
		if (map.farm.isExpedition()) {
			list.addBig(Button.builder(text("pause"), b -> {
				map.farm.pause();
				rebuildWidgets();
			}).build());
		} else if (!map.farm.active() && !book.remaining().isEmpty()) {
			list.addBig(Button.builder(text("resume", book.remaining().size()), b -> {
				if (map.farm.resume()) mc.gui.setScreen(null);
				else rebuildWidgets();
			}).build());
		}
		var draft = Button.builder(text("draft", book.draft().size()), b -> {
			editingDraft = true;
			update(book.draft(), false);
		}).build();
		draft.active = !book.draft().isEmpty();
		list.addSmall(draft, Button.builder(text("library", book.names().size()), b -> {
			library = true;
			rebuildWidgets();
		}).build());
		var plan = Button.builder(text("plan", selected.size()), b -> calculate()).build();
		plan.active = !selected.isEmpty();
		list.addSmall(Button.builder(text(optimize ? "shortest" : "manual"), b -> {
			optimize = !optimize;
			rebuildWidgets();
		}).build(), plan);
		list.addHeader(text(failed ? "failed" : "hint"));
		List<Button> buttons = new ArrayList<>();
		for (var group : SearchScreen.groupsHere()) {
			int index = selected.indexOf(group.key());
			var detail = index < 0 ? Component.empty() : Component.literal(optimize ? "✔" : Integer.toString(index + 1)).withColor(0xAAFF88);
			var button = new IconButton(StructureStyles.itemIcon(group.iconId()), 150,
				Component.literal(group.displayName()), detail, b -> {
					double scroll = list.scrollAmount();
					if (!selected.remove(group.key())) selected.add(group.key());
					failed = false;
					rebuildWidgets();
					list.setScrollAmount(scroll);
				});
			button.active = index >= 0 || selected.size() < 10;
			buttons.add(button);
		}
		for (int i = 0; i < buttons.size(); i += 2) {
			list.addSmall(buttons.get(i), i + 1 < buttons.size() ? buttons.get(i + 1) : null);
		}
	}

	private void edit() {
		request++;
		preview = null;
		focus = -1;
		editingDraft = saving = duplicate = clearing = false;
		notice = null;
		name = "";
		loading = false;
		rebuildWidgets();
	}

	private void calculate() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		var map = SeedMap.get();
		var world = map.world();
		var level = mc.level;
		int token = ++request;
		loading = true;
		rebuildWidgets();
		Expedition.plan(map, level.dimension(), mc.player.getX(), mc.player.getZ(),
			selected.stream().map(StructureStyles::group).toList(), optimize)
			.whenComplete((route, error) -> mc.execute(() -> {
				if (request != token || mc.gui.screen() != this) return;
				loading = false;
				failed = error != null || world != map.world() || level != mc.level;
				preview = failed ? null : route;
				rebuildWidgets();
			}));
	}

	private void update(List<FoundStructure> stops, boolean shortest) {
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		preview = Expedition.measure(stops, player.getX(), player.getZ(), shortest, List.of());
		if (editingDraft) book().draft(preview.stops());
		notice = null;
		clearing = false;
		focus = -1;
		if (stops.isEmpty()) edit();
		else rebuildWidgets();
	}

	private void importCode() {
		var mc = Minecraft.getInstance();
		var map = SeedMap.get();
		var world = map.world();
		var level = mc.level;
		int token = ++request;
		try {
			var lookup = RouteCode.resolve(map.index, level.dimension(), mc.keyboardHandler.getClipboard());
			loading = true;
			rebuildWidgets();
			lookup.whenComplete((points, error) -> mc.execute(() -> {
				if (token != request || mc.gui.screen() != this) return;
				loading = false;
				invalidCode = error != null || world != map.world() || level != mc.level;
				if (invalidCode) rebuildWidgets();
				else {
					library = false;
					update(points, false);
				}
			}));
		} catch (IllegalArgumentException ex) {
			invalidCode = true;
			rebuildWidgets();
		}
	}

	private void showLibrary(RouteBook book) {
		list.addBig(Button.builder(text("back"), b -> {
			library = false;
			deleting = "";
			rebuildWidgets();
		}).build());
		list.addBig(Button.builder(text("import"), b -> importCode()).build());
		if (invalidCode) list.addHeader(text("badCode"));
		if (book.names().isEmpty()) list.addHeader(text("empty"));
		for (String title : book.names()) {
			var points = book.load(title);
			if (points.isEmpty()) continue;
			var row = new IconButton(StructureStyles.itemIcon(points.getFirst().displayId()), 310,
				Component.literal(title), text("points", points.size()), b -> {
					library = false;
					deleting = "";
					update(points, false);
				});
			list.addBig(row);
			if (deleting.equals(title)) {
				list.addSmall(Button.builder(text("cancel"), b -> {
					deleting = "";
					rebuildWidgets();
				}).build(), Button.builder(text("confirm"), b -> {
					book.delete(title);
					deleting = "";
					rebuildWidgets();
				}).build());
			} else {
				list.addSmall(Button.builder(text("copy"), b -> copy(points, b)).build(),
					Button.builder(text("delete"), b -> {
						deleting = title;
						rebuildWidgets();
					}).build());
			}
		}
	}

	private void copy(List<FoundStructure> stops, Button button) {
		var lines = new StringBuilder(stops.getFirst().dimension().identifier().toString());
		int i = 0;
		for (var s : stops) {
			lines.append("\n").append(++i).append(". ").append(StructureStyles.displayName(s.displayId()))
				.append("  ").append(s.pos().toShortString());
		}
		Minecraft.getInstance().keyboardHandler.setClipboard(lines.toString());
		button.setMessage(text("copied"));
	}

	private void showPreview(Expedition route) {
		var map = SeedMap.get();
		var points = route.stops();
		var pending = points.stream().filter(s -> !map.isVisited(s)).toList();
		boolean replacing = map.farm.active() || !book().remaining().isEmpty();
		var start = Button.builder(text(replacing ? "replace" : "start"), b -> {
			if (map.farm.startExpedition(points)) Minecraft.getInstance().gui.setScreen(null);
			else {
				failed = true;
				edit();
			}
		}).build();
		start.active = route.missing().isEmpty() && !points.isEmpty() && points.size() == pending.size();
		list.addSmall(Button.builder(text("back"), b -> edit()).build(), start);
		for (String key : route.missing()) list.addHeader(text("missing", StructureStyles.group(key).displayName()));
		if (points.isEmpty() || !route.missing().isEmpty()) return;
		if (points.size() != pending.size()) {
			list.addBig(Button.builder(text("prune", points.size() - pending.size()), b -> update(pending, false)).build());
		}
		if (notice != null) list.addHeader(notice);
		list.addHeader(text("total", route.distance()));
		for (int i = 0; i < points.size(); i++) {
			int index = i;
			var s = points.get(i);
			var label = Component.literal((i + 1) + ". " + StructureStyles.displayName(s.displayId()));
			if (map.isVisited(s)) label.withColor(0x929292);
			else if (focus == i) label.withColor(0xFFCE68);
			var row = new IconButton(StructureStyles.itemIcon(s.displayId()), 310, label,
				text("leg", s.pos().getX(), s.pos().getZ(), route.legs().get(i)), b -> {
					double scroll = list.scrollAmount();
					focus = focus == index ? -1 : index;
					rebuildWidgets();
					list.setScrollAmount(scroll);
				});
			row.setTooltip(net.minecraft.client.gui.components.Tooltip.create(text("actions")));
			row.setTooltipDelay(java.time.Duration.ofMillis(900));
			list.addBig(row);
			if (focus == i) {
				list.addSmall(move(points, i, -1), move(points, i, 1));
				list.addSmall(Button.builder(text("drop"), b -> {
					var next = new ArrayList<>(points);
					next.remove(index);
					update(next, false);
				}).build(), Button.builder(Component.translatable("jm_seedmap.menu.copy"), b -> copy(List.of(s), b)).build());
			}
		}
		if (points.size() > 1) {
			list.addSmall(Button.builder(text("sort"), b -> {
				update(points, true);
				notice = preview.distance() < route.distance() ? text("savedDistance", route.distance() - preview.distance()) : text("best");
				rebuildWidgets();
			}).build(), Button.builder(text("reverse"), b -> update(points.reversed(), false)).build());
		}
		if (saving) {
			var field = new EditBox(Minecraft.getInstance().font, 0, 0, 150, 20, text("name"));
			field.setMaxLength(40);
			field.setValue(name);
			field.setHint(text("name"));
			field.setResponder(value -> name = value);
			list.addSmall(field, Button.builder(text("save"), b -> {
				duplicate = !book().save(name, points);
				if (!duplicate) {
					saving = false;
					notice = text("saved");
					name = "";
				}
				rebuildWidgets();
			}).build());
			if (duplicate) list.addHeader(text("duplicate"));
		} else {
			list.addSmall(Button.builder(text("saveAs"), b -> {
				saving = true;
				rebuildWidgets();
				list.setScrollAmount(list.maxScrollAmount());
			}).build(), Button.builder(text("copy"), b -> copy(points, b)).build());
		}
		list.addBig(Button.builder(text("code"), b -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(RouteCode.encode(points));
			b.setMessage(text("copied"));
		}).build());
		if (editingDraft) {
			list.addBig(Button.builder(text(clearing ? "clearConfirm" : "clear"), b -> {
				if (clearing) update(List.of(), false);
				else {
					clearing = true;
					rebuildWidgets();
					list.setScrollAmount(list.maxScrollAmount());
				}
			}).build());
		} else {
			var merged = new ArrayList<>(book().draft());
			for (var point : pending) {
				if (merged.stream().noneMatch(s -> s.key().equals(point.key()))) merged.add(point);
			}
			var add = Button.builder(text(merged.size() > 10 ? "full" : "merge"), b -> {
				editingDraft = true;
				update(merged, false);
			}).build();
			add.active = merged.size() <= 10 && merged.size() > book().draft().size();
			list.addBig(add);
		}
	}

	private Button move(List<FoundStructure> points, int index, int delta) {
		var button = Button.builder(text(delta < 0 ? "up" : "down"), b -> {
			var next = new ArrayList<>(points);
			java.util.Collections.swap(next, index, index + delta);
			double scroll = list.scrollAmount();
			update(next, false);
			focus = index + delta;
			rebuildWidgets();
			list.setScrollAmount(scroll);
		}).build();
		button.active = index + delta >= 0 && index + delta < points.size();
		return button;
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("jm_seedmap.trip." + key, args);
	}
}
