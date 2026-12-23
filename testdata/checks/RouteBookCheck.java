package ru.per.jmseedmap.core;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import ru.per.jmseedmap.gen.FoundStructure;

/** Run with the game classpath after Minecraft bootstrap. Never touches the player's world file. */
public final class RouteBookCheck {
	public static void run() {
		var world = new WorldData();
		var book = world.routes(Level.END);
		var city = ResourceKey.create(Registries.STRUCTURE, Identifier.parse("minecraft:end_city"));
		var points = new ArrayList<FoundStructure>();
		for (int i = 0; i <= 10; i++) {
			points.add(new FoundStructure(Level.END, city, new ChunkPos(-80 + i, 50),
				new BlockPos(-1280 + i * 16, 92, 800), i % 2 == 0 ? "ship" : null));
			check(book.toggle(points.getLast()) == (i < 10));
		}
		check(book.draft().size() == 10);
		check(book.toggle(points.getFirst()) && !book.contains(points.getFirst()));
		var order = List.copyOf(book.draft().reversed());
		check(book.save("Islands", order));
		check(!book.save(" Islands ", List.of(points.getFirst())));
		check(!book.save(" ", order));
		book.checkpoint(order.subList(2, order.size()), 1, 1);
		var gson = new Gson();
		var reload = gson.fromJson(gson.toJson(world), WorldData.class);
		var restored = reload.routes(Level.END);
		check(restored.load("Islands").equals(order) && restored.draft().equals(book.draft()));
		check(restored.remaining().equals(order.subList(2, order.size())));
		check(restored.visited() == 1 && restored.skipped() == 1);
		check(reload.routes(Level.OVERWORLD).names().isEmpty());
		restored.delete("Islands");
		check(restored.names().isEmpty() && restored.draft().equals(book.draft()));
		var manual = Expedition.measure(order, -1280, 800, false, List.of());
		var optimized = Expedition.measure(order, -1280, 800, true, List.of());
		check(manual.stops().equals(order) && optimized.distance() < manual.distance());
	}

	private static void check(boolean passed) {
		if (!passed) throw new AssertionError("Route book invariant failed");
	}
}
