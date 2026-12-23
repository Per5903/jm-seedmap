package ru.per.jmseedmap.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import ru.per.jmseedmap.SeedMapConfig;

public final class HudPositionScreen extends Screen {
	private final Screen parent;
	private final SeedMapConfig cfg = SeedMapConfig.get();
	private double dx, dy;
	private boolean dragging;

	public HudPositionScreen(Screen parent) {
		super(Component.translatable("jm_seedmap.drag"));
		this.parent = parent;
	}

	static int x(SeedMapConfig cfg, int sw, int w) {
		int space = Math.max(0, sw - w);
		return cfg.hudX >= 0 ? (int) Math.round(space * cfg.hudX)
			: Math.clamp(cfg.hudCorner.name().endsWith("LEFT") ? 6 : space - 6, 0, space);
	}

	static int y(SeedMapConfig cfg, int sh, int h) {
		int space = Math.max(0, sh - h);
		return cfg.hudY >= 0 ? (int) Math.round(space * cfg.hudY)
			: cfg.hudCorner.name().startsWith("TOP") ? Math.min(6, space) : space / 2;
	}

	private int boxWidth() {
		return Math.min(width - 1, 150 * cfg.hudScale / 100);
	}

	private int boxHeight() {
		return Math.min(height - 1, (4 + 18 * (cfg.hudTargetOnly ? 1 : cfg.hudCount)) * cfg.hudScale / 100);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		int w = boxWidth(), h = boxHeight(), left = x(cfg, width, w), top = y(cfg, height, h);
		g.fill(left, top, left + w, top + h, 0xB0000000);
		g.centeredText(font, "SeedMap HUD", left + w / 2, top + h / 2 - 4, 0xFFFFCC55);
		g.centeredText(font, title, width / 2, top < 24 ? height - 19 : 10, -1);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		dx = e.x() - x(cfg, width, boxWidth());
		dy = e.y() - y(cfg, height, boxHeight());
		dragging = e.button() == 0 && dx >= 0 && dx < boxWidth() && dy >= 0 && dy < boxHeight();
		return dragging;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double xDelta, double yDelta) {
		if (!dragging || e.button() != 0) return false;
		cfg.hudX = Math.clamp((e.x() - dx) / (width - boxWidth()), 0, 1);
		cfg.hudY = Math.clamp((e.y() - dy) / (height - boxHeight()), 0, 1);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		dragging = false;
		return true;
	}

	@Override
	public void onClose() {
		SeedMapConfig.save();
		net.minecraft.client.Minecraft.getInstance().gui.setScreen(parent);
	}
}
