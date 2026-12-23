package ru.per.jmseedmap.ui;

import net.fabricmc.loader.api.FabricLoader;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.SeedMapConfig.MapStyle;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public abstract class SeedScreen extends OptionsSubScreen {
	private static final MapStyle DEFAULT = detectStyle();

	private static MapStyle detectStyle() {
		FabricLoader loader = FabricLoader.getInstance();
		if (loader.isModLoaded("xaeroworldmap") || loader.isModLoaded("xaerominimap")
				|| loader.isModLoaded("xaerominimapfair")) return MapStyle.XAERO;
		return loader.isModLoaded("journeymap") ? MapStyle.JOURNEY : MapStyle.XAERO;
	}

	static boolean compact() {
		MapStyle style = SeedMapConfig.get().mapStyle;
		return (style == MapStyle.AUTO ? DEFAULT : style) == MapStyle.XAERO;
	}

	protected SeedScreen(@Nullable Screen parent, Options options, Component title) {
		super(parent, options, title);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
		super.extractBackground(g, mx, my, delta);
		if (!compact()) {
			int x = Math.max(0, width / 2 - 166);
			g.fill(x, layout.getHeaderHeight(), width - x, height - layout.getFooterHeight(), 0x900F1011);
		}
	}

	public void drawControl(GuiGraphicsExtractor g, AbstractButton b) {
		int x = b.getX(), y = b.getY(), right = x + b.getWidth(), bottom = y + b.getHeight();
		boolean selected = !b.active && y < layout.getHeaderHeight() && b.getWidth() <= 100;
		boolean hover = b.active && b.isHoveredOrFocused();
		if (compact()) {
			boolean row = b instanceof IconButton || b instanceof ToggleIconButton;
			if (hover || !row) {
				g.fill(x, y, right, bottom, hover ? 0x55FFFFFF : selected ? 0x70353535 : 0x80000000);
			}
			if (selected) g.fill(x, bottom - 1, right, bottom, 0xFFFFFFFF);
		} else {
			g.fill(x, y, right, bottom, hover ? 0xFFFFCE68 : 0xFF171819);
			g.fill(x + 1, y + 1, right - 1, bottom - 1, selected ? 0xFF252422 : hover ? 0xFF55534C : 0xFF383A3B);
			g.fill(x + 1, y + 1, right - 1, y + 2, selected ? 0xFFFFCE68 : 0xFF636566);
		}
	}

	protected final void addLine(Component label) {
		var row = new Button(0, 0, 310, 20, label, b -> {}, b -> b.get()) {
			@Override
			protected void extractContents(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float tick) {
				FitText.draw(g, label, getX() + 4, getY(), getWidth() - 8, 0xFFE0E0E0, true);
			}
		};
		row.active = false;
		list.addBig(row);
	}
}
