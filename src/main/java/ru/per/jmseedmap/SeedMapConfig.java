package ru.per.jmseedmap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import ru.per.jmseedmap.core.JsonFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import ru.per.jmseedmap.core.SearchPreset;

/**
 * Persistent settings: manually entered seeds and world presets per multiplayer server,
 * display options and per-structure visibility toggles.
 */
public final class SeedMapConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("jm_seedmap");
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("jm_seedmap.json");

	public enum VisitedMode { SHOW, DIM, HIDE }

	/** How much CPU and memory the mod may use; AUTO picks by core count and heap size. */
	public enum Performance { AUTO, LOW, NORMAL, HIGH }

	public enum MapStyle { AUTO, XAERO, JOURNEY }
	public MapStyle mapStyle = MapStyle.AUTO;

	public enum HudCorner { TOP_LEFT, TOP_RIGHT, MIDDLE_LEFT, MIDDLE_RIGHT }

	/** The structure layer as a whole (toggle key). */
	public boolean enabled = true;
	public boolean showOnMinimap = true;
	public boolean showOnWorldMap = true;
	public boolean showLabels = true;
	public java.util.List<SearchPreset> savedQueries = new java.util.ArrayList<>();
	public java.util.List<SearchPreset> recentQueries = new java.util.ArrayList<>();

	public void remember(SearchPreset query) {
		recentQueries.remove(query);
		recentQueries.addFirst(query);
		while (recentQueries.size() > 12) recentQueries.removeLast();
		save();
	}

	public boolean routeLine = true;
	public boolean recordPortals = true;
	public boolean usePortals = false;
	public boolean compass = true;
	public Map<String, java.util.List<String>> collections = new LinkedHashMap<>();
	public int markerPercent = 100;
	/** Zero follows the world map, including per-type overrides. */
	public int minimapPercent;

	public int minimapSize(String id, int base) {
		return minimapPercent == 0 ? markerSize(id, base) : Math.round(base * minimapPercent / 100f);
	}

	public Map<String, Integer> markerSizes = new LinkedHashMap<>();

	public int markerSize(String id, int base) {
		if (markerSizes.isEmpty()) return Math.round(base * markerPercent / 100f);
		String group = ru.per.jmseedmap.core.StructureStyles.groupKey(id);
		return Math.round(base * markerSizes.getOrDefault(group, markerPercent) / 100f);
	}

	public boolean clusterMarkers = true;
	public double hudX = -1, hudY = -1;
	public int hudOpacity = 55;
	public int hudScale = 100;
	public boolean hudTargetOnly;
	/** Pinned structures (waypoints made from the map) are shown as waypoints. */
	public boolean showPins = true;
	public VisitedMode visitedMode = VisitedMode.DIM;
	/** Slime chunk overlay (Overworld only). */
	public boolean showSlimeChunks = false;
	/** Biome colors from the seed under the map (world maps only). */
	public boolean showBiomes = false;
	public boolean relief = true;
	/** Xaero's World Map: color only the parts the player has not explored yet. */
	public boolean biomesOnlyUnexplored = true;
	/** Biomes highlighted on the biome layer (ids). */
	public java.util.List<String> highlightedBiomes = new java.util.ArrayList<>();
	/** Biome layer opacity, percent. */
	public int biomeOpacity = 60;
	public Performance performance = Performance.AUTO;
	/** Keep computed structure tiles on disk so a revisited world fills in instantly. */
	public boolean diskCache = true;
	/** On-screen list of the nearest shown structures (no map needed). */
	public boolean hudEnabled = false;
	public int hudCount = 5;
	public int hudRadius = 1000;
	public HudCorner hudCorner = HudCorner.MIDDLE_RIGHT;
	/** Take the seed from SeedCrackerX as soon as it finds one. */
	public boolean seedCrackerAuto = true;
	/** Re-check the seed in the background now and then (otherwise only on demand). */
	public boolean seedCheckAuto = false;
	/** Horizontal distance from a structure's marker at which it counts as visited. */
	public int visitRadius = 48;
	/** ...and at most this far above or below its marker (0 = height does not matter). */
	public int visitHeight = 32;
	/** Remove the navigation target once the player gets this close (0 = never). */
	public int arrivalRadius = 24;
	/** Server address -> seed. */
	public Map<String, Long> seeds = new LinkedHashMap<>();
	/** Server address -> world preset id (minecraft:normal, minecraft:large_biomes, minecraft:amplified). */
	public Map<String, String> presets = new LinkedHashMap<>();
	/** Explicit opt-in for the vanilla seed command, scoped to one server address. */
	public Map<String, Boolean> requestServerSeed = new LinkedHashMap<>();
	/** Server address -> active seed profile (missing = "default"). */
	public Map<String, String> activeProfiles = new LinkedHashMap<>();
	/** Profile key -> seed hashes (hex) of the worlds it was used in, to recognize them again. */
	public Map<String, java.util.List<String>> profileHashes = new LinkedHashMap<>();
	/** Structure id -> shown on map. Missing entries use the style default. */
	public Map<String, Boolean> structures = new LinkedHashMap<>();

	private static boolean writable = true;
	private static SeedMapConfig instance = new SeedMapConfig();

	public static SeedMapConfig get() {
		return instance;
	}

	public static void load() {
		instance = new SeedMapConfig();
		writable = true;
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
				var loaded = GSON.fromJson(reader, SeedMapConfig.class);
				if (loaded == null) throw new IOException("Empty settings file");
				instance = loaded;
			} catch (Exception e) {
				try {
					SeedMapClient.LOGGER.warn("Unreadable settings saved to {}", JsonFile.backup(FILE), e);
				} catch (IOException failure) {
					writable = false;
					SeedMapClient.LOGGER.error("Cannot back up {}, keeping settings in memory", FILE, failure);
				}
			}
		}
		instance.fixNulls();
		ru.per.jmseedmap.core.StructureStyles.filtersChanged();
		ru.per.jmseedmap.core.BiomeLayer.loadHighlight();
	}

	public static void save() {
		if (!writable) return;
		try {
			JsonFile.write(FILE, GSON, instance);
		} catch (IOException | RuntimeException e) {
			SeedMapClient.LOGGER.warn("Failed to write {}", FILE, e);
		}
	}

	private void fixNulls() {
		if (collections == null) collections = new LinkedHashMap<>();
		if (savedQueries == null) savedQueries = new java.util.ArrayList<>();
		if (recentQueries == null) recentQueries = new java.util.ArrayList<>();
		savedQueries.removeIf(q -> q == null || !q.valid());
		recentQueries.removeIf(q -> q == null || !q.valid());
		if (minimapPercent != 0) minimapPercent = Math.clamp(minimapPercent, 50, 150);
		markerPercent = Math.clamp(markerPercent, 50, 150);
		if (markerSizes == null) markerSizes = new LinkedHashMap<>();
		markerSizes.values().removeIf(v -> v == null || v < 50 || v > 150);
		if (seeds == null) seeds = new LinkedHashMap<>();
		if (presets == null) presets = new LinkedHashMap<>();
		if (structures == null) structures = new LinkedHashMap<>();
		if (requestServerSeed == null) requestServerSeed = new LinkedHashMap<>();
		if (activeProfiles == null) activeProfiles = new LinkedHashMap<>();
		if (profileHashes == null) profileHashes = new LinkedHashMap<>();
		if (visitedMode == null) visitedMode = VisitedMode.DIM;
		if (performance == null) performance = Performance.AUTO;
		if (mapStyle == null) mapStyle = MapStyle.AUTO;
		hudOpacity = Math.clamp(hudOpacity, 0, 100);
		hudScale = Math.clamp(hudScale, 75, 150);
		hudX = Math.clamp(hudX, -1, 1);
		hudY = Math.clamp(hudY, -1, 1);
		if (hudCorner == null) hudCorner = HudCorner.MIDDLE_RIGHT;
		if (highlightedBiomes == null) highlightedBiomes = new java.util.ArrayList<>();
		else highlightedBiomes = new java.util.ArrayList<>(highlightedBiomes);
		hudCount = Math.clamp(hudCount, 1, 12);
		hudRadius = Math.clamp(hudRadius, 100, 5000);
		biomeOpacity = Math.clamp(biomeOpacity, 10, 100);
	}
}
