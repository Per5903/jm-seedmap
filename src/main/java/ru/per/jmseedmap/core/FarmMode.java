package ru.per.jmseedmap.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.gen.FoundStructure;

/**
 * Farming route: pins on the {@code count} nearest unvisited structures of one type, ordered by total travel distance.
 * Reaching a structure marks it visited, and the pins move on to the next nearest ones of the same type, so the
 * player can go from village to village (or portal to portal) without searching again.
 */
public final class FarmMode {
	/** Pins kept on the route: the target and the next two, so the player sees where the route goes on. */
	public static final int DEFAULT_PINS = 3;
	/** How far the search goes, in 512-block tiles. */
	private static final int MAX_TILES = 40;

	private final SeedMap seedMap;
	private StructureStyles.@Nullable Group group;
	private @Nullable ResourceKey<Level> dimension;
	private int count = 1;
	/** Only entries created by this session are temporary. */
	private final List<WorldData.Pin> temporary = new java.util.ArrayList<>();
	private long request;
	private WorldData.@Nullable Pin routeTarget;
	private final Set<String> pinned = new java.util.LinkedHashSet<>();
	private final Set<String> skipped = new HashSet<>();
	private boolean searching;
	private int visitedCount, earlierSkips;
	private List<FoundStructure> expedition = List.of();

	public boolean isExpedition() {
		return !expedition.isEmpty();
	}

	public boolean startExpedition(List<FoundStructure> stops) {
		return begin(stops, 0, 0);
	}

	public boolean resume() {
		var mc = Minecraft.getInstance();
		var world = seedMap.world();
		if (world == null || mc.level == null || active()) return false;
		var book = world.routes(mc.level.dimension());
		var stops = book.remaining();
		var pending = stops.stream().filter(s -> !seedMap.isVisited(s)).toList();
		if (pending.isEmpty()) {
			book.checkpoint(List.of(), 0, 0);
			return false;
		}
		return begin(pending, book.visited() + stops.size() - pending.size(), book.skipped());
	}

	public void pause() {
		if (isExpedition()) {
			stop(false);
			message(Component.translatable("jm_seedmap.trip.paused"));
		}
	}

	public long distanceLeft(double x, double z) {
		double total = 0;
		for (var s : expedition) {
			total += Math.sqrt(s.distanceSqr(x, z));
			x = s.pos().getX() + 0.5;
			z = s.pos().getZ() + 0.5;
		}
		return Math.round(total);
	}

	private boolean begin(List<FoundStructure> stops, int visited, int passed) {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || seedMap.world() == null || stops.isEmpty() || stops.size() > 10) return false;
		var dim = mc.level.dimension();
		if (stops.stream().anyMatch(s -> !s.dimension().equals(dim) || seedMap.isVisited(s))
				|| stops.stream().map(FoundStructure::key).distinct().count() != stops.size()) return false;
		stop(false);
		dimension = dim;
		expedition = List.copyOf(stops);
		count = stops.size() + visited + passed;
		visitedCount = visited;
		earlierSkips = passed;
		skipped.clear();
		seedMap.world().routes(dim).hidePreview();
		apply(expedition);
		return true;
	}

	private void advance(WorldData world) {
		var remaining = expedition.stream().filter(s -> !world.isVisited(s.key()) && !skipped.contains(s.key())).toList();
		visitedCount = count - remaining.size() - skipped.size() - earlierSkips;
		if (remaining.isEmpty()) {
			message(Component.translatable("jm_seedmap.trip.done", visitedCount, count, skipped.size() + earlierSkips));
			world.routes(dimension).checkpoint(List.of(), 0, 0);
			stop(false);
		} else {
			expedition = remaining;
			apply(remaining);
		}
	}

	FarmMode(SeedMap seedMap) {
		this.seedMap = seedMap;
	}

	public boolean activeIn(ResourceKey<Level> level) {
		return active() && level.equals(dimension);
	}

	public boolean active() {
		return group != null || isExpedition();
	}

	public StructureStyles.@Nullable Group group() {
		return group;
	}

	public int count() {
		return count;
	}

	public int visitedCount() {
		return visitedCount;
	}

	/** The structures the route currently has pins on (target included), as pins of this world. */
	public List<WorldData.Pin> pins() {
		WorldData world = seedMap.world();
		if (world == null || !active()) {
			return List.of();
		}
		List<WorldData.Pin> out = new java.util.ArrayList<>();
		for (String key : pinned) {
			var pin = world.pin(key);
			if (pin != null) out.add(pin);
		}
		return out;
	}

	public boolean isSearching() {
		return searching;
	}

	public void start(StructureStyles.Group group, int count) {
		stop(false);
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return;
		}
		this.group = group;
		this.count = Math.clamp(count, 1, 10);
		this.dimension = mc.level.dimension();
		this.visitedCount = 0;
		skipped.clear();
		message(Component.translatable("jm_seedmap.farm.started", group.displayName()).withStyle(ChatFormatting.AQUA));
		refresh();
	}

	public void stop(boolean announce) {
		if (!active()) {
			return;
		}
		WorldData world = seedMap.world();
		if (world != null) {
			if (announce && isExpedition()) world.routes(dimension).checkpoint(List.of(), 0, 0);
			release(world);
		} else {
			pinned.clear();
			temporary.clear();
			routeTarget = null;
		}
		request++;
		searching = false;
		if (announce && isExpedition()) {
			message(Component.translatable("jm_seedmap.trip.stopped", visitedCount, count));
		} else if (announce) {
			message(Component.translatable("jm_seedmap.farm.stopped", group.displayName(), visitedCount));
		}
		expedition = List.of();
		group = null;
		dimension = null;
	}

	/** Every few ticks: a farmed structure was reached (or marked visited) -> move on. */
	void tick(Minecraft mc) {
		if (!active() || searching || mc.level == null || !mc.level.dimension().equals(dimension)) {
			return;
		}
		WorldData world = seedMap.world();
		if (world == null) {
			return;
		}
		if (isExpedition()) {
			if (world.target() != null && world.target() != routeTarget) {
				pause();
			} else if (world.target() == null || pinned.stream().anyMatch(world::isVisited)) {
				advance(world);
			}
			return;
		}
		boolean moved = world.target() == null;
		for (String key : pinned) {
			if (world.isVisited(key)) {
				moved = true;
				visitedCount++;
			}
		}
		if (moved) {
			refresh();
		}
	}

	public void skip() {
		if (active() && !searching && routeTarget != null) {
			if (isExpedition()) {
				var world = seedMap.world();
				if (world == null) return;
				if (!world.isVisited(routeTarget.key())) skipped.add(routeTarget.key());
				advance(world);
			} else {
				skipped.add(routeTarget.key());
				refresh();
			}
		}
	}

	private void refresh() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		StructureStyles.Group farmed = group;
		if (player == null || farmed == null || dimension == null) {
			return;
		}
		long token = ++request;
		searching = true;
		var world = seedMap.world();
		var excluded = new HashSet<>(skipped);
		if (world != null) excluded.addAll(world.visitedKeys());
		seedMap.index.nearestN(dimension, player.getX(), player.getZ(), farmed::contains, s -> !excluded.contains(s.key()), count, MAX_TILES)
			.whenComplete((found, error) -> mc.execute(() -> {
				if (token != request) return;
				searching = false;
				if (group != farmed || world != seedMap.world()) {
					return;
				}
				if (world != null && found != null && found.stream().anyMatch(s -> world.isVisited(s.key()))) {
					refresh();
					return;
				}
				apply(found == null ? List.of() : found);
			}));
	}

	/** Only remove the exact entries we created. Renamed or replaced pins stay personal. */
	private void release(WorldData world) {
		for (WorldData.Pin pin : temporary) {
			if (world.pin(pin.key()) == pin) world.removeExact(pin);
		}
		if (world.target() == routeTarget && routeTarget != null) world.clearTarget();
		world.temporaryPins(List.of());
		temporary.clear();
		routeTarget = null;
		pinned.clear();
		seedMap.pinsChanged();
	}

	private void apply(List<FoundStructure> found) {
		WorldData world = seedMap.world();
		LocalPlayer player = Minecraft.getInstance().player;
		if (world == null || player == null || !active()) {
			return;
		}
		release(world);
		if (found.isEmpty()) {
			message(Component.translatable("jm_seedmap.farm.none", group.displayName(), MAX_TILES * 512).withStyle(ChatFormatting.YELLOW));
			stop(true);
			return;
		}
		if (!isExpedition()) found = RouteOrder.shortest(found, player.getX(), player.getZ(), s -> s.pos().getX() + 0.5, s -> s.pos().getZ() + 0.5);
		for (FoundStructure s : found) {
			if (world.pin(s.key()) == null) {
				seedMap.setPinned(s, true);
				var created = world.pin(s.key());
				if (created != null) temporary.add(created);
			}
			pinned.add(s.key());
		}
		FoundStructure next = found.get(0);
		seedMap.setRouteTarget(next);
		routeTarget = world.target();
		var sessionPins = new java.util.ArrayList<>(temporary);
		if (routeTarget != null) sessionPins.add(routeTarget);
		world.temporaryPins(sessionPins);
		if (isExpedition()) world.routes(dimension).checkpoint(expedition, visitedCount, earlierSkips + skipped.size());
		double dx = next.pos().getX() + 0.5 - player.getX();
		double dz = next.pos().getZ() + 0.5 - player.getZ();
		player.sendOverlayMessage(Component.translatable("jm_seedmap.farm.next", StructureStyles.displayName(next.displayId()),
			Math.round(Math.sqrt(dx * dx + dz * dz)), Component.translatable("jm_seedmap.dir." + SeedMap.direction(dx, dz)))
			.withStyle(ChatFormatting.AQUA));
	}

	private static void message(Component text) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.sendSystemMessage(Component.literal("[SeedMap] ").append(text));
		}
	}
}
