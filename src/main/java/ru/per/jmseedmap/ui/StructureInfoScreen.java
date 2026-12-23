package ru.per.jmseedmap.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;
import ru.per.jmseedmap.core.SeedMap;
import ru.per.jmseedmap.core.StructureDetails;
import ru.per.jmseedmap.core.StructureStyles;
import ru.per.jmseedmap.gen.FoundStructure;

/**
 * One structure: where it is, what is inside ({@link StructureDetails}, filled in when ready) and what to do with it.
 */
public final class StructureInfoScreen extends SeedScreen {
	private final FoundStructure structure;
	private int detailsVersion = -1;
	private boolean detailsShown;

	public StructureInfoScreen(@Nullable Screen parent, FoundStructure structure) {
		super(parent, Minecraft.getInstance().options, Component.literal(SeedMap.get().markerName(structure)));
		this.structure = structure;
	}

	@Override
	protected void init() {
		layout.removeChildren();
		super.init();
	}

	@Override
	protected void addOptions() {
		SeedMap seedMap = SeedMap.get();
		Minecraft mc = Minecraft.getInstance();
		var pos = structure.pos();
		// Where: coordinates, distance and direction, visited — one line.
		MutableComponent where = Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ());
		LocalPlayer player = mc.player;
		if (player != null && player.level().dimension().equals(structure.dimension())) {
			double dx = pos.getX() + 0.5 - player.getX();
			double dz = pos.getZ() + 0.5 - player.getZ();
			where.append(" · ").append(Component.translatable("jm_seedmap.pins.distance", Math.round(Math.sqrt(dx * dx + dz * dz)),
				Component.translatable("jm_seedmap.dir." + SeedMap.direction(dx, dz))));
		}
		if (seedMap.isVisited(structure)) {
			where.append(" · ").append(Component.translatable("jm_seedmap.label.visited"));
		}
		list.addBig(line(where));

		StructureDetails.Details details = seedMap.details.get(structure);
		detailsShown = details != null;
		list.addSmall(
			Button.builder(Component.translatable("jm_seedmap.info.navigate"), b -> {
				seedMap.setTarget(structure);
				onClose();
			}).build(),
			Button.builder(Component.translatable(seedMap.isPinned(structure) ? "jm_seedmap.info.unpin" : "jm_seedmap.info.pin"), b -> {
				seedMap.setPinned(structure, !seedMap.isPinned(structure));
				rebuildWidgets();
			}).build());
		list.addSmall(
			Button.builder(Component.translatable(seedMap.isVisited(structure) ? "jm_seedmap.menu.unvisit" : "jm_seedmap.menu.visit"), b -> {
				seedMap.setVisited(structure, !seedMap.isVisited(structure));
				rebuildWidgets();
			}).build(),
			Button.builder(Component.translatable("jm_seedmap.menu.copy"),
				b -> mc.keyboardHandler.setClipboard(pos.getX() + " " + pos.getY() + " " + pos.getZ())).build());
		var draft = Button.builder(Component.translatable(seedMap.draftAction(structure)), b -> {
			seedMap.toggleDraft(structure);
			rebuildWidgets();
		}).build();
		draft.active = !seedMap.isVisited(structure) || seedMap.draftAction(structure).endsWith(".remove");
		list.addSmall(draft, Button.builder(Component.translatable("jm_seedmap.trip"), b ->
			mc.gui.setScreen(new ExpeditionScreen(this))).build());
		if (structure.dimension() == net.minecraft.world.level.Level.OVERWORLD || structure.dimension() == net.minecraft.world.level.Level.NETHER)
			list.addBig(NetherScreen.to(this, pos.getX(), pos.getY(), pos.getZ(), structure.dimension() == net.minecraft.world.level.Level.NETHER));
		if (details != null && details.portalRoom() != null) {
			var room = details.portalRoom();
			list.addSmall(
				Button.builder(Component.translatable("jm_seedmap.info.target_portal_room"), b -> {
					seedMap.setTarget(structure.dimension(), room, structure.displayId(),
						Component.translatable("jm_seedmap.info.portal_room_name").getString(), StructureStyles.style(structure.displayId()).color());
					onClose();
				}).build(),
				Button.builder(Component.translatable("jm_seedmap.info.copy_portal_room"),
					b -> mc.keyboardHandler.setClipboard(room.getX() + " " + room.getY() + " " + room.getZ())).build());
		}

		list.addHeader(Component.translatable("jm_seedmap.info.inside"));
		if (details == null) {
			list.addBig(line(Component.translatable("jm_seedmap.details.loading")));
		} else {
			for (Component text : details.lines()) {
				list.addBig(line(text));
			}
		}
	}

	/** A full-width read-only line. */
	private static Button line(Component text) {
		Button button = new Button(0, 0, 310, 20, text, b -> { }, b -> b.get()) {
			@Override
			protected void extractContents(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float delta) {
				FitText.draw(g, getMessage(), getX() + 7, getY(), getWidth() - 14, 0xFFFFFFFF, false);
			}
		};
		button.active = false;
		if (Minecraft.getInstance().font.width(text) > 296) button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(text));
		return button;
	}

	@Override
	public void tick() {
		super.tick();
		int version = SeedMap.get().details.version();
		if (!detailsShown && version != detailsVersion) {
			detailsVersion = version;
			if (SeedMap.get().details.get(structure) != null) {
				rebuildWidgets();
			}
		}
	}
}
