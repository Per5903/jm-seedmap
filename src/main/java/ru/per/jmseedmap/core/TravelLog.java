package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.SeedMapConfig;

/** Only client-observed crossings and item frames are recorded. */
public final class TravelLog {
	public record Gate(boolean nether, int x, int y, int z) {
		public ResourceKey<Level> dimension() { return nether ? Level.NETHER : Level.OVERWORLD; }
		public String coords() { return x + " " + y + " " + z; }
		double distance(double px, double pz) { return Math.hypot(x + 0.5 - px, z + 0.5 - pz); }
		boolean same(Gate other) {
			return nether == other.nether && Math.abs(y - other.y) <= 3 && distance(other.x + 0.5, other.z + 0.5) <= 3;
		}
	}
	public record Crossing(Gate from, Gate to) {}
	public record Shortcut(Gate entry, Gate exit, long distance, long saved) {}
	private final List<Crossing> links = new ArrayList<>();
	private final Map<String, Boolean> wings = new HashMap<>();
	private transient Gate last;
	private transient int age;
	private transient boolean changed;
	private transient String emptyFrame;

	public List<Crossing> links() { return List.copyOf(links); }
	public @Nullable Boolean wings(String key) { return wings.get(key); }
	java.util.Set<String> emptyShips() {
		var keys = new java.util.HashSet<String>();
		wings.forEach((key, present) -> { if (Boolean.FALSE.equals(present)) keys.add(key); });
		return keys;
	}

	public int checked() { return wings.size(); }
	public long available() { return wings.values().stream().filter(Boolean::booleanValue).count(); }

	public void forget(Crossing link) {
		changed |= links.remove(link);
	}

	public void record(Gate a, Gate b) {
		if (a.nether == b.nether || links.stream().anyMatch(c -> c.from.same(a) && c.to.same(b))) return;
		links.removeIf(c -> c.from.same(a));
		links.add(new Crossing(a, b));
		changed = true;
	}

	public @Nullable Shortcut shortcut(double x, double z, double tx, double tz) {
		double direct = Math.hypot(tx - x, tz - z), best = direct;
		Shortcut result = null;
		for (var a : links) {
			if (a.from.nether) continue;
			double first = a.from.distance(x, z);
			if (first >= best) continue;
			for (var b : links) {
				if (!b.from.nether || a.to.same(b.from)) continue;
				double length = first + b.from.distance(a.to.x + 0.5, a.to.z + 0.5) + b.to.distance(tx, tz);
				if (length + 1 < best) {
					best = length;
					result = new Shortcut(a.from, b.from, Math.round(length), Math.round(direct - length));
				}
			}
		}
		return result;
	}

	public @Nullable Gate next(ResourceKey<Level> dim, double x, double z, WorldData.Pin target) {
		if (dim.equals(Level.OVERWORLD) && target.dimensionKey().equals(dim)) {
			var route = shortcut(x, z, target.x() + 0.5, target.z() + 0.5);
			return route == null ? null : route.entry;
		}
		if (dim.equals(target.dimensionKey())) return null;
		Gate first = null;
		double best = Double.POSITIVE_INFINITY;
		for (var link : links) {
			if (!link.from.dimension().equals(dim) || !link.to.dimension().equals(target.dimensionKey())) continue;
			double length = link.from.distance(x, z) + link.to.distance(target.x() + 0.5, target.z() + 0.5);
			if (length < best) {
				best = length;
				first = link.from;
			}
		}
		return first;
	}

	boolean tick(SeedMap map, Minecraft mc, int ticks) {
		var level = mc.level;
		var player = mc.player;
		if (level == null || player == null) return false;
		var dim = level.dimension();
		if (SeedMapConfig.get().recordPortals && (dim.equals(Level.OVERWORLD) || dim.equals(Level.NETHER))) {
			if (++age > 120) last = null;
			boolean arriving = last != null && !last.dimension().equals(dim);
			var feet = player.blockPosition();
			int radius = arriving ? 2 : 0;
			for (var pos : BlockPos.betweenClosed(feet.offset(-radius, -1, -radius), feet.offset(radius, 1, radius))) {
				if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(Blocks.NETHER_PORTAL)) continue;
				var gate = new Gate(dim.equals(Level.NETHER), pos.getX(), pos.getY(), pos.getZ());
				if (arriving) {
					record(last, gate);
					if (changed) player.sendOverlayMessage(Component.translatable("jm_seedmap.travel.linked"));
				}
				last = gate;
				age = 0;
				break;
			}
		} else last = null;
		if (dim.equals(Level.END) && ticks % 10 == 0 && SeedMapConfig.get().enabled) {
			double x = player.getX(), z = player.getZ();
			String candidate = null;
			for (var city : map.index.queryAll(dim, x - 320, z - 320, x + 320, z + 320)) {
				if (!"ship".equals(city.variant())) continue;
				var details = map.details.get(city);
				if (details == null || details.frame() == null) continue;
				var pos = details.frame();
				if (!level.hasChunkAt(pos) || !pos.closerToCenterThan(player.position(), 48)) continue;
				for (var frame : level.getEntitiesOfClass(ItemFrame.class, new AABB(pos).inflate(1))) {
					if (!frame.getPos().equals(pos)) continue;
					boolean present = frame.getItem().is(Items.ELYTRA);
					if (!present) {
						candidate = city.key();
						if (!candidate.equals(emptyFrame)) continue;
					}
					if (!Boolean.valueOf(present).equals(wings.put(city.key(), present))) changed = true;
				}
			}
			emptyFrame = candidate;
		}
		boolean result = changed;
		changed = false;
		return result;
	}
}
