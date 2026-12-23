package ru.per.jmseedmap.map;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import ru.per.jmseedmap.core.SeedMap;

/**
 * One map mod integration (JourneyMap, Xaero's Minimap, Xaero's World Map).
 * Only instantiated when that mod is installed.
 */
public interface MapBackend {
	String name();

	default @org.jspecify.annotations.Nullable RouteLayer viewport(String screenType) { return null; }

	default void drawRoute(String screenType, GuiGraphicsExtractor g) {}


	/** Every client tick on the render thread. */
	void tick(SeedMap seedMap);
}
