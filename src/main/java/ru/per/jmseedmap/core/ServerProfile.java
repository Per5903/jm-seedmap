package ru.per.jmseedmap.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.gen.GenContextProvider;

/** Recognize saved worlds without relying on a seed hash in the login packet. Client thread only. */
public final class ServerProfile {
	private record Sample(int x, int y, int z, String biome) {}
	private final List<Sample> samples = new ArrayList<>();
	private ClientLevel level;
	private String address, initialKey;
	private Long initialSeed;
	private int age, pending, candidate, best, second;
	private List<String> profiles;
	private String winner;
	private boolean finished;

	public void reset() {
		level = null;
		pending = 0;
		samples.clear();
	}

	public void cancel() {
		finished = true;
		pending = 0;
	}

	/** Hold world-specific writes while the active profile is being resolved. */
	public boolean tick(Minecraft mc) {
		if (mc.getSingleplayerServer() != null || mc.level == null || mc.player == null) return false;
		var cfg = SeedMapConfig.get();
		if (mc.level != level) {
			boolean dimensionChange = level != null && !level.dimension().equals(mc.level.dimension());
			reset();
			level = mc.level;
			address = SeedProfiles.address();
			initialKey = SeedProfiles.currentKey();
			initialSeed = cfg.seeds.get(initialKey);
			profiles = SeedProfiles.names(address).stream().filter(n -> cfg.seeds.containsKey(SeedProfiles.key(address, n))).toList();
			age = candidate = best = second = 0;
			winner = null;
			finished = dimensionChange || address.equals("unknown") || !cfg.enabled;
		}
		if (finished) return false;
		if (!cfg.enabled || !unchanged() || ++age > 300) {
			cancel();
			return false;
		}
		if (age < 12) return true;
		if (pending > 0 && --pending > 0) return true;
		if (age == 12 && Boolean.TRUE.equals(cfg.requestServerSeed.get(address))) {
			var connection = mc.getConnection();
			if (connection != null) {
				var parsed = connection.commandSuggestions().parse("seed", connection.getSuggestionsProvider()).parseResults();
				if (!parsed.getReader().canRead() && parsed.getContext().getCommand() != null) {
					pending = 100;
					connection.sendCommand("seed");
					return true;
				}
			}
		}
		if (profiles.isEmpty() || (profiles.size() == 1 && initialSeed != null)) {
			if (initialSeed == null) {
				mc.player.sendSystemMessage(Component.translatable("jm_seedmap.hint.enter_seed")
					.withStyle(style -> style.withClickEvent(new ClickEvent.SuggestCommand("/seedmap seed "))));
			}
			cancel();
			return false;
		}
		if (samples.isEmpty()) {
			if (age % 10 != 0) return true;
			collect(mc);
			if (samples.size() < 48) {
				samples.clear();
				return true;
			}
		}
		var contexts = SeedMap.get().index.contexts();
		String name = profiles.get(candidate);
		var lookup = contexts.forProfile(level.dimension(), SeedProfiles.key(address, name));
		if (lookup.status() == GenContextProvider.Status.LOADING) return true;
		if (lookup.context() == null) {
			cancel();
			return false;
		}
		var ctx = lookup.context();
		var biomes = new BiomeManager(ctx.generator().getBiomeSource().createUncachedResolver(ctx.randomState()),
			BiomeManager.obfuscateSeed(ctx.seed()));
		int score = 0;
		for (Sample s : samples) {
			var predicted = biomes.getBiome(s.x, s.y, s.z).unwrapKey();
			if (predicted.isPresent() && predicted.get().identifier().toString().equals(s.biome)) score++;
		}
		if (score > best) {
			second = best;
			best = score;
			winner = name;
		} else second = Math.max(second, score);
		if (++candidate < profiles.size()) return true;
		cancel();
		if (winner != null && ProfileMatch.confident(samples.size(), best, second,
				samples.stream().map(Sample::biome).distinct().limit(2).count() == 2)) {
			select(winner);
		} else {
			mc.player.sendSystemMessage(Component.translatable("jm_seedmap.profile.uncertain"));
		}
		return false;
	}

	private void collect(Minecraft mc) {
		var center = mc.player.chunkPosition();
		for (int dx = -4; dx <= 4; dx += 2) {
			for (int dz = -4; dz <= 4; dz += 2) {
				var chunk = level.getChunkSource().getChunk(center.x() + dx, center.z() + dz, ChunkStatus.FULL, false);
				if (chunk == null || chunk.isEmpty()) continue;
				int x = (center.x() + dx) * 16 + 8, z = (center.z() + dz) * 16 + 8;
				for (int y : new int[]{-32, 24, 64, 104}) {
					if (y < level.getMinY() || y > level.getMaxY()) continue;
					chunk.getBiome(x, y, z).unwrapKey().ifPresent(key ->
						samples.add(new Sample(x, y, z, key.identifier().toString())));
				}
			}
		}
	}

	private boolean unchanged() {
		return level == Minecraft.getInstance().level && initialKey.equals(SeedProfiles.currentKey())
			&& Objects.equals(initialSeed, SeedMapConfig.get().seeds.get(initialKey));
	}

	public void receive(Component message, boolean overlay) {
		if (overlay || pending == 0 || !unchanged() || !SeedMapConfig.get().enabled || Minecraft.getInstance().player == null
				|| !Boolean.TRUE.equals(SeedMapConfig.get().requestServerSeed.get(address))) return;
		if (!(message.getContents() instanceof TranslatableContents text) || !"commands.seed.success".equals(text.getKey())
				|| text.getArgs().length != 1 || !(text.getArgs()[0] instanceof Component value)) return;
		var result = ProfileMatch.readSeed(value.getString());
		if (result.isEmpty()) return;
		long seed = result.getAsLong();
		cancel();
		var cfg = SeedMapConfig.get();
		if (Objects.equals(initialSeed, seed)) return;
		for (String name : profiles) {
			if (Objects.equals(cfg.seeds.get(SeedProfiles.key(address, name)), seed)) {
				select(name);
				return;
			}
		}
		// A reset or a different world at the same address must not overwrite an existing profile.
		if (initialSeed != null) SeedProfiles.create(null);
		cfg.seeds.put(SeedProfiles.currentKey(), seed);
		SeedMapConfig.save();
		SeedMap.get().onProfileChanged();
		Minecraft.getInstance().player.sendSystemMessage(Component.translatable("jm_seedmap.profile.imported", SeedProfiles.active(address)));
	}

	private void select(String name) {
		if (!name.equals(SeedProfiles.active(address))) {
			SeedProfiles.use(name);
			Minecraft.getInstance().player.sendSystemMessage(Component.translatable("jm_seedmap.profile.switched", name));
		}
	}
}
