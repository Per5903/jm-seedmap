package ru.per.jmseedmap.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.FarmMode;
import ru.per.jmseedmap.core.Combination;
import ru.per.jmseedmap.core.SearchPreset;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.StructureDetails;
import ru.per.jmseedmap.core.StructureStyles;
import ru.per.jmseedmap.gen.FoundStructure;

/**
 * Search for structure types and biomes of the current dimension (picking one sets a target waypoint on the
 * nearest one), and the list of all structures nearby.
 */
public final class SearchScreen extends SeedScreen {
	public enum Tab { STRUCTURES, BIOMES, NEARBY, COMBO, WORLD }

	private static final List<Integer> RADII = SearchPreset.RADII;
	private static final int MAX_ROWS = 80;

	private static String query = "";
	private static Tab tab = Tab.STRUCTURES;
	/** Nearby tab: group key, or "" for every type that is shown on the map. */
	private static String nearbyGroup = "";
	private static int nearbyRadius = 1000;
	/** Structures tab: 0 = set the nearest one as target, n > 0 = farm mode with n pins. */
	private static int farmCount = 0;

	private @Nullable EditBox searchBox;
	private @Nullable List<FoundStructure> nearby;
	private boolean nearbyLoading;
	private volatile int nearbyRequest;
	private int detailsVersion = -1;

	public SearchScreen(@Nullable Screen parent) {
		super(parent, Minecraft.getInstance().options, Component.translatable("jm_seedmap.search.title"));
	}

	private net.minecraft.core.BlockPos center;
	private boolean skipVisited;

	static SearchScreen nearbyAt(Screen parent, int x, int z) {
		var screen = nearby(parent);
		screen.center = new net.minecraft.core.BlockPos(x, 64, z);
		return screen;
	}

	public static SearchScreen nearby(@Nullable Screen parent) {
		tab = Tab.NEARBY;
		return new SearchScreen(parent);
	}

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
		if (searchBox != null) {
			setInitialFocus(searchBox);
			searchBox.moveCursorToEnd(false);
		}
		if (tab == Tab.NEARBY && nearby == null && !nearbyLoading) {
			loadNearby();
		}
	}

	@Override
	protected void addTitle() {
		layout.setHeaderHeight(compact() ? 30 : 48);
		var header = layout.addToHeader(net.minecraft.client.gui.layouts.LinearLayout.vertical().spacing(6));
		header.defaultCellSetting().alignHorizontallyCenter();
		if (!compact()) header.addChild(new net.minecraft.client.gui.components.StringWidget(title, font));
		var tabs = header.addChild(net.minecraft.client.gui.layouts.LinearLayout.horizontal().spacing(4));
		for (Tab t : Tab.values()) {
			Button button = Button.builder(Component.translatable("jm_seedmap.search.tab_" + t.name().toLowerCase(Locale.ROOT)), b -> {
				comboLoading = false;
				tab = t;
				nearbyRequest++;
				nearbyLoading = false;
				nearby = null;
				rebuildWidgets();
			}).width(switch (t) {
				case STRUCTURES, COMBO -> 69;
				case BIOMES, NEARBY, WORLD -> 52;
			}).build();
			button.active = tab != t;
			tabs.addChild(button);
		}
	}

	@Override
	protected void addOptions() {
		searchBox = null;
		if (tab == Tab.WORLD) {
			addWorldTools();
			return;
		}
		if (tab == Tab.COMBO) {
			addCombo();
			return;
		}
		if (tab == Tab.NEARBY) {
			addNearby();
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean biomesTab = tab == Tab.BIOMES;
		searchBox = new EditBox(mc.font, 0, 0, 310, 20, Component.translatable("jm_seedmap.search.hint"));
		if (query.isEmpty()) {
			searchBox.setSuggestion("  " + I18n.get(biomesTab ? "jm_seedmap.search.hint_biomes" : "jm_seedmap.search.hint"));
		}
		searchBox.setValue(query);
		searchBox.setResponder(text -> {
			if (!text.equals(query)) {
				query = text;
				rebuildWidgets();
			}
		});
		list.addBig(searchBox);
		String q = query.trim().toLowerCase(Locale.ROOT);
		SeedMap seedMap = SeedMap.get();
		if (!biomesTab) {
			addFarmControls(seedMap);
		} else {
			addHighlightControls();
		}

		List<Button> structures = new ArrayList<>();
		for (StructureStyles.Group group : biomesTab ? List.<StructureStyles.Group>of() : groupsHere()) {
			String name = group.displayName();
			if (matches(q, name, group.key())) {
				structures.add(new IconButton(StructureStyles.itemIcon(group.iconId()), 150, Component.literal(name), b -> {
					mc.gui.setScreen(null);
					if (farmCount > 0) {
						seedMap.farm.start(group, farmCount);
					} else {
						seedMap.findNearest(group::contains, name);
					}
				}));
			}
		}
		if (!structures.isEmpty()) {
			list.addHeader(Component.translatable("jm_seedmap.search.structures"));
			addPairs(structures);
		}

		List<Button> biomes = new ArrayList<>();
		if (mc.level != null && biomesTab) {
			List<Identifier> ids = new ArrayList<>(seedMap.index.possibleBiomes(mc.level.dimension()));
			ids.sort(Comparator.comparing(SearchScreen::biomeName));
			List<Identifier> shown = new ArrayList<>();
			for (Identifier id : ids) {
				if (matches(q, biomeName(id), id.toString())) {
					shown.add(id);
				}
			}
			if (ids.isEmpty()) {
				list.addHeader(Component.translatable("jm_seedmap.search.no_seed"));
			} else if (!shown.isEmpty()) {
				list.addHeader(Component.translatable("jm_seedmap.search.biomes"));
			}
			// One biome per row: find the nearest one / highlight it on the map.
			for (Identifier id : shown) {
				String name = biomeName(id);
				Button find = Button.builder(Component.literal("■ ").withColor(ru.per.jmseedmap.core.BiomeLayer.color(id))
					.append(Component.literal(name).withStyle(ChatFormatting.WHITE)), b -> {
					mc.gui.setScreen(null);
					seedMap.findNearestBiome(id, name);
				}).tooltip(Tooltip.create(Component.translatable("jm_seedmap.search.find_biome"))).build();
				boolean lit = ru.per.jmseedmap.core.BiomeLayer.highlighted().contains(id);
				Button highlight = Button.builder(Component.translatable(lit ? "jm_seedmap.search.highlight_on" : "jm_seedmap.search.highlight_off"), b -> {
					ru.per.jmseedmap.core.BiomeLayer.setHighlighted(id, !lit);
					if (!lit && !ru.per.jmseedmap.SeedMapConfig.get().showBiomes) {
						// Highlighting needs the biome layer.
						ru.per.jmseedmap.SeedMapConfig.get().showBiomes = true;
						ru.per.jmseedmap.SeedMapConfig.save();
					}
					double scroll = list.scrollAmount();
					rebuildWidgets();
					list.setScrollAmount(scroll);
				}).build();
				list.addSmall(find, highlight);
				biomes.add(find);
			}
		}
		if (structures.isEmpty() && biomes.isEmpty() && !q.isEmpty()) {
			list.addHeader(Component.translatable("jm_seedmap.search.nothing"));
		}
	}

	private Button tool(String key, java.util.function.Supplier<Screen> open) {
		return Button.builder(Component.translatable("jm_seedmap." + key),
			b -> Minecraft.getInstance().gui.setScreen(open.get())).build();
	}

	private void addWorldTools() {
		var level = Minecraft.getInstance().level;
		var report = tool("report.title", () -> new ReportScreen(this));
		report.active = level != null && level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD);
		list.addSmall(report, tool("survey.open", () -> new SurveyScreen(this, null)));
		list.addSmall(tool("travel.loot", () -> new JournalScreen(this, JournalScreen.Page.LOOT)),
			tool("travel.groups", () -> new JournalScreen(this, JournalScreen.Page.GROUPS)));
		list.addSmall(tool("trip", () -> new ExpeditionScreen(this)),
			tool("travel.travel", () -> new JournalScreen(this)));
		list.addSmall(tool("pins.title", () -> new PinsScreen(this)),
			tool("travel.stats", () -> new JournalScreen(this, JournalScreen.Page.STATS)));
		list.addSmall(tool("tunnel.title", () -> new NetherScreen(this)), tool("report.settings", () -> new SeedMapConfigScreen(this)));
	}

	private void addFarmControls(SeedMap seedMap) {
		var farm = seedMap.farm;
		list.addSmall(modeButton(0, "nearest"), modeButton(FarmMode.DEFAULT_PINS, "farm"));
		if (farm.active()) {
			var target = seedMap.world() == null ? null : seedMap.world().target();
			if (target != null && (target.dimensionKey() == net.minecraft.world.level.Level.OVERWORLD || target.dimensionKey() == net.minecraft.world.level.Level.NETHER))
				list.addBig(NetherScreen.to(this, target.x(), target.y(), target.z(), target.dimensionKey() == net.minecraft.world.level.Level.NETHER));
			Button skip = Button.builder(Component.translatable("jm_seedmap.skip"), b -> {
				farm.skip();
				onClose();
			}).build();
			skip.active = !farm.isSearching();
			var stop = farm.isExpedition() ? Component.translatable("jm_seedmap.trip.stop")
				: Component.translatable("jm_seedmap.farm.stop", farm.group().displayName(), farm.visitedCount());
			list.addSmall(skip, Button.builder(stop, b -> {
				farm.stop(true);
				rebuildWidgets();
			}).build());
		}
	}

	private Button modeButton(int count, String key) {
		Component name = Component.translatable("jm_seedmap.search.mode_" + key);
		if (farmCount == count) {
			name = Component.literal("✔ ").withStyle(ChatFormatting.GREEN).append(name);
		}
		return Button.builder(name, b -> {
			farmCount = count;
			rebuildWidgets();
		}).tooltip(Tooltip.create(Component.translatable("jm_seedmap.farm.mode.tip"))).build();
	}

	private void addHighlightControls() {
		var config = ru.per.jmseedmap.SeedMapConfig.get();
		int lit = ru.per.jmseedmap.core.BiomeLayer.highlighted().size();
		Button clear = Button.builder(Component.translatable("jm_seedmap.search.highlight_clear", lit), b -> {
			ru.per.jmseedmap.core.BiomeLayer.clearHighlight();
			rebuildWidgets();
		}).build();
		clear.active = lit > 0;
		list.addSmall(
			CycleButton.onOffBuilder(config.showBiomes).create(Component.translatable("jm_seedmap.opt.biomes"), (b, v) -> {
				config.showBiomes = v;
				ru.per.jmseedmap.SeedMapConfig.save();
			}),
			clear);
	}

	private String main = "village", neighbor = "ruined_portal", biome = "";
	private int minimum = 1;
	private int gap = 256, range = 2000;
	private boolean smith, comboLoading, comboFailed, exclude, unvisited, expanded;

	private SearchPreset preset(String dimension) {
		return new SearchPreset(dimension, main, neighbor, biome, smith && main.equals("village"),
			range, gap, exclude && !neighbor.isEmpty(), unvisited, minimum);
	}

	void restore(SearchPreset q) {
		main = q.main();
		neighbor = q.neighbor();
		biome = q.biome();
		smith = q.smith();
		gap = q.gap();
		range = q.range();
		exclude = q.exclude();
		unvisited = q.unvisited();
		minimum = q.minimum();
		expanded = exclude || unvisited || minimum > 1;
		comboFailed = false;
		matches = null;
	}

	private List<Combination.Match> matches;

	private void resetCombo() {
		nearbyRequest++;
		comboLoading = comboFailed = false;
		matches = null;
		rebuildWidgets();
	}

	private void addCombo() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		var index = SeedMap.get().index;
		List<String> types = groupsHere().stream().map(StructureStyles.Group::key).toList();
		if (types.isEmpty() || index.context(mc.level.dimension()) == null) {
			list.addHeader(Component.translatable("jm_seedmap.search.no_seed"));
			return;
		}
		if (!types.contains(main)) main = types.getFirst();
		if (!types.contains(neighbor)) { neighbor = ""; exclude = false; }
		List<String> choices = new ArrayList<>(types);
		choices.addFirst("");
		List<String> biomes = new ArrayList<>();
		biomes.add("");
		index.possibleBiomes(mc.level.dimension()).stream().sorted(Comparator.comparing(SearchScreen::biomeName))
			.map(Identifier::toString).forEach(biomes::add);
		if (!biomes.contains(biome)) biome = "";
		list.addSmall(
			CycleButton.<String>builder(SearchScreen::groupLabel, main).withValues(types)
				.create(Component.translatable("jm_seedmap.primary"), (b, v) -> { main = v; resetCombo(); }),
			CycleButton.<String>builder(v -> v.isEmpty() ? Component.literal("—") : groupLabel(v), neighbor).withValues(choices)
				.create(Component.translatable("jm_seedmap.secondary"), (b, v) -> { neighbor = v; if (v.isEmpty()) exclude = false; resetCombo(); }));
		var smithButton = CycleButton.onOffBuilder(smith && main.equals("village"))
			.create(Component.translatable("jm_seedmap.smith"), (b, v) -> { smith = v; resetCombo(); });
		smithButton.active = main.equals("village");
		list.addSmall(CycleButton.<String>builder(v -> Component.literal(v.isEmpty() ? "—" : biomeName(Identifier.parse(v))), biome)
			.withValues(biomes).create(Component.translatable("jm_seedmap.biome"), (b, v) -> { biome = v; resetCombo(); }), smithButton);
		list.addSmall(
			CycleButton.<Integer>builder(v -> Component.literal(v.toString()), range).withValues(RADII)
				.create(Component.translatable("jm_seedmap.nearby.radius"), (b, v) -> { range = v; resetCombo(); }),
			CycleButton.<Integer>builder(v -> Component.literal(v.toString()), gap).withValues(SearchPreset.GAPS)
				.create(Component.translatable("jm_seedmap.gap"), (b, v) -> { gap = v; resetCombo(); }));
		String dimension = mc.level.dimension().identifier().toString();
		var current = preset(dimension);
		var cfg = SeedMapConfig.get();
		boolean saved = cfg.savedQueries.contains(current);
		list.addSmall(Button.builder(Component.translatable(saved ? "jm_seedmap.unsave" : "jm_seedmap.save_query"), b -> {
			if (saved) cfg.savedQueries.remove(current);
			else cfg.savedQueries.addFirst(current);
			SeedMapConfig.save();
			rebuildWidgets();
		}).build(), Button.builder(Component.translatable("jm_seedmap.library"), b ->
			mc.gui.setScreen(new SearchLibrary(this, q -> dimension.equals(q.dimension()) && types.contains(q.main())
				&& choices.contains(q.neighbor()) && biomes.contains(q.biome())))).build());
		if (expanded) {
			var amount = CycleButton.<Integer>builder(v -> Component.literal(v.toString()), minimum)
				.withValues(List.of(1,2,3,4,5))
				.withTooltip(v -> Tooltip.create(Component.translatable("jm_seedmap.action.clusterHint")))
				.create(Component.translatable("jm_seedmap.action.cluster"), (b, v) -> { minimum = v; resetCombo(); });
			amount.active = !neighbor.isEmpty() && !exclude;
			list.addBig(amount);
			var without = CycleButton.onOffBuilder(current.exclude()).create(Component.translatable("jm_seedmap.exclude"),
				(b, v) -> { exclude = v; resetCombo(); });
			without.active = !neighbor.isEmpty();
			list.addSmall(without, CycleButton.onOffBuilder(unvisited).create(Component.translatable("jm_seedmap.unvisited"),
				(b, v) -> { unvisited = v; resetCombo(); }));
		}
		Button find = Button.builder(Component.translatable(comboLoading ? "jm_seedmap.nearby.loading" : "jm_seedmap.combine"),
			b -> findCombo()).build();
		find.active = !comboLoading;
		var more = Component.translatable(expanded ? "jm_seedmap.less_filters" : "jm_seedmap.more_filters");
		if (!expanded && (current.exclude() || unvisited || current.minimum() > 1)) more.append(" ✔");
		list.addSmall(Button.builder(more, b -> {
			expanded = !expanded;
			rebuildWidgets();
		}).build(), find);
		if (comboFailed) list.addHeader(Component.translatable("jm_seedmap.details.error"));
		if (matches == null) return;
		if (matches.isEmpty()) list.addHeader(Component.translatable("jm_seedmap.search.nothing"));
		else if (!neighbor.isEmpty() && !current.exclude()) list.addHeader(Component.translatable("jm_seedmap.pair_hint"));
		for (var pair : matches.stream().limit(MAX_ROWS).toList()) {
			if (pair.count() > 1) addLine(Component.translatable("jm_seedmap.action.found", pair.count(), gap));
			var first = pair.first();
			var second = pair.second();
			long fromPlayer = mc.player == null ? 0 : Math.round(Math.sqrt(first.distanceSqr(mc.player.getX(), mc.player.getZ())));
			Button a = structureButton(first, second == null ? 310 : 150,
				Component.translatable("jm_seedmap.hud.distance", fromPlayer));
			if (second == null) list.addBig(a);
			else {
				long d = Math.round(Math.hypot(first.pos().getX() - second.pos().getX(), first.pos().getZ() - second.pos().getZ()));
				list.addSmall(a, structureButton(second, 150, Component.translatable("jm_seedmap.hud.distance", d)));
			}
		}
	}

	private Button structureButton(FoundStructure s, int width, Component distance) {
		Button b = new IconButton(StructureStyles.itemIcon(s.displayId()), width, rowLabel(s), distance,
			btn -> Minecraft.getInstance().gui.setScreen(new StructureInfoScreen(this, s)));
		b.setTooltip(Tooltip.create(rowLabel(s).copy().append("\n").append(s.pos().toShortString())
			.append("\n").append(distance(s, Minecraft.getInstance().player))));
		return b;
	}

	private void findCombo() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		var level = mc.level;
		var query = preset(level.dimension().identifier().toString());
		SeedMapConfig.get().remember(query);
		var spec = new Combination(StructureStyles.group(main), neighbor.isEmpty() ? null : StructureStyles.group(neighbor),
			biome.isEmpty() ? null : Identifier.parse(biome), query.smith(), range, gap, query.exclude(), query.minimum(),
			query.unvisited() && SeedMap.get().world() != null ? SeedMap.get().world().visitedKeys() : java.util.Set.of());
		int token = ++nearbyRequest;
		comboLoading = true;
		comboFailed = false;
		matches = null;
		rebuildWidgets();
		SeedMap.get().index.combinations(level.dimension(), mc.player.getX(), mc.player.getZ(), spec, level, () -> token != nearbyRequest)
			.whenComplete((result, error) -> mc.execute(() -> {
				if (token != nearbyRequest || mc.level != level) return;
				comboLoading = false;
				comboFailed = error != null;
				matches = result == null || !query.unvisited() ? result : result.stream()
					.filter(pair -> !SeedMap.get().isVisited(pair.first())).toList();
				if (mc.gui.screen() == this) rebuildWidgets();
			}));
	}

	@Override
	public void removed() {
		nearbyRequest++;
		nearbyLoading = comboLoading = false;
		super.removed();
	}

	// ---- nearby ----

	private void addNearby() {
		var origin = Button.builder(center == null ? Component.translatable("jm_seedmap.tunnel.here")
			: Component.literal("X " + center.getX() + "  Z " + center.getZ()), b -> {
				center = null;
				loadNearby();
			}).tooltip(Tooltip.create(Component.translatable("jm_seedmap.action.origin"))).build();
		origin.active = center != null;
		list.addSmall(origin, new ToggleIconButton(null, 150, Component.translatable("jm_seedmap.unvisited"),
			() -> skipVisited, b -> { skipVisited = !skipVisited; loadNearby(); }));
		List<String> groups = new ArrayList<>();
		groups.add("");
		groupsHere().forEach(g -> groups.add(g.key()));
		if (!groups.contains(nearbyGroup)) {
			nearbyGroup = "";
		}
		list.addSmall(
			CycleButton.<String>builder(SearchScreen::groupLabel, nearbyGroup)
				.withValues(groups)
				.withTooltip(v -> Tooltip.create(Component.translatable("jm_seedmap.nearby.type.tip")))
				.create(Component.translatable("jm_seedmap.nearby.type"), (b, v) -> {
					nearbyGroup = v;
					loadNearby();
				}),
			CycleButton.<Integer>builder(v -> Component.literal(v + ""), nearbyRadius)
				.withValues(RADII)
				.create(Component.translatable("jm_seedmap.nearby.radius"), (b, v) -> {
					nearbyRadius = v;
					loadNearby();
				}));
		if (nearby == null) {
			list.addHeader(Component.translatable("jm_seedmap.nearby.loading").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (nearby.isEmpty()) {
			list.addHeader(Component.translatable("jm_seedmap.nearby.empty", nearbyRadius));
			return;
		}
		list.addHeader(Component.translatable(nearby.size() > MAX_ROWS ? "jm_seedmap.nearby.count_more" : "jm_seedmap.nearby.count",
			Math.min(nearby.size(), MAX_ROWS), nearby.size()));
		LocalPlayer player = Minecraft.getInstance().player;
		SeedMap seedMap = SeedMap.get();
		for (FoundStructure s : nearby.subList(0, Math.min(nearby.size(), MAX_ROWS))) {
			IconButton row = new IconButton(StructureStyles.itemIcon(s.displayId(), seedMap.isDimmed(s)), 310, rowLabel(s), center == null ? distance(s, player) : relative(s, center.getX()+0.5, center.getZ()+0.5),
				b -> Minecraft.getInstance().gui.setScreen(new StructureInfoScreen(this, s)));
			StructureDetails.Details details = seedMap.details.get(s);
			if (details != null && !details.lines().isEmpty()) {
				MutableComponent tip = Component.empty();
				for (int i = 0; i < details.lines().size(); i++) {
					tip.append(i == 0 ? Component.empty() : Component.literal("\n")).append(details.lines().get(i));
				}
				row.setTooltip(Tooltip.create(tip));
			}
			list.addBig(row);
		}
	}

	private static Component groupLabel(String key) {
		if (key.isEmpty()) {
			return Component.translatable("jm_seedmap.nearby.type_shown");
		}
		StructureStyles.Group group = StructureStyles.group(key);
		return Component.literal(group == null ? key : group.displayName());
	}

	private static Component distance(FoundStructure s, @Nullable LocalPlayer player) {
		if (player == null) return Component.empty();
		return relative(s, player.getX(), player.getZ());
	}

	private static Component relative(FoundStructure s, double x, double z) {
		double dx = s.pos().getX() + 0.5 - x;
		double dz = s.pos().getZ() + 0.5 - z;
		return Component.translatable("jm_seedmap.pins.distance", Math.round(Math.hypot(dx, dz)),
			Component.translatable("jm_seedmap.dir." + SeedMap.direction(dx, dz)));
	}

	private static Component rowLabel(FoundStructure s) {
		MutableComponent text = Component.literal(StructureStyles.displayName(s.displayId()));
		if (SeedMap.get().isVisited(s)) {
			text.append(Component.literal(" ✔").withStyle(ChatFormatting.GREEN));
		}
		return text;
	}

	private void loadNearby() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return;
		}
		nearby = null;
		nearbyLoading = true;
		int request = ++nearbyRequest;
		SeedMap seedMap = SeedMap.get();
		var level = mc.level;
		double x = center == null ? player.getX() : center.getX()+0.5;
		double z = center == null ? player.getZ() : center.getZ()+0.5;
		seedMap.index.nearby(level.dimension(), x, z, nearbyRadius, nearbyGroup, () -> nearbyRequest != request)
			.whenComplete((result, error) -> mc.execute(() -> {
				if (request != nearbyRequest || mc.level != level) return;
				nearbyLoading = false;
				List<FoundStructure> shown = new ArrayList<>();
				if (result != null) {
					for (FoundStructure s : result) {
						if (!seedMap.isHidden(s) && (!skipVisited || !seedMap.isVisited(s))) {
							shown.add(s);
						}
					}
				}
				nearby = shown;
				// Details for the tooltips, nearest first.
				shown.stream().limit(MAX_ROWS).forEach(seedMap.details::request);
				if (mc.gui.screen() == this) {
					rebuildWidgets();
				}
			}));
		rebuildWidgets();
	}

	@Override
	public void tick() {
		super.tick();
		// Refresh tooltips as details come in (at most once a second).
		int version = SeedMap.get().details.version();
		if (tab == Tab.NEARBY && nearby != null && version != detailsVersion && Minecraft.getInstance().level != null
			&& Minecraft.getInstance().level.getGameTime() % 20 == 0) {
			detailsVersion = version;
			double scroll = list.scrollAmount();
			rebuildWidgets();
			list.setScrollAmount(scroll);
		}
	}

	// ---- helpers ----

	/** Structure types this dimension can have (including data pack ones); all known types while the seed is unknown. */
	static List<StructureStyles.Group> groupsHere() {
		Minecraft mc = Minecraft.getInstance();
		java.util.Set<String> ids = mc.level == null ? java.util.Set.of() : SeedMap.get().index.possibleStructures(mc.level.dimension());
		return ids.isEmpty() ? StructureStyles.groups() : StructureStyles.groupsFor(ids);
	}

	private void addPairs(List<Button> buttons) {
		for (int i = 0; i < buttons.size(); i += 2) {
			list.addSmall(buttons.get(i), i + 1 < buttons.size() ? buttons.get(i + 1) : null);
		}
	}

	private static boolean matches(String query, String name, String id) {
		return query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query) || id.toLowerCase(Locale.ROOT).contains(query);
	}

	public static String biomeNameOf(Identifier id) {
		return biomeName(id);
	}

	static String biomeName(Identifier id) {
		String key = "biome." + id.getNamespace() + "." + id.getPath();
		return Language.getInstance().has(key) ? I18n.get(key) : id.toString();
	}
}
