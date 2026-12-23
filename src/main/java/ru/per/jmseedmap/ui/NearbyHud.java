package ru.per.jmseedmap.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.StructureStyles;
import ru.per.jmseedmap.core.WorldData;
import ru.per.jmseedmap.gen.FoundStructure;

/**
 * The nearest structures on screen without opening a map: type badge, name, distance and an arrow that turns with
 * the player. Only types that are shown on the map are listed; the navigation target is always on top.
 */
public final class NearbyHud implements HudElement {
	private static final int ICON = 16;
	private static final int ROW = 18;

	private record Entry(Identifier icon, String name, double x, double z, boolean dimmed, boolean target) {
	}

	private List<Entry> entries = List.of();
	/** Farm mode: a title line above the rows ("Farm: villages · visited 3"), otherwise empty. */
	private Component header = Component.empty();
	/** Shown instead of the list when it is empty, so it is clear the HUD is on (and why there is nothing). */
	private Component emptyReason = Component.empty();

	/** Every few ticks: which structures to list. */
	public void update(SeedMap seedMap, Minecraft mc) {
		SeedMapConfig config = SeedMapConfig.get();
		LocalPlayer player = mc.player;
		header = Component.empty();
		if (player != null && seedMap.navigation() != null && seedMap.navigation().key().startsWith("travel|")) {
			var gate = seedMap.navigation();
			boolean planned = gate.key().startsWith("travel|plan|");
			if (planned && config.compass && !config.hudEnabled) {
				entries = List.of();
				return;
			}
			header = Component.translatable("jm_seedmap.travel.via");
			entries = List.of(new Entry(StructureStyles.itemIcon(gate.structure()), planned ? gate.x() + " " + gate.z() : gate.name(), gate.x()+0.5, gate.z()+0.5, false, true));
			return;
		}
		if (player != null && mc.level != null && seedMap.farm.activeIn(mc.level.dimension())) {
			updateFarm(seedMap, player);
			return;
		}
		if (!config.hudEnabled || player == null || mc.level == null) {
			entries = List.of();
			emptyReason = Component.empty();
			return;
		}
		ResourceKey<Level> dim = mc.level.dimension();
		double r = config.hudRadius;
		double px = player.getX();
		double pz = player.getZ();
		List<Entry> out = new ArrayList<>();
		WorldData.Pin target = seedMap.navigation();
		if (target != null && target.dimensionKey().equals(dim)) {
			String id = target.structure().startsWith("biome:") ? "minecraft:biome" : target.structure();
			out.add(new Entry(StructureStyles.itemIcon(id), target.name(), target.x() + 0.5, target.z() + 0.5, false, true));
		}
		if (config.enabled) {
			seedMap.index.requestView("hud", dim, px - r, pz - r, px + r, pz + r);
			List<FoundStructure> found = new ArrayList<>();
			for (FoundStructure s : seedMap.index.query(dim, px - r, pz - r, px + r, pz + r)) {
				if ((target == null || !target.key().equals(s.key())) && !seedMap.isHidden(s) && s.distanceSqr(px, pz) <= r * r) {
					found.add(s);
				}
			}
			found.sort(Comparator.comparingDouble(s -> s.distanceSqr(px, pz)));
			for (FoundStructure s : found.subList(0, Math.min(found.size(), config.hudCount))) {
				boolean dimmed = seedMap.isDimmed(s);
				out.add(new Entry(StructureStyles.itemIcon(s.displayId(), dimmed), StructureStyles.displayName(s.displayId()),
					s.pos().getX() + 0.5, s.pos().getZ() + 0.5, dimmed, false));
			}
		}
		entries = out;
		if (out.isEmpty()) {
			var status = seedMap.index.status(dim);
			String key = !config.enabled ? "jm_seedmap.hud.empty_off"
				: status == ru.per.jmseedmap.gen.GenContextProvider.Status.NO_SEED ? "jm_seedmap.hud.empty_no_seed"
				: status == ru.per.jmseedmap.gen.GenContextProvider.Status.LOADING || seedMap.index.pendingTiles() > 0 ? "jm_seedmap.hud.empty_loading"
				: "jm_seedmap.hud.empty";
			emptyReason = Component.translatable(key, config.hudRadius);
		}
	}

	/** Farm mode: the target and next pins in route order, under a title with the progress. */
	private void updateFarm(SeedMap seedMap, LocalPlayer player) {
		var farm = seedMap.farm;
		header = farm.isExpedition() ? Component.translatable("jm_seedmap.trip.progress", farm.visitedCount(), farm.count(), farm.distanceLeft(player.getX(), player.getZ()))
			: Component.translatable("jm_seedmap.hud.farm", farm.group() == null ? "" : farm.group().displayName(), farm.visitedCount());
		List<Entry> out = new ArrayList<>();
		WorldData.Pin target = seedMap.navigation();
		if (target != null && target.dimensionKey().equals(player.level().dimension())) {
			out.add(new Entry(StructureStyles.itemIcon(target.structure()), target.name(), target.x() + 0.5, target.z() + 0.5, false, true));
		}
		List<WorldData.Pin> pins = new ArrayList<>(farm.pins());
		for (WorldData.Pin pin : pins) {
			if (farm.isExpedition() && out.size() >= 3) break;
			if (target != null && pin.key().equals(target.key())) {
				continue;
			}
			out.add(new Entry(StructureStyles.itemIcon(pin.structure()), pin.name(), pin.x() + 0.5, pin.z() + 0.5, false, false));
		}
		entries = out;
		emptyReason = Component.translatable(farm.isSearching() ? "jm_seedmap.hud.farm_searching" : "jm_seedmap.hud.empty_loading");
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.debugEntries.isOverlayVisible()) TargetCompass.draw(graphics, mc);
		List<Entry> list = entries;
		LocalPlayer player = mc.player;
		// Only the real F3 screen hides the list: debug lines pinned to the screen (26.x) must not.
		boolean farm = !header.getString().isEmpty();
		if ((!SeedMapConfig.get().hudEnabled && !farm) || player == null || mc.gui.screen() instanceof SeedScreen || mc.debugEntries.isOverlayVisible()) {
			return;
		}
		SeedMapConfig cfg = SeedMapConfig.get();
		if (mc.gui.screen() instanceof HudPositionScreen || mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen) return;
		if (cfg.hudTargetOnly) {
			if (list.isEmpty() || !list.getFirst().target()) return;
			list = list.subList(0, 1);
		}
		Font font = mc.font;
		if (list.isEmpty()) {
			Component text = farm ? header.copy().append(" · ").append(emptyReason) : Component.literal("SeedMap: ").append(emptyReason);
			int w = Math.min(graphics.guiWidth()-4, font.width(text) + 6);
			int x = HudPositionScreen.x(cfg, graphics.guiWidth(), w);
			int y = HudPositionScreen.y(cfg, graphics.guiHeight(), 12);
			graphics.fill(x, y, x + w, y + 12, background(cfg));
			FitText.draw(graphics, text, x + 3, y - 4, w - 6, 0xFFAAAAAA, false);
			return;
		}
		float partial = delta.getGameTimeDeltaPartialTick(true);
		double px = net.minecraft.util.Mth.lerp(partial, player.xo, player.getX());
		double pz = net.minecraft.util.Mth.lerp(partial, player.zo, player.getZ());
		float yaw = player.getViewYRot(partial);

		List<String> names = new ArrayList<>();
		List<String> distances = new ArrayList<>();
		int nameWidth = 0;
		int distWidth = 0;
		for (Entry e : list) {
			String raw = e.target() && e.name().startsWith("→ ") ? e.name().substring(2) : e.name();
			String name = font.plainSubstrByWidth(raw, 110);
			if (name.length() < raw.length()) {
				name = font.plainSubstrByWidth(raw, 103) + "…";
			}
			double dx = e.x() - px;
			double dz = e.z() - pz;
			String dist = Component.translatable("jm_seedmap.hud.distance", Math.round(Math.sqrt(dx * dx + dz * dz))).getString();
			names.add(name);
			distances.add(dist);
			nameWidth = Math.max(nameWidth, font.width(name));
			distWidth = Math.max(distWidth, font.width(dist));
		}
		Component title = farm ? header : Component.translatable("jm_seedmap.hud.nearby", SeedMapConfig.get().hudRadius);
		boolean compact = SeedScreen.compact();
		int titleHeight = (compact && !farm) || cfg.hudTargetOnly ? 0 : 16;
		int width = Math.max(5 + ICON + 4 + nameWidth + 9 + distWidth + 5 + 9 + 5, titleHeight == 0 ? 0 : font.width(title) + 12);
		int sw = graphics.guiWidth();
		int sh = graphics.guiHeight();
		float scale = Math.min(cfg.hudScale / 100f, (sw - 4f) / width);
		int rows = Math.min(list.size(), Math.max(1, ((int) ((sh - 44) / scale) - titleHeight - 4) / ROW));
		int height = rows * ROW + 4 + titleHeight;
		int x = HudPositionScreen.x(cfg, sw, Math.round(width * scale));
		int y = HudPositionScreen.y(cfg, sh, Math.round(height * scale));
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale);
		x = y = 0;
		graphics.fill(x, y, width, height, background(cfg));
		if (titleHeight > 0) {
			graphics.fill(x, y, x + width, y + titleHeight, background(cfg) | 0x333333);
			graphics.text(font, title, x + 5, y + 4, 0xFFFFFFFF);
		}
		int size = ICON;
		for (int i = 0; i < rows; i++) {
			Entry e = list.get(i);
			int rowY = y + titleHeight + 2 + i * ROW;
			graphics.blit(RenderPipelines.GUI_TEXTURED, e.icon(), x + 5, rowY + 1, 0, 0, ICON, ICON, size, size, size, size);
			int color = e.target() ? 0xFFFFCC55 : e.dimmed() ? 0xFFAAAAAA : 0xFFFFFFFF;
			int textY = rowY + 5;
			graphics.text(font, names.get(i), x + 5 + ICON + 4, textY, color);
			String dist = distances.get(i);
			int arrowX = x + width - 14;
			graphics.text(font, dist, arrowX - 5 - font.width(dist), textY, e.target() ? 0xFFFFCC55 : 0xFFEEEEEE);
			// Bearing of the structure relative to where the player looks: 0 = straight ahead, clockwise.
			double bearing = Math.toDegrees(Math.atan2(e.x() - px, -(e.z() - pz)));
			double relative = Math.toRadians(bearing - (yaw + 180.0));
			graphics.pose().pushMatrix();
			graphics.pose().translate(arrowX + 4.5f, textY + 4f);
			graphics.pose().rotate((float) relative);
			graphics.text(font, "↑", -font.width("↑") / 2, -4, e.target() ? 0xFFFFCC55 : 0xFFFFFFFF);
			graphics.pose().popMatrix();
		}
		graphics.pose().popMatrix();
	}

	private static int background(SeedMapConfig cfg) {
		return (cfg.hudOpacity * 255 / 100) << 24;
	}
}
