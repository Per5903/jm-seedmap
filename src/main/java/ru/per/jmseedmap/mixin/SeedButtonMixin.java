package ru.per.jmseedmap.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.per.jmseedmap.ui.SeedScreen;
import ru.per.jmseedmap.ui.FitText;
import ru.per.jmseedmap.ui.IconButton;
import ru.per.jmseedmap.ui.ToggleIconButton;

/** Keep vanilla controls, navigation, tooltips and narration. Fit long labels inside our screens. */
@Mixin(AbstractButton.class)
abstract class SeedButtonMixin {
	@Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
	private void seedmap$panel(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (Minecraft.getInstance().gui.screen() instanceof SeedScreen screen) {
			screen.drawControl(graphics, (AbstractButton) (Object) this);
			ci.cancel();
		}
	}

	@Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), cancellable = true)
	private void seedmap$fit(GuiGraphicsExtractor g, int x, int y, float tick, CallbackInfo ci) {
		var mc = Minecraft.getInstance();
		if (!(mc.gui.screen() instanceof SeedScreen screen)) return;
		var button = (AbstractButton) (Object) this;
		if (button instanceof IconButton || button instanceof ToggleIconButton || button.getHeight() != 20
				|| mc.font.width(button.getMessage()) <= button.getWidth() - 8) return;
		screen.drawControl(g, button);
		FitText.draw(g, button.getMessage(), button.getX() + 4, button.getY(), button.getWidth() - 8,
			button.active ? 0xFFFFFFFF : 0xFFAAAAAA, true);
		ci.cancel();
	}
}
