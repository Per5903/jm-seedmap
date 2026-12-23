package ru.per.jmseedmap.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.NetherRoute;
import ru.per.jmseedmap.core.NetherRoute.Point;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.TravelLog;
import ru.per.jmseedmap.core.WorldData;

final class NetherScreen extends SeedScreen {
	private final SeedMap map = SeedMap.get();
	private final WorldData world = map.world();
	private String start = "", end = "";
	private boolean inNether, destinationNether, invalid;
	private boolean autoMark = true;
	private @Nullable NetherRoute plan;
	private TravelLog.@Nullable Shortcut known;

	NetherScreen(Screen parent) {
		super(parent, Minecraft.getInstance().options, tr("title"));
		fromPlayer();
		var current = map.portalGuide.route();
		if (current != null) {
			destinationNether = current.endsInNether();
			end = current.end().x() + " " + current.endY() + " " + current.end().z();
		} else fromTarget();
	}

	static Button open(Screen parent) {
		return Button.builder(tr("title"), b -> Minecraft.getInstance().gui.setScreen(new NetherScreen(parent))).build();
	}

	static Button to(Screen parent, int x, int z) {
		return to(parent, x, 64, z, false);
	}

	static Button to(Screen parent, int x, int y, int z, boolean nether) {
		return Button.builder(tr("title"), b -> preview(parent, x, y, z, nether)).build();
	}

	static void preview(Screen parent, int x, int y, int z, boolean nether) {
		var screen = new NetherScreen(parent);
		screen.end = x + " " + y + " " + z;
		screen.destinationNether = nether;
		screen.calculate();
		Minecraft.getInstance().gui.setScreen(screen);
	}

	TunnelScreen network(WorldData data) {
		return new TunnelScreen(this, data, NetherRoute.parse(start, start, inNether, inNether), "", false);
	}

	private static Component tr(String id, Object... args) {
		return Component.translatable("jm_seedmap.tunnel." + id, args);
	}

	private void fromPlayer() {
		var player = Minecraft.getInstance().player;
		if (player == null || player.level().dimension() == Level.END) return;
		inNether = player.level().dimension() == Level.NETHER;
		start = player.getBlockX() + " " + player.getBlockY() + " " + player.getBlockZ();
	}

	private void fromTarget() {
		var pin = world == null ? null : world.target();
		if (pin == null || pin.dimensionKey() != Level.OVERWORLD && pin.dimensionKey() != Level.NETHER) return;
		destinationNether = pin.dimensionKey() == Level.NETHER;
		end = pin.x() + " " + pin.y() + " " + pin.z();
	}

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
	}

	private EditBox field(boolean first) {
		var field = new EditBox(Minecraft.getInstance().font, 0, 0, 150, 20, tr(first ? "start" : "target"));
		field.setMaxLength(48);
		field.setHint(Component.literal("X Z"));
		field.setValue(first ? start : end);
		field.setResponder(s -> {
			if (first) start = s;
			else end = s;
		});
		return field;
	}

	private void calculate() {
		invalid = false;
		known = null;
		try {
			if (start.isBlank()) fromPlayer();
			plan = NetherRoute.parse(start, end, inNether, destinationNether);
			Point a = plan.start(), b = plan.end();
			if (!inNether && !destinationNether && world != null)
				known = world.travel.shortcut(a.x()+0.5, a.z()+0.5, b.x()+0.5, b.z()+0.5);
		} catch (IllegalArgumentException ex) {
			plan = null;
			invalid = true;
		}
	}

	@Override
	protected void addOptions() {
		var mc = Minecraft.getInstance();
		if (world == null || world != map.world() || mc.level == null || mc.player == null) return;
		if (plan != null) {
			results(plan);
			return;
		}
		if (map.portalGuide.active()) list.addBig(Button.builder(tr("stop"), b -> {
			map.portalGuide.stop();
			rebuildWidgets();
		}).build());
		list.addSmall(Button.builder(tr(inNether ? "fromN" : "fromO"), b -> {
			inNether = !inNether;
			rebuildWidgets();
		}).build(), field(true));
		list.addSmall(Button.builder(tr(destinationNether ? "toN" : "toO"), b -> {
			destinationNether = !destinationNether;
			rebuildWidgets();
		}).build(), field(false));
		var here = Button.builder(tr("here"), b -> {
			fromPlayer();
			rebuildWidgets();
		}).build();
		here.active = mc.level.dimension() == Level.OVERWORLD || mc.level.dimension() == Level.NETHER;
		var target = Button.builder(tr("current"), b -> {
			fromTarget();
			rebuildWidgets();
		}).build();
		target.active = world.target() != null && (world.target().dimensionKey() == Level.OVERWORLD || world.target().dimensionKey() == Level.NETHER);
		list.addSmall(here, target);
		list.addSmall(new ToggleIconButton(null, 150, tr("autoMark"), () -> autoMark, b -> autoMark = !autoMark), Button.builder(tr("swap"), b -> {
			String temp = start;
			start = end;
			end = temp;
			boolean swap = destinationNether;
			destinationNether = inNether;
			inNether = swap;
			rebuildWidgets();
		}).build());
		list.addSmall(Button.builder(tr("calculate"), b -> submit()).build(), Button.builder(tr("network"), b -> {
			try {
				if (start.isBlank()) fromPlayer();
				var hub = NetherRoute.parse(start, start, inNether, inNether);
				mc.gui.setScreen(new TunnelScreen(this, world, hub, end, destinationNether));
			} catch (IllegalArgumentException ex) {
				invalid = true;
				rebuildWidgets();
			}
		}).build());
		if (mc.level.dimension() == Level.NETHER || mc.level.dimension() == Level.OVERWORLD) {
			var nearest = world.travel.links().stream().map(TravelLog.Crossing::from)
				.filter(g -> g.dimension() == mc.level.dimension())
				.min(java.util.Comparator.comparingDouble(g -> Math.hypot(g.x()-mc.player.getBlockX(), g.z()-mc.player.getBlockZ())));
			nearest.ifPresent(g -> list.addBig(Button.builder(tr("closest", g.coords()), b -> {
				inNether = g.nether();
				start = g.coords();
				rebuildWidgets();
			}).build()));
		}
		addLine(tr(invalid ? "invalid" : "hint"));
		addLine(tr("scale"));
	}

	private void submit() {
		calculate();
		if (plan != null && autoMark && canMark(plan)) activate(plan, null);
		rebuildWidgets();
	}

	private boolean canMark(NetherRoute route) {
		var level = Minecraft.getInstance().level;
		return level != null && (level.dimension() == Level.NETHER || level.dimension() == Level.OVERWORLD
			&& (!route.startsInNether() || route.start().projectsInside()));
	}

	private void activate(NetherRoute route, TravelLog.@Nullable Shortcut shortcut) {
		var mc = Minecraft.getInstance();
		if (world != map.world() || mc.player == null || !canMark(route)) return;
		map.portalGuide.begin(route, shortcut, world.target());
		map.portalGuide.update(mc.level.dimension() == Level.NETHER,
			new Point(mc.player.getBlockX(), mc.player.getBlockZ()), world.target());
	}

	private Button copy(String label, Point p) {
		return Button.builder(tr(label, p.x(), p.z()), b -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(p.coords());
			b.setMessage(Component.translatable("jm_seedmap.trip.copied"));
		}).build();
	}

	private Button gateButton(String label, TravelLog.Gate gate) {
		return Button.builder(tr(label, gate.coords()), b -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(gate.coords());
			b.setMessage(Component.translatable("jm_seedmap.trip.copied"));
		}).build();
	}

	private Button guide(NetherRoute route, TravelLog.@Nullable Shortcut shortcut) {
		var mc = Minecraft.getInstance();
		boolean active = shortcut == null && route == map.portalGuide.route();
		var button = Button.builder(tr(active ? "removeMark" : shortcut == null ? "guide" : "existing"), b -> {
			if (active) {
				map.portalGuide.stop();
				rebuildWidgets();
			} else {
				activate(route, shortcut);
				mc.gui.setScreen(null);
			}
		}).build();
		button.active = canMark(route);
		return button;
	}

	private void results(NetherRoute route) {
		list.addSmall(Button.builder(tr("edit"), b -> {
			plan = null;
			rebuildWidgets();
		}).build(), guide(route, null));
		if (destinationNether) addLine(tr("netherGoal", route.tunnel()));
		else if (!inNether && route.saved() <= 0) addLine(tr("short", route.direct(), route.tunnel() + route.remainder()));
		else if (!inNether) addLine(tr("compare", route.direct(), route.tunnel(), route.saved()));
		else addLine(tr("left", route.tunnel(), route.remainder()));
		list.addSmall(copy(inNether ? "nStart" : "in", route.entrance()), copy(destinationNether ? "nGoal" : "out", route.exit()));
		addLine(tr("build", route.alongAxes(), route.exit().x() - route.entrance().x(), route.exit().z() - route.entrance().z()));
		if (destinationNether) {
			if (route.exit().projectsInside()) list.addBig(copy("projected", route.exit().overworld()));
			else addLine(tr("outside"));
		} else list.addSmall(copy("surface", route.exit().overworld()), copy("goal", route.end()));
		if (known != null) {
			addLine(tr("recorded", known.distance(), known.saved()));
			list.addSmall(gateButton("knownIn", known.entry()), gateButton("knownOut", known.exit()));
			list.addBig(guide(route, known));
		}
		if (!inNether && route.remainder() != 0) addLine(tr("last", route.remainder()));
		var marker = map.portalGuide.waypoint();
		if (marker != null && map.portalGuide.route() == route) addLine(tr("marked", marker.name()));
		addLine(tr("warning"));
		addLine(tr("copy"));
	}
}
