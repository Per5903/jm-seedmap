package ru.per.jmseedmap.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import ru.per.jmseedmap.SeedMapClient;

/** Index of possible vanilla loot, independent of seed and individual rolls. */
public final class LootSources {
	private final Map<String, Set<String>> sources = new LinkedHashMap<>();
	private static final LootSources INSTANCE = new LootSources();

	public static Map<String, Set<String>> items() { return INSTANCE.sources; }

	public static String name(String item) {
		var value = BuiltInRegistries.ITEM.getValue(Identifier.parse(item));
		return value == null ? item : net.minecraft.network.chat.Component.translatable(value.getDescriptionId()).getString();
	}

	private LootSources() {
		add("village", "village/village_", "armorer butcher cartographer desert_house fisher fletcher mason plains_house savanna_house shepherd snowy_house taiga_house tannery temple toolsmith weaponsmith");
		add("trial_chambers", "trial_chambers/", "corridor entrance intersection intersection_barrel reward reward_common reward_ominous reward_ominous_common reward_ominous_rare reward_ominous_unique reward_rare reward_unique supply");
		add("mineshaft", "", "abandoned_mineshaft");
		add("ancient_city", "", "ancient_city ancient_city_ice_box");
		add("bastion_remnant", "", "bastion_bridge bastion_hoglin_stable bastion_other bastion_treasure");
		add("end_city", "", "end_city_treasure");
		add("igloo", "", "igloo_chest");
		add("jungle_pyramid", "", "jungle_temple jungle_temple_dispenser");
		add("fortress", "", "nether_bridge");
		add("shipwreck", "", "shipwreck_map shipwreck_supply shipwreck_treasure");
		add("stronghold", "", "stronghold_corridor stronghold_crossing stronghold_library");
		add("ocean_ruin", "", "underwater_ruin_big underwater_ruin_small");
		add("mansion", "", "woodland_mansion");
		for (String key : Set.of("buried_treasure", "ruined_portal", "pillager_outpost", "desert_pyramid")) add(key, "", key);
		sources.put("minecraft:elytra", Set.of("end_city_ship"));
	}

	private void add(String key, String prefix, String tables) {
		for (String table : tables.split(" ")) {
			String path = "/data/minecraft/loot_table/chests/" + prefix + table + ".json";
			try (var in = LootSources.class.getResourceAsStream(path)) {
				if (in != null) index(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)), key);
			} catch (Exception e) {
				SeedMapClient.LOGGER.warn("Could not read {}", path, e);
			}
		}
	}

	private void index(JsonElement node, String key) {
		if (node.isJsonArray()) node.getAsJsonArray().forEach(child -> index(child, key));
		if (!node.isJsonObject()) return;
		var object = node.getAsJsonObject();
		if (object.has("type") && object.has("name") && "minecraft:item".equals(object.get("type").getAsString())) {
			var set = sources.computeIfAbsent(object.get("name").getAsString(), id -> new LinkedHashSet<>());
			set.add(key);
			if (key.equals("end_city")) set.add("end_city_ship");
		}
		object.entrySet().forEach(entry -> index(entry.getValue(), key));
	}
}
