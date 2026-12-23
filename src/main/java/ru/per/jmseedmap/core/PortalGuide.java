package ru.per.jmseedmap.core;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.NetherRoute.Point;

/** Temporary directions, independent of the farm's own target and persistent pins. */
public final class PortalGuide {
	private @Nullable NetherRoute route;
	private TravelLog.@Nullable Shortcut known;
	private WorldData.@Nullable Pin original, waypoint;
	private boolean crossed;
	private @Nullable TunnelNetwork network;
	private @Nullable Point turn;

	public @Nullable TunnelNetwork network() { return network; }

	public void follow(NetherRoute plan, TunnelNetwork layout, WorldData.@Nullable Pin target) {
		follow(plan, layout, target, false);
	}

	public void follow(NetherRoute plan, TunnelNetwork layout, WorldData.@Nullable Pin target, boolean returning) {
		begin(plan, null, target);
		network = layout;
		Point corner = layout.turn(returning ? plan.entrance() : plan.exit());
		if (!corner.equals(plan.exit()) && !corner.equals(plan.entrance())) turn = corner;
	}
	private int revision;

	public int revision() { return revision; }

	private void setWaypoint(WorldData.@Nullable Pin next) {
		if (waypoint != next) revision++;
		waypoint = next;
	}

	public boolean active() { return route != null; }
	public WorldData.@Nullable Pin waypoint() { return waypoint; }
	public @Nullable NetherRoute route() { return route; }

	public void begin(NetherRoute plan, TravelLog.@Nullable Shortcut shortcut, WorldData.@Nullable Pin target) {
		network = null;
		turn = null;
		route = plan;
		known = shortcut;
		original = target;
		setWaypoint(null);
		crossed = false;
	}

	public void stop() {
		network = null;
		turn = null;
		route = null;
		known = null;
		original = null;
		setWaypoint(null);
	}

	public void update(boolean nether, Point here, WorldData.@Nullable Pin target) {
		if (route == null) return;
		if (original != target) {
			stop();
			return;
		}
		if (nether) crossed = true;
		boolean last = route.atGoalStage(nether, crossed);
		if (!last && !nether && route.startsInNether() && !route.start().projectsInside()) {
			stop();
			return;
		}
		Point next = route.waypoint(nether, crossed);
		int y = last ? route.endY() : !nether && !route.startsInNether() ? route.startY() : 64;
		if (!last && known != null) {
			var gate = nether ? known.exit() : known.entry();
			next = new Point(gate.x(), gate.z());
			y = gate.y();
		}
		if (nether && turn != null && (here.distance(turn) <= 1 || here.distance(next) <= (last ? 4 : 1))) turn = null;
		boolean turning = nether && turn != null;
		if (turning) {
			next = turn;
			y = 64;
			last = false;
		}
		if (last && here.distance(next) <= 4) {
			stop();
			return;
		}
		String stage = last ? "final" : nether ? "exit" : "enter";
		if (!last && known == null) stage = nether ? "buildExit" : "buildEntry";
		if (turning) stage = "turn";
		String key = "travel|plan|" + stage;
		if (waypoint != null && waypoint.key().equals(key)) return;
		setWaypoint(new WorldData.Pin(key, (nether ? Level.NETHER : Level.OVERWORLD).identifier().toString(),
			next.x(), y, next.z(), last ? "minecraft:compass" : "minecraft:ruined_portal",
			Component.translatable("jm_seedmap.tunnel." + stage, next.x(), next.z()).getString(), 0xCE91FF, true));
	}
}
