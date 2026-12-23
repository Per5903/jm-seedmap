package ru.per.jmseedmap.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** A button with a structure badge on the left. */
public final class IconButton extends Button {
	private final Identifier icon;
	private final Component label;
	private final Component detail;

	public IconButton(Identifier icon, int width, Component message, OnPress onPress) {
		this(icon, width, message, Component.empty(), onPress);
	}

	public IconButton(Identifier icon, int width, Component label, Component detail, OnPress onPress) {
		super(0, 0, width, DEFAULT_HEIGHT, Component.empty().append(label).append(" ").append(detail), onPress, DEFAULT_NARRATION);
		this.label = label;
		this.detail = detail;
		this.icon = icon;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		extractDefaultSprite(graphics);
		int size = 16;
		graphics.blit(RenderPipelines.GUI_TEXTURED, icon, getX() + 3, getY() + 2, 0, 0, 16, 16, size, size, size, size);
		var font = net.minecraft.client.Minecraft.getInstance().font;
		int detailWidth = Math.min(font.width(detail), getWidth() / 2);
		int right = getRight() - 6 - detailWidth;
		FitText.draw(graphics, detail, right, getY(), detailWidth, 0xFFCCCCCC, false);
		FitText.draw(graphics, label, getX() + 23, getY(), right - getX() - 27, 0xFFFFFFFF, false);
	}
}
