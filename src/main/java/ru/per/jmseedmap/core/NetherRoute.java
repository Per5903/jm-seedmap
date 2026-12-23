package ru.per.jmseedmap.core;

/** Horizontal distances for the standard Overworld and Nether coordinate scales. */
public record NetherRoute(Point start, Point end, boolean startsInNether, boolean endsInNether, int startY, int endY) {
	public NetherRoute(Point start, Point end, boolean startsInNether) {
		this(start, end, startsInNether, false, 64, 64);
	}

	public static NetherRoute parse(String start, String end, boolean fromNether, boolean toNether) {
		return new NetherRoute(Point.parse(start), Point.parse(end), fromNether, toNether,
			Point.height(start), Point.height(end));
	}

	public record Point(int x, int z) {
		private static Point checked(int x, int z) {
			if (Math.abs((long) x) > 29999984 || Math.abs((long) z) > 29999984)
				throw new IllegalArgumentException("Outside world border");
			return new Point(x, z);
		}

		public static Point parse(String s) {
			String[] parts = s.strip().split("[,;\\s]+");
			if (parts.length != 2 && parts.length != 3) throw new IllegalArgumentException("Expected X Z or X Y Z");
			if (parts.length == 3) Integer.parseInt(parts[1]);
			return checked(Integer.parseInt(parts[0]), Integer.parseInt(parts[parts.length - 1]));
		}

		private static int height(String value) {
			String[] parts = value.strip().split("[,;\\s]+");
			return parts.length == 3 ? Integer.parseInt(parts[1]) : 64;
		}

		public boolean projectsInside() { return Math.abs((long) x) <= 3749998 && Math.abs((long) z) <= 3749998; }
		public Point nether() { return new Point(Math.floorDiv(x, 8), Math.floorDiv(z, 8)); }
		public Point overworld() { return checked(x * 8, z * 8); }
		public double distance(Point p) { return Math.hypot(x - p.x, z - p.z); }
		public String coords() { return x + " " + z; }
	}

	public Point entrance() { return startsInNether ? start : start.nether(); }
	public Point exit() { return endsInNether ? end : end.nether(); }
	public boolean directOnly() { return !startsInNether && !endsInNether && entrance().equals(exit()); }
	public boolean atGoalStage(boolean nether, boolean crossed) {
		return nether ? endsInNether : !endsInNether && (crossed || directOnly());
	}
	public Point waypoint(boolean nether, boolean crossed) {
		if (atGoalStage(nether, crossed)) return end;
		if (nether) return exit();
		return startsInNether ? start.overworld() : start;
	}
	public long direct() { return Math.round((startsInNether ? start.overworld() : start).distance(endsInNether ? end.overworld() : end)); }
	public long tunnel() { return Math.round(entrance().distance(exit())); }
	public long alongAxes() { return Math.abs(entrance().x - exit().x) + Math.abs(entrance().z - exit().z); }
	public long remainder() { return endsInNether ? 0 : Math.round(exit().overworld().distance(end)); }
	public long saved() { return endsInNether ? 0 : direct() - Math.round(entrance().distance(exit()) + exit().overworld().distance(end)); }
}
