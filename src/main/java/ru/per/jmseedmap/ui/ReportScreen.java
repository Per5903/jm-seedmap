package ru.per.jmseedmap.ui;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.BiomeLayer;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.SeedReport;
import ru.per.jmseedmap.core.StructureStyles;
import ru.per.jmseedmap.core.Survey;

final class ReportScreen extends SeedScreen {
	private static final List<Integer> RADII = List.of(512, 1024, 1536, 2048);
	private final SeedMap map = SeedMap.get();
	private int radius = 1024;
	private boolean spawn = true, loading, failed, biomes;
	private volatile int request;
	private @Nullable SeedReport report;

	ReportScreen(Screen parent) {
		super(parent, Minecraft.getInstance().options, tr("title"));
	}

	private static Component tr(String key, Object... args) {
		return Component.translatable("jm_seedmap.report." + key, args);
	}

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
	}

	@Override
	public void removed() {
		request++;
		loading = false;
		super.removed();
	}

	@Override
	protected void addOptions() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || !mc.level.dimension().equals(Level.OVERWORLD)
				|| map.index.context(Level.OVERWORLD) == null) {
			list.addHeader(Component.translatable("jm_seedmap.search.no_seed"));
			return;
		}
		if (report != null) {
			show(report);
			return;
		}
		if (loading) {
			list.addHeader(Component.translatable("jm_seedmap.survey.scanning"));
			list.addBig(Button.builder(Component.translatable("jm_seedmap.survey.cancel"), b -> {
				request++;
				loading = false;
				rebuildWidgets();
			}).build());
			return;
		}
		var respawn = mc.level.getRespawnData();
		boolean available = respawn.dimension().equals(Level.OVERWORLD);
		if (!available) spawn = false;
		var origin = spawn ? respawn.pos() : mc.player.blockPosition();
		var atSpawn = Button.builder(tr("spawn"), b -> {
			spawn = true;
			rebuildWidgets();
		}).build();
		var atPlayer = Button.builder(tr("player"), b -> {
			spawn = false;
			rebuildWidgets();
		}).build();
		atSpawn.active = available && !spawn;
		atPlayer.active = spawn;
		list.addSmall(atSpawn, atPlayer);
		addLine(tr("origin", origin.getX(), origin.getZ()));
		list.addSmall(Button.builder(tr("radius", radius), b -> {
			radius = RADII.get((RADII.indexOf(radius) + 1) % RADII.size());
			rebuildWidgets();
		}).build(), Button.builder(tr("start"), b -> scan(origin.getX(), origin.getZ())).build());
		if (failed) list.addHeader(Component.translatable("jm_seedmap.survey.failed"));
	}

	private void scan(int x, int z) {
		var mc = Minecraft.getInstance();
		var level = mc.level;
		var world = map.world();
		int token = ++request;
		loading = true;
		rebuildWidgets();
		map.index.report(x, z, radius, () -> request != token).whenComplete((data, error) -> mc.execute(() -> {
			if (token != request || mc.gui.screen() != this) return;
			loading = false;
			failed = error != null || level != mc.level || world != map.world();
			report = failed ? null : data;
			rebuildWidgets();
		}));
	}

	private void show(SeedReport data) {
		var mc = Minecraft.getInstance();
		list.addSmall(Button.builder(tr("again"), b -> {
			report = null;
			rebuildWidgets();
		}).build(), Button.builder(tr("survey"), b -> {
			int x = data.x(), z = data.z(), r = data.radius();
			var area = new Survey.Area(Level.OVERWORLD, x - r, z - r, x + r, z + r, r);
			mc.gui.setScreen(new SurveyScreen(this, area));
		}).build());
		addLine(tr("summary", data.x(), data.z(), data.radius()));
		var types = Button.builder(tr("structures", data.total()), b -> {
			biomes = false;
			rebuildWidgets();
		}).build();
		var cover = Button.builder(tr("biomes", data.biomes()), b -> {
			biomes = true;
			rebuildWidgets();
		}).build();
		types.active = biomes;
		cover.active = !biomes;
		list.addSmall(types, cover);
		if (biomes) {
			addLine(tr("distribution"));
			for (var part : data.cover()) {
				var id = part.biome();
				var label = Component.literal("■ ").withColor(BiomeLayer.color(id))
					.append(Component.literal(SearchScreen.biomeName(id) + " · ≈" + part.percent() + "%").withColor(0xFFFFFF));
				var row = Button.builder(label, b -> {}).build();
				row.active = false;
				list.addBig(row);
			}
		} else {
			addLine(tr("nearest"));
			for (var entry : data.landmarks()) {
				var group = entry.group();
				var label = Component.literal(group.displayName() + " × " + entry.count());
				list.addBig(new IconButton(StructureStyles.itemIcon(group.iconId()), 310, label,
					tr("distance", entry.distance()), b -> mc.gui.setScreen(new StructureInfoScreen(this, entry.nearest()))));
			}
		}
	}
}
