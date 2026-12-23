package ru.per.jmseedmap.ui;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.core.SearchPreset;
import ru.per.jmseedmap.core.StructureStyles;

final class SearchLibrary extends SeedScreen {
	private final SearchScreen parent;
	private final Predicate<SearchPreset> available;
	private final SeedMapConfig cfg = SeedMapConfig.get();
	private boolean history;

	SearchLibrary(SearchScreen parent, Predicate<SearchPreset> available) {
		super(parent, Minecraft.getInstance().options, Component.translatable("jm_seedmap.library"));
		this.parent = parent;
		this.available = available;
		history = cfg.savedQueries.stream().noneMatch(available) && cfg.recentQueries.stream().anyMatch(available);
	}

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
	}

	@Override
	protected void addOptions() {
		list.addSmall(tab(false), tab(true));
		List<SearchPreset> source = history ? cfg.recentQueries : cfg.savedQueries;
		List<SearchPreset> items = source.stream().filter(available).toList();
		if (items.isEmpty()) list.addHeader(Component.translatable("jm_seedmap.no_queries"));
		for (SearchPreset q : items) {
			var label = Component.literal(StructureStyles.group(q.main()).displayName());
			if (!q.neighbor().isEmpty()) label.append(q.exclude() ? " − " : " + ").append(StructureStyles.group(q.neighbor()).displayName());
			if (q.minimum() > 1) label.append(" ×" + q.minimum());
			if (!q.biome().isEmpty()) label.append(" · ").append(SearchScreen.biomeName(Identifier.parse(q.biome())));
			if (q.smith()) label.append(" · ").append(Component.translatable("jm_seedmap.smith"));
			if (q.unvisited()) label.append(" · ").append(Component.translatable("jm_seedmap.unvisited"));
			var info = Component.translatable("jm_seedmap.preset_info", q.range(), q.gap());
			list.addBig(Button.builder(label, b -> {
				parent.restore(q);
				onClose();
			}).tooltip(Tooltip.create(label.copy().append("\n").append(info))).build());
			list.addSmall(Button.builder(info, b -> {
				parent.restore(q);
				onClose();
			}).build(), Button.builder(Component.translatable("jm_seedmap.remove_query"), b -> {
				source.remove(q);
				SeedMapConfig.save();
				rebuildWidgets();
			}).build());
		}
		if (history && !items.isEmpty()) {
			list.addBig(Button.builder(Component.translatable("jm_seedmap.clear_history"), b -> {
				source.removeAll(items);
				SeedMapConfig.save();
				rebuildWidgets();
			}).build());
		}
	}

	private Button tab(boolean recent) {
		Button b = Button.builder(Component.translatable(recent ? "jm_seedmap.recent" : "jm_seedmap.fav"), btn -> {
			history = recent;
			rebuildWidgets();
		}).build();
		b.active = history != recent;
		return b;
	}
}
