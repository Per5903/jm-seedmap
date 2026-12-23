package ru.per.jmseedmap.ui;

import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * A structure type switch: badge on the left (grey while off), the name in the middle and
 * the state on the right as a small switch, so the state stays visible whatever the name length.
 */
public final class ToggleIconButton extends Button {
	private static final int INDICATOR = 16;

	private final @org.jspecify.annotations.Nullable Function<Boolean, Identifier> icon;
	private final BooleanSupplier state;

	/** @param icon badge for "on" (true) or "off" (false) */
	public ToggleIconButton(@org.jspecify.annotations.Nullable Function<Boolean, Identifier> icon, int width, Component name, BooleanSupplier state, OnPress onPress) {
		super(0, 0, width, DEFAULT_HEIGHT, name, onPress, DEFAULT_NARRATION);
		this.icon = icon;
		this.state = state;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		extractDefaultSprite(graphics);
		boolean on = state.getAsBoolean();
		int start = getX() + 4;
		if (icon != null) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, icon.apply(on), start, getY() + 2, 0, 0, 16, 16, 16, 16, 16, 16);
			start += 20;
		}
		int left = getRight() - INDICATOR - 4;
		int top = getY() + 6;
		graphics.fill(left, top, left + INDICATOR, top + 8, on ? 0xFF458043 : 0xFF595959);
		int knob = left + (on ? 9 : 1);
		graphics.fill(knob, top + 1, knob + 6, top + 7, on ? 0xFFFFFFFF : 0xFFB0B0B0);
		FitText.draw(graphics, getMessage(), start, getY(), left - start - 3, on ? 0xFFFFFFFF : 0xFFAAAAAA, false);
	}

	@Override
	protected net.minecraft.network.chat.MutableComponent createNarrationMessage() {
		return super.createNarrationMessage().append(" ").append(Component.translatable(state.getAsBoolean() ? "options.on" : "options.off"));
	}
}
