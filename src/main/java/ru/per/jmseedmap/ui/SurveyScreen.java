package ru.per.jmseedmap.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.BuildingSite;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.PlaceComparison;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import ru.per.jmseedmap.gen.GenContext;
import ru.per.jmseedmap.core.StructureStyles;
import ru.per.jmseedmap.core.Survey;
import ru.per.jmseedmap.core.Survey.Feature;
import ru.per.jmseedmap.core.Survey.Mode;
import ru.per.jmseedmap.core.Survey.Condition;
import ru.per.jmseedmap.core.Survey.Priority;

final class SurveyScreen extends SeedScreen {
	private final SeedMap map = SeedMap.get();
	private final Survey.@Nullable Area selection;
	private Mode mode = Mode.BASE;
	private String biome = "", type = "village";
	private final List<String> nearby = new ArrayList<>();
	private int range = 1536, radius = 320, avoid = 0, min = 3, threshold = 1;
	private Feature feature = Feature.SMITH;
	private boolean loading, failed;
	private volatile int request, progress;
	private boolean structureEnabled, advanced;
	private final java.util.Map<String, Condition> rules = new java.util.HashMap<>();
	private static final List<Integer> RADII = List.of(64, 100, 128, 256, 300, 320, 500, 512, 768, 1000, 1024);
	private static final Condition DEFAULT_RULE = new Condition(320, Priority.REQUIRED);

	private List<Condition> conditions() {
		if (mode != Mode.BASE) return List.of();
		var selected = new ArrayList<Condition>();
		if (structureEnabled) selected.add(rules.getOrDefault(type, DEFAULT_RULE));
		for (String id : nearby) selected.add(rules.getOrDefault(id, DEFAULT_RULE));
		return selected;
	}

	private void conditionRow(String id, String label) {
		var rule = rules.getOrDefault(id, DEFAULT_RULE);
		var distance = Button.builder(tr("within", label, rule.radius()), b -> {
			int next = (RADII.indexOf(rule.radius()) + 1) % RADII.size();
			rules.put(id, new Condition(RADII.get(next), rule.priority()));
			refreshRules();
		}).build();
		var priority = Button.builder(tr(key(rule.priority())), b -> {
			var values = Priority.values();
			rules.put(id, new Condition(rule.radius(), values[(rule.priority().ordinal() + 1) % values.length]));
			refreshRules();
		}).build();
		list.addSmall(distance, priority);
	}

	private void refreshRules() {
		double scroll = list.scrollAmount();
		rebuildWidgets();
		list.setScrollAmount(scroll);
	}
	private int side, tolerance = 4;
	private @Nullable Button status;
	private boolean profiling;
	private BuildingSite.@Nullable Profile forecast, observed;
	private double previousScroll;
	private boolean restoreScroll;
	private final java.util.Map<Survey.Hit, BuildingSite.Profile> verified = new java.util.HashMap<>();

	@Override
	public void tick() {
		super.tick();
		var level = Minecraft.getInstance().level;
		if (origin != null && (level == null || map.index.context(level.dimension()) != origin)) {
			reset();
			return;
		}
		if (loading && status != null && progress > 0) status.setMessage(tr(profiling ? "terrainProgress" : mode == Mode.BASE ? "siteProgress" : "progress", progress));
	}
	private Survey.@Nullable Result result;
	private @Nullable GenContext origin;
	private @Nullable Consumer<String> picker;
	private boolean multi, choosingType;
	private int expanded = -1;

	SurveyScreen(Screen parent, Survey.@Nullable Area selection) {
		super(parent, Minecraft.getInstance().options, tr("open"));
		this.selection = selection;
		if (Minecraft.getInstance().level != null && !Minecraft.getInstance().level.dimension().equals(Level.OVERWORLD))
			mode = Mode.CLUSTER;
	}

	private static Component tr(String id, Object... args) {
		return Component.translatable("jm_seedmap.survey." + id, args);
	}

	private static String key(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }
	private static String name(String biome) { return SearchScreen.biomeName(Identifier.parse(biome)); }

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
		if (restoreScroll) {
			list.setScrollAmount(previousScroll);
			restoreScroll = false;
		}
	}

	@Override
	public void removed() {
		request++;
		loading = false;
		super.removed();
	}

	@Override
	protected void addTitle() {
		layout.setHeaderHeight(30);
		var tabs = layout.addToHeader(net.minecraft.client.gui.layouts.LinearLayout.horizontal().spacing(4));
		var level = Minecraft.getInstance().level;
		for (Mode value : Mode.values()) {
			var button = Button.builder(tr(key(value)), b -> {
				mode = value;
				picker = null;
				reset();
			}).width(100).build();
			button.active = value != mode && (value != Mode.BASE || level != null && level.dimension().equals(Level.OVERWORLD));
			tabs.addChild(button);
		}
	}

	private void reset() {
		request++;
		choosingType = false;
		loading = failed = false;
		expanded = -1;
		result = null;
		origin = null;
		verified.clear();
		forecast = observed = null;
		profiling = false;
		rebuildWidgets();
	}

	private Button cycle(String label, int value, List<Integer> options, Consumer<Integer> set) {
		return Button.builder(tr(label, value), b -> {
			set.accept(options.get((options.indexOf(value) + 1) % options.size()));
			rebuildWidgets();
		}).build();
	}

	private void choose(boolean multiple) {
		multi = multiple;
		picker = id -> {
			if (multiple) {
				if (nearby.remove(id)) rules.remove(id);
				else if (nearby.size() < 3) nearby.add(id);
			} else {
				biome = id;
				nearby.remove(id);
				rules.remove(id);
				picker = null;
			}
			double scroll = list.scrollAmount();
			rebuildWidgets();
			if (multiple) list.setScrollAmount(scroll);
		};
		rebuildWidgets();
	}

	private void biomes(List<String> choices) {
		list.addBig(Button.builder(tr(multi ? "chosen" : "back", nearby.size()), b -> {
			picker = null;
			rebuildWidgets();
		}).build());
		if (!multi) list.addBig(Button.builder(tr("anyBiome"), b -> picker.accept("")).build());
		List<Button> items = new ArrayList<>();
		for (String id : choices) {
			if (multi && id.equals(biome)) continue;
			boolean checked = multi ? nearby.contains(id) : biome.equals(id);
			var label = Component.literal((checked ? "✔ " : "") + name(id));
			if (checked) label.withColor(0xB6F894);
			var button = Button.builder(label, b -> picker.accept(id)).build();
			button.active = !multi || checked || nearby.size() < 3;
			items.add(button);
		}
		for (int i = 0; i < items.size(); i += 2) list.addSmall(items.get(i), i+1 < items.size() ? items.get(i+1) : null);
	}

	@Override
	protected void addOptions() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || map.index.context(mc.level.dimension()) == null
				|| selection != null && !selection.dimension().equals(mc.level.dimension())) {
			list.addHeader(Component.translatable("jm_seedmap.search.no_seed"));
			return;
		}
		if (loading) {
			status = Button.builder(tr("scanning"), b -> {}).build();
			status.active = false;
			list.addBig(status);
			list.addBig(Button.builder(tr("cancel"), b -> cancelSearch()).build());
			return;
		}
		if (result != null) {
			if (forecast != null && observed != null) {
				showProfile(result.hits().get(expanded), forecast, observed);
				return;
			}
			results(result);
			return;
		}
		var groups = SearchScreen.groupsHere();
		if (groups.isEmpty()) return;
		if (groups.stream().noneMatch(g -> g.key().equals(type))) type = groups.getFirst().key();
		if (mode == Mode.BASE) {
			var choices = map.index.possibleBiomes(mc.level.dimension()).stream().map(Identifier::toString)
				.sorted(Comparator.comparing(SurveyScreen::name)).toList();
			if (choices.isEmpty()) return;
			if (!choices.contains(biome)) biome = "";
			nearby.retainAll(choices);
			if (picker != null) {
				biomes(choices);
				return;
			}
		}
		if (failed) list.addHeader(tr("failed"));
		List<Feature> features = java.util.Arrays.stream(Feature.values())
			.filter(f -> groups.stream().anyMatch(g -> g.key().equals(f.type))).toList();
		if (mode == Mode.INSIDE && features.isEmpty()) {
			list.addHeader(tr("unsupported"));
			return;
		}
		if (!features.isEmpty() && !features.contains(feature)) feature = features.getFirst();
		if (choosingType) {
			list.addBig(Button.builder(tr("back"), b -> reset()).build());
			if (mode == Mode.INSIDE) {
				for (var option : features) {
					var g = StructureStyles.group(option.type);
					list.addBig(new IconButton(StructureStyles.itemIcon(g.iconId()), 310, tr(key(option)),
						Component.literal(g.displayName()), b -> {
							feature = option;
							reset();
						}));
				}
			} else {
				if (mode == Mode.BASE) list.addBig(Button.builder(tr("noStructure"), b -> {
					rules.remove(type);
					structureEnabled = false;
					reset();
				}).build());
				for (var g : groups) {
					list.addBig(new IconButton(StructureStyles.itemIcon(g.iconId()), 310, Component.literal(g.displayName()),
						Component.literal((mode != Mode.BASE || structureEnabled) && type.equals(g.key()) ? "✔" : ""), b -> {
							type = g.key();
							if (mode == Mode.BASE) structureEnabled = true;
							reset();
						}));
				}
			}
			return;
		}
		var search = Button.builder(tr("search"), b -> run()).build();
		boolean blank = mode == Mode.BASE && biome.isEmpty() && nearby.isEmpty() && !structureEnabled && side == 0 && avoid == 0;
		search.active = !blank;
		if (selection == null) list.addSmall(cycle("range", range, List.of(512, 1024, 1536, 2048), n -> range = n), search);
		else {
			var area = Button.builder(selection.circle() > 0 ? tr("range", selection.circle())
				: tr("area", selection.x2()-selection.x1(), selection.z2()-selection.z1()), b -> {}).build();
			area.active = false;
			list.addSmall(area, search);
		}
		if (mode == Mode.INSIDE) {
			list.addSmall(Button.builder(tr(key(feature)), b -> {
				choosingType = true;
				rebuildWidgets();
			}).build(), cycle("min", threshold, List.of(1,2,3,4,5,8,10,15,20), n -> threshold = n));
			list.addHeader(Component.literal(StructureStyles.group(feature.type).displayName()));
			addLine(tr("limit"));
			return;
		}
		var group = StructureStyles.group(type);
		Button.OnPress chooseGroup = b -> {
			choosingType = true;
			rebuildWidgets();
		};
		var structure = mode == Mode.BASE && !structureEnabled ? Button.builder(tr("addStructure"), chooseGroup).build()
			: new IconButton(StructureStyles.itemIcon(group.iconId()), 150, Component.literal(group.displayName()), chooseGroup);
		var distance = cycle("radius", radius, List.of(128,256,320,512,768,1024), n -> radius = n);
		if (mode == Mode.CLUSTER) {
			list.addSmall(structure, distance);
			list.addSmall(cycle("min", min, List.of(2,3,4,5,6,8,10,15), n -> min = n), hideHeat());
			addLine(tr("densityHint"));
		} else {
			list.addSmall(Button.builder(biome.isEmpty() ? tr("anyBiome") : tr("home", name(biome)), b -> choose(false)).build(),
				Button.builder(tr("neighbors", nearby.size()), b -> choose(true)).build());
			list.addSmall(structure, Button.builder(tr(advanced ? "less" : "advanced"), b -> {
				advanced = !advanced;
				rebuildWidgets();
			}).build());
			if (structureEnabled) conditionRow(type, group.displayName());
			for (String id : nearby) conditionRow(id, name(id));
			if (!map.comparison.entries().isEmpty()) list.addBig(compareButton());
			if (blank && !advanced) addLine(tr("hint"));
			if (!advanced) {
				if (side > 0) addLine(tr("activeTerrain", side, side, tolerance));
				if (avoid > 0 && (!structureEnabled || !type.equals("pillager_outpost"))) addLine(tr("avoid", avoid));
				return;
			}
			if (!structureEnabled || !type.equals("pillager_outpost")) list.addBig(Button.builder(avoid == 0 ? tr("allow") : tr("avoid", avoid), b -> {
				var values = List.of(0,256,512,768,1000,1536);
				avoid = values.get((values.indexOf(avoid)+1)%values.size());
				rebuildWidgets();
			}).build());
			var size = Button.builder(side == 0 ? tr("anySite") : tr("side", side, side), b -> {
				var sizes = List.of(0, 32, 50, 64, 100, 128);
				side = sizes.get((sizes.indexOf(side) + 1) % sizes.size());
				rebuildWidgets();
			}).build();
			var slope = cycle("rise", tolerance, List.of(1, 2, 4, 6, 8, 12, 16), n -> tolerance = n);
			slope.active = side != 0;
			list.addSmall(size, slope);
			if (side > 0) addLine(tr("siteHint"));
			list.addBig(Button.builder(tr("clearHome"), b -> {
				biome = "";
				nearby.clear();
				structureEnabled = advanced = false;
				avoid = side = 0;
				rules.clear();
				radius = 320;
				tolerance = 4;
				reset();
			}).build());
		}
	}

	private Button hideHeat() {
		var button = Button.builder(tr("hide"), b -> {
			map.density = null;
			rebuildWidgets();
		}).build();
		button.active = map.density != null;
		return button;
	}

	private void cancelSearch() {
		request++;
		loading = profiling = false;
		rebuildWidgets();
		list.setScrollAmount(previousScroll);
	}

	private void inspectTerrain(Survey.Hit hit) {
		var mc = Minecraft.getInstance();
		var level = mc.level;
		var ctx = origin;
		var site = hit.site();
		if (site == null || level == null || ctx == null || map.index.context(level.dimension()) != ctx) {
			reset();
			return;
		}
		int token = ++request;
		previousScroll = list.scrollAmount();
		progress = 0;
		failed = false;
		loading = profiling = true;
		rebuildWidgets();
		map.index.terrain(site, hit.x(), hit.z(), ctx, () -> request != token,
			n -> { if (request == token) progress = n; }).whenComplete((data, error) -> mc.execute(() -> {
				if (request != token || mc.gui.screen() != this) return;
				loading = profiling = false;
				if (mc.level != level || ctx != map.index.context(level.dimension())) {
					reset();
					return;
				}
				failed = error != null;
				if (!failed) {
					forecast = data;
					// Only read chunks already present on the client, on its own thread.
					observed = site.profile(hit.x(), hit.z(), (x, z) -> {
						var chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
						if (chunk == null) return BuildingSite.MISSING;
						int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
						return y < level.getMinY() || !chunk.getFluidState(x, y, z).isEmpty() ? BuildingSite.UNSUITABLE : y;
					}, () -> false, n -> {});
					verified.put(hit, observed.exceeds(tolerance) || observed.known() == observed.total() ? observed : data);
					map.comparison.update(hit, verified.get(hit));
				}
				rebuildWidgets();
			}));
	}

	private void showProfile(Survey.Hit hit, BuildingSite.Profile predicted, BuildingSite.Profile loaded) {
		list.addBig(Button.builder(tr("returnSites"), b -> {
			forecast = observed = null;
			rebuildWidgets();
			list.setScrollAmount(previousScroll);
		}).build());
		addLine(tr("grid", side, side, hit.x(), hit.z(), BuildingSite.STEP));
		if (loaded.exceeds(tolerance)) addLine(tr("observedFail", tolerance));
		else if (loaded.fits(tolerance)) addLine(tr("observedFit", tolerance));
		else if (predicted.dry() < predicted.total()) addLine(tr("wet", predicted.total() - predicted.dry()));
		else addLine(tr(predicted.fits(tolerance) ? "fits" : "fails", tolerance));
		profileLines("forecast", predicted);
		if (loaded.known() == 0) addLine(tr("unloaded"));
		else profileLines("observed", loaded);
	}

	private void profileLines(String key, BuildingSite.Profile profile) {
		addLine(tr(key, profile.dry(), profile.known(), profile.total()));
		if (profile.dry() > 0) addLine(tr("elevation", profile.low(), profile.high(), profile.rise()));
	}

	private void run() { search(null); }

	private void search(Survey.@Nullable Plots plots) {
		var mc = Minecraft.getInstance();
		var level = mc.level;
		var world = map.world();
		if (level == null || mc.player == null) return;
		int x = mc.player.getBlockX(), z = mc.player.getBlockZ();
		var area = selection != null ? selection : new Survey.Area(level.dimension(), x-range, z-range, x+range, z+range, range);
		var spec = new Survey(area, mode, mode == Mode.BASE && !structureEnabled ? null : StructureStyles.group(mode == Mode.INSIDE ? feature.type : type), radius,
			mode == Mode.INSIDE ? threshold : min, biome, nearby, mode == Mode.BASE && (!structureEnabled || !type.equals("pillager_outpost")) ? avoid : 0, feature, side, tolerance, conditions());
		var ctx = map.index.context(level.dimension());
		if (ctx == null || plots != null && origin != ctx) {
			reset();
			return;
		}
		origin = ctx;
		previousScroll = list.scrollAmount();
		profiling = false;
		failed = false;
		int token = ++request;
		progress = 0;
		loading = true;
		rebuildWidgets();
		java.util.function.BooleanSupplier cancel = () -> request != token;
		java.util.function.IntConsumer update = count -> { if (request == token) progress = count; };
		var job = plots == null ? map.index.survey(spec, map.details, cancel, update)
			: map.index.morePlots(plots, ctx, cancel, update);
		job.whenComplete((data, error) -> mc.execute(() -> {
			if (request != token || mc.gui.screen() != this) return;
			loading = false;
			failed = error != null;
			if (level != mc.level || map.world() != world || ctx != map.index.context(level.dimension())) {
				reset();
				return;
			}
			if (!failed) {
				if (result != null && map.places == result) map.places = data;
				result = data;
			}
			rebuildWidgets();
		}));
	}

	private Button compareButton() {
		int count = map.comparison.entries().size();
		var button = Button.builder(tr("compare", count), b -> {
			previousScroll = list.scrollAmount();
			restoreScroll = true;
			Minecraft.getInstance().gui.setScreen(new ComparisonScreen(this));
		}).build();
		button.active = count > 0;
		return button;
	}

	private void pin(Survey.Hit hit) {
		var saved = map.comparison;
		if (saved.active(map.places)) map.places = null;
		int i = saved.indexOf(hit);
		if (i >= 0) saved.remove(i);
		else {
			var neighbors = new ArrayList<PlaceComparison.Neighbor>();
			if (structureEnabled) neighbors.add(new PlaceComparison.Neighbor(type, true));
			for (String id : nearby) neighbors.add(new PlaceComparison.Neighbor(id, false));
			saved.add(new PlaceComparison.Place(hit, neighbors, conditions(), verified.get(hit)));
		}
		refreshRules();
	}

	private void togglePlaces(Survey.Result data) {
		map.places = map.places == data ? null : data;
		if (map.places != null && Minecraft.getInstance().player != null)
			Minecraft.getInstance().player.sendOverlayMessage(tr("placesEnabled"));
		refreshRules();
	}

	private void results(Survey.Result data) {
		var mc = Minecraft.getInstance();
		var back = Button.builder(tr("back"), b -> reset()).build();
		if (mode == Mode.CLUSTER) {
			var heat = Button.builder(tr("show"), b -> {
				map.density = data;
				if (mc.player != null) mc.player.sendOverlayMessage(tr("enabled"));
				onClose();
			}).build();
			heat.active = !data.heat().isEmpty();
			list.addSmall(back, heat);
		} else if (mode == Mode.BASE && !data.hits().isEmpty() && map.hasWorldMap()) {
			list.addSmall(back, Button.builder(tr(map.places == data ? "hidePlaces" : "mapPlaces"), b -> togglePlaces(data)).build());
			if (data.limited()) list.addBig(Button.builder(tr("morePlots"), b -> search(data.plots())).build());
		} else if (data.limited() && data.plots() != null) {
			list.addSmall(back, Button.builder(tr("morePlots"), b -> search(data.plots())).build());
		} else list.addBig(back);
		if (failed) addLine(tr("failed"));
		var hits = data.hits();
		var selected = conditions();
		boolean ranked = selected.stream().anyMatch(r -> r.priority() == Priority.PREFERRED);
		addLine(tr(data.limited() ? (mode == Mode.BASE ? "siteLimit" : "limited") : "checked", data.checked(), hits.size()));
		if (data.plots() != null && data.checked() > 0) {
			var plots = data.plots();
			addLine(tr("rejected", plots.steep(), plots.unsuitable()));
		}
		if (hits.isEmpty()) addLine(tr(data.plots() == null ? "empty" : data.limited() ? "remaining"
			: data.checked() == 0 ? "noCandidates" : "noPlots"));
		for (int i = 0; i < hits.size(); i++) {
			var hit = hits.get(i);
			int index = i;
			var label = mode == Mode.BASE ? Component.literal((map.comparison.indexOf(hit) >= 0 ? "★ " : "") + (i + 1) + ". " + name(hit.biome()) + (ranked ? " · " + hit.value() + "%" : ""))
				: mode == Mode.CLUSTER ? Component.literal(hit.value() + " × " + StructureStyles.group(type).displayName())
				: tr(key(feature)).copy().append(" × " + hit.value());
			var check = verified.get(hit);
			String prefix = hit.site() == null ? "" : "Δ" + hit.site().rise() + " · ";
			if (check != null) prefix = check.fits(tolerance) ? "✔ Δ" + check.rise() + " · " : "✘ ";
			var detail = Component.literal(prefix + hit.x() + ", " + hit.z());
			if (check != null) detail.withColor(check.fits(tolerance) ? 0xB6F894 : 0xFF907A);
			var icon = mode == Mode.BASE && !structureEnabled ? Identifier.withDefaultNamespace("textures/item/compass_16.png")
				: StructureStyles.itemIcon(StructureStyles.group(mode == Mode.INSIDE ? feature.type : type).iconId());
			var row = new IconButton(icon,
				310, label, detail, b -> {
					double scroll = list.scrollAmount();
					expanded = expanded == index ? -1 : index;
					rebuildWidgets();
					list.setScrollAmount(scroll);
				});
			list.addBig(row);
			if (expanded != i) continue;
			if (mode == Mode.BASE) {
				boolean pinned = map.comparison.indexOf(hit) >= 0;
				boolean full = !pinned && map.comparison.entries().size() == PlaceComparison.LIMIT;
				var save = Button.builder(tr(pinned ? "unpin" : full ? "full" : "pin"), b -> pin(hit)).build();
				save.active = !full;
				list.addSmall(save, compareButton());
			}
			list.addSmall(Button.builder(tr("go"), b -> {
				if (hit.structure() != null) map.setTarget(hit.structure());
				else map.setTarget(data.area().dimension(), new net.minecraft.core.BlockPos(hit.x(), hit.site() == null ? 64 : hit.site().center() + 1, hit.z()),
					"survey", label.getString(), 0xFFCE68);
				mc.gui.setScreen(null);
			}).build(), Button.builder(Component.translatable("jm_seedmap.menu.copy"), b -> {
				mc.keyboardHandler.setClipboard(hit.x() + " " + hit.z());
				b.setMessage(Component.translatable("jm_seedmap.trip.copied"));
			}).build());
			if (mode == Mode.BASE) list.addBig(NetherScreen.to(this, hit.x(), hit.z()));
			if (hit.site() != null) {
				var site = hit.site();
				list.addBig(Button.builder(tr("inspectTerrain"), b -> inspectTerrain(hit)).build());
				if (check != null && !check.fits(tolerance)) addLine(tr("rejectedDetail"));
				else addLine(tr("height", site.side(), site.side(), check == null ? site.low() : check.low(),
					check == null ? site.high() : check.high(), check == null ? site.rise() : check.rise()));
			}
			if (mode == Mode.CLUSTER) {
				var members = data.members(hit, radius);
				var draft = map.world().routes(data.area().dimension());
				var merged = new ArrayList<>(draft.draft());
				for (var s : members) {
					if (merged.size() == 10) break;
					if (!map.isVisited(s) && !draft.contains(s)) merged.add(s);
				}
				int added = merged.size() - draft.draft().size();
				var add = Button.builder(added == 0 ? tr("nothing") : tr("draft", added), b -> {
					draft.draft(merged);
					b.setMessage(tr("added"));
					b.active = false;
				}).build();
				add.active = added > 0;
				list.addBig(add);
				for (var member : members.stream().limit(10).toList()) {
					list.addBig(new IconButton(StructureStyles.itemIcon(member.displayId()), 310,
						Component.literal(StructureStyles.displayName(member.displayId())),
						Component.literal(member.pos().getX() + ", " + member.pos().getZ()),
						b -> mc.gui.setScreen(new StructureInfoScreen(this, member))));
				}
			}
			if (hit.structure() != null) list.addBig(Button.builder(Component.translatable("jm_seedmap.menu.details"),
				b -> mc.gui.setScreen(new StructureInfoScreen(this, hit.structure()))).build());
			for (int k = 0; k < hit.distances().size(); k++) {
				int distance = hit.distances().get(k);
				String point = structureEnabled && k == 0 ? StructureStyles.group(type).displayName() : name(nearby.get(structureEnabled ? k - 1 : k));
				var condition = selected.get(k);
				String message = condition.priority() == Priority.EXCLUDED ? "absent" : distance < 0 ? "miss" : "near";
				addLine(tr(message, point, distance < 0 ? condition.radius() : distance));
			}
		}
	}
}
