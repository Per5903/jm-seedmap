package ru.per.jmseedmap.ui;

import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.core.NetherRoute;
import ru.per.jmseedmap.core.NetherRoute.Point;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.TravelLog.Gate;
import ru.per.jmseedmap.core.TunnelNetwork;
import ru.per.jmseedmap.core.WorldData;

final class TunnelScreen extends SeedScreen {
	private final WorldData world;
	private NetherRoute hub;
	private final NetherRoute start;
	private boolean returning;
	private String input;
	private boolean nether;
	private String error = "";
	private void loadBase() {
		var base = world.network().base();
		hub = base == null ? start : NetherRoute.parse(base.coords(), base.coords(), base.nether(), base.nether());
	}

	private void changed() {
		world.networkChanged();
		var guide = SeedMap.get().portalGuide;
		if (guide.network() != null) guide.stop();
		loadBase();
		rebuildWidgets();
	}

	TunnelScreen(Screen parent, WorldData world, NetherRoute hub, String input, boolean nether) {
		super(parent, Minecraft.getInstance().options, tr("network"));
		this.world = world;
		this.start = hub;
		loadBase();
		this.input = input;
		this.nether = nether;
	}

	private static Component tr(String id, Object... args) {
		return Component.translatable("jm_seedmap.tunnel." + id, args);
	}

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
	}

	private NetherRoute route(Gate gate) {
		return new NetherRoute(hub.start(), new Point(gate.x(), gate.z()), hub.startsInNether(),
			gate.nether(), hub.startY(), gate.y());
	}

	private void toggle(Gate gate) {
		if (world.network().base() == null)
			world.network().base(new Gate(hub.startsInNether(), hub.start().x(), hub.startY(), hub.start().z()));
		world.toggleStop(gate);
		var guide = SeedMap.get().portalGuide;
		if (guide.network() != null) guide.stop();
		error = "";
		rebuildWidgets();
	}

	private void add() {
		try {
			var r = NetherRoute.parse(input, input, nether, nether);
			var gate = new Gate(nether, r.end().x(), r.endY(), r.end().z());
			if (!world.tunnelStops().contains(gate)) {
				input = "";
				toggle(gate);
				return;
			}
			error = "duplicate";
		} catch (IllegalArgumentException ex) {
			error = "invalid";
		}
		rebuildWidgets();
	}

	private void follow(Gate gate, TunnelNetwork network) {
		var mc = Minecraft.getInstance();
		var map = SeedMap.get();
		if (map.world() != world || mc.player == null || mc.level == null) return;
		var r = route(gate);
		if (returning) r = new NetherRoute(r.end(), r.start(), r.endsInNether(), r.startsInNether(), r.endY(), r.startY());
		world.preview = null;
		map.portalGuide.follow(r, network, world.target(), returning);
		map.portalGuide.update(mc.level.dimension() == Level.NETHER,
			new Point(mc.player.getBlockX(), mc.player.getBlockZ()), world.target());
		mc.gui.setScreen(null);
	}

	private Button direction(boolean back) {
		var text = tr(back ? "return" : "outbound");
		var label = returning == back ? Component.literal("✔ ").append(text) : text;
		var button = Button.builder(label, b -> {
			returning = back;
			rebuildWidgets();
		}).tooltip(Tooltip.create(tr("reverseTip"))).build();
		button.active = returning != back;
		return button;
	}

	private String label(Gate g) {
		return tr(g.nether() ? "abbrN" : "abbrO").getString() + " " + g.coords();
	}

	@Override
	protected void addOptions() {
		var mc = Minecraft.getInstance();
		var map = SeedMap.get();
		if (world != map.world() || mc.level == null) return;
		var saved = world.network();
		int axis = saved.axis();
		var stops = world.tunnelStops();
		var ends = stops.stream().map(g -> route(g).exit()).toList();
		var x = TunnelNetwork.layout(hub.entrance(), ends, true);
		var z = TunnelNetwork.layout(hub.entrance(), ends, false);
		var layout = axis == 1 || axis == 0 && x.length() <= z.length() ? x : z;
		list.addSmall(Button.builder(tr("slot", world.networkNumber()), b -> {
			world.nextNetwork();
			changed();
		}).build(), Button.builder(tr("base", hub.entrance().coords()), b -> {
			saved.base(new Gate(start.startsInNether(), start.start().x(), start.startY(), start.start().z()));
			changed();
		}).tooltip(Tooltip.create(tr("baseTip", start.entrance().coords()))).build());
		var field = new EditBox(mc.font, 0, 0, 150, 20, tr("target"));
		field.setMaxLength(48);
		field.setHint(Component.literal("X Z / X Y Z"));
		field.setValue(input);
		field.setResponder(s -> input = s);
		list.addSmall(Button.builder(tr(nether ? "toN" : "toO"), b -> {
			nether = !nether;
			rebuildWidgets();
		}).build(), field);
		list.addSmall(Button.builder(tr("addStop"), b -> add()).build(),
			Button.builder(tr("axis", axis == 0 ? tr("auto") : Component.literal(axis == 1 ? "X" : "Z")), b -> {
				saved.cycleAxis();
				changed();
			}).build());
		if (!error.isEmpty()) addLine(tr(error));
		if (!stops.isEmpty()) {
			addLine(tr("lengths", x.length(), z.length(), layout.separate()));
			addLine(tr("floor", layout.alongX() ? "X" : "Z", layout.floor(), layout.separate() - layout.length()));
			long remaining = saved.remaining(layout);
			list.addSmall(Button.builder(tr(saved.ice() ? "ice" : "blocks", remaining), b -> {
				saved.changeFloor();
				rebuildWidgets();
			}).tooltip(Tooltip.create(tr("materials", remaining / 64, remaining % 64))).build(),
				Button.builder(tr(world.preview == null ? "preview" : "hide"), b -> {
					world.preview = world.preview == null ? layout : null;
					rebuildWidgets();
				}).tooltip(Tooltip.create(tr("previewTip"))).build());
			list.addSmall(direction(false), direction(true));
			boolean available = mc.level.dimension() == Level.NETHER || mc.level.dimension() == Level.OVERWORLD
				&& (!hub.startsInNether() || hub.entrance().projectsInside());
			for (Gate gate : stops) {
				var route = route(gate);
				var go = Button.builder(tr(returning ? "fromStop" : "follow", label(gate)), b -> follow(gate, layout))
					.tooltip(Tooltip.create(tr("stopHint", label(gate), route.alongAxes(), route.exit().coords()))).build();
				go.active = returning ? mc.level.dimension() == Level.NETHER || mc.level.dimension() == Level.OVERWORLD
					&& (!gate.nether() || route.exit().projectsInside()) : available;
				list.addSmall(go, Button.builder(tr("removeStop"), b -> toggle(gate))
					.tooltip(Tooltip.create(tr("removeHint", label(gate)))).build());
			}
			addLine(tr("floorHint"));
			for (var span : layout.spans()) {
				String coords = span.a().coords() + " → " + span.b().coords();
				list.addSmall(Button.builder(Component.literal(coords), b -> {
					mc.keyboardHandler.setClipboard(coords);
					b.setMessage(Component.translatable("jm_seedmap.trip.copied"));
				}).tooltip(Tooltip.create(Component.literal(coords))).build(),
				new ToggleIconButton(null, 150, tr("built", span.length()), () -> saved.built(span), b -> {
					saved.toggle(span);
					world.markDirty();
					rebuildWidgets();
				}));
			}
		}
		var choices = new LinkedHashMap<Gate, String>();
		var pins = new java.util.ArrayList<>(map.pins());
		if (map.farm.active()) pins.addAll(map.farm.pins());
		for (var pin : pins) {
			if (pin.dimensionKey() == Level.OVERWORLD || pin.dimensionKey() == Level.NETHER)
				choices.put(new Gate(pin.dimensionKey() == Level.NETHER, pin.x(), pin.y(), pin.z()), pin.name());
		}
		for (var link : world.travel.links()) {
			choices.putIfAbsent(link.from(), tr("gate").getString());
			choices.putIfAbsent(link.to(), tr("gate").getString());
		}
		if (!world.travel.links().isEmpty()) {
			addLine(tr("gateBase"));
			var gates = new java.util.LinkedHashSet<Gate>();
			for (var link : world.travel.links()) gates.add(link.from());
			for (var gate : gates) list.addBig(Button.builder(Component.literal(label(gate)), b -> {
				saved.base(gate);
				changed();
			}).build());
		}
		stops.forEach(choices::remove);
		if (!choices.isEmpty()) addLine(tr("sources"));
		choices.forEach((g, name) -> list.addBig(Button.builder(Component.literal("+ " + name + " · " + label(g)),
			b -> toggle(g)).build()));
	}
}
