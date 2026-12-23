package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.TravelLog.Gate;

public final class TunnelPlan {
	List<Gate> stops = new ArrayList<>();
	private List<TunnelNetwork.Span> built = new ArrayList<>();
	private @Nullable Gate base;
	private int axis;
	private boolean ice;

	private static boolean invalid(@Nullable Gate g) {
		return g == null || Math.abs((long) g.x()) > 29999984 || Math.abs((long) g.z()) > 29999984;
	}

	void normalize() {
		if (stops == null) stops = new ArrayList<>();
		stops.removeIf(TunnelPlan::invalid);
		if (invalid(base)) base = null;
		if (axis < 0 || axis > 2) axis = 0;
		if (built == null) built = new ArrayList<>();
		built.removeIf(span -> span == null || span.a() == null || span.b() == null);
	}

	public @Nullable Gate base() { return base; }
	public int axis() { return axis; }
	public boolean ice() { return ice; }
	public boolean built(TunnelNetwork.Span span) { return built.contains(span); }
	public void base(Gate gate) { base = gate; }
	public void cycleAxis() { axis = (axis+1)%3; }
	public void changeFloor() { ice = !ice; }
	public void toggle(TunnelNetwork.Span span) {
		if (!built.remove(span)) built.add(span);
	}

	public long remaining(TunnelNetwork layout) {
		return layout.remaining(built);
	}
}
