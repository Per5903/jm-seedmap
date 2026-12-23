package ru.per.jmseedmap.core;

import ru.per.jmseedmap.core.NetherRoute.Point;

public final class NetherRouteCheck {
	private static void require(boolean valid) {
		if (!valid) throw new AssertionError();
	}

	public static void main(String[] args) {
		for (int x = -2048; x <= 2048; x++) {
			var p = new Point(x, -x);
			var from = p.nether().overworld();
			require(from.x() <= x && x < from.x() + 8);
			require(from.z() <= -x && -x < from.z() + 8);
		}
		require(Point.parse("-1, 72, -9").nether().equals(new Point(-1, -2)));
		require(Point.parse(" 800  -400 ").nether().equals(new Point(100, -50)));
		var plan = new NetherRoute(new Point(0, 0), new Point(2400, 3200), false);
		require(plan.direct() == 4000 && plan.tunnel() == 500 && plan.saved() == 3500);
		require(plan.alongAxes() == 700 && plan.remainder() == 0);
		var shortTrip = new NetherRoute(new Point(1, 2), new Point(7, 7), false);
		require(shortTrip.tunnel() == 0 && shortTrip.saved() < 0);
		var inNether = new NetherRoute(new Point(20, 111), new Point(-801, 3232), true);
		require(inNether.entrance().equals(inNether.start()) && inNether.remainder() == 7);
		require(inNether.exit().equals(new Point(-101, 404)) && inNether.alongAxes() == 414);
		for (boolean fromN : new boolean[]{true, false}) {
			for (boolean toN : new boolean[]{true, false}) {
				var trip = NetherRoute.parse("-17 72 41", "160, 83, -81", fromN, toN);
				require(trip.startY() == 72 && trip.endY() == 83);
				require(trip.entrance().equals(fromN ? new Point(-17, 41) : new Point(-3, 5)));
				require(trip.exit().equals(toN ? new Point(160, -81) : new Point(20, -11)));
				require(trip.waypoint(false, false).equals(fromN ? new Point(-136, 328) : trip.start()));
				require(trip.waypoint(true, true).equals(trip.exit()));
				require(trip.atGoalStage(true, true) == toN);
				require(trip.atGoalStage(false, true) != toN);
				if (!toN) require(trip.waypoint(false, true).equals(trip.end()));
				else require(trip.remainder() == 0);
			}
		}
		require(shortTrip.directOnly() && shortTrip.waypoint(false, false).equals(shortTrip.end()));
		require(NetherRoute.parse("1 2", "8 9", false, false).endY() == 64);
		require(!new Point(4000000, 0).projectsInside());
		for (String s : new String[]{"", "4", "1 a 2", "0 0 0 0", "30000000 0", "-2147483648 0"}) {
			try {
				Point.parse(s);
				throw new AssertionError(s);
			} catch (IllegalArgumentException expected) {}
		}
		System.out.println("NetherRouteCheck passed: 4097 coordinate pairs, 4 dimension pairs, distances and invalid inputs");
	}
}
