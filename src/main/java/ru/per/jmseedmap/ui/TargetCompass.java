package ru.per.jmseedmap.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import ru.per.jmseedmap.SeedMapConfig;
import ru.per.jmseedmap.core.SeedMap;

final class TargetCompass {
	static void draw(GuiGraphicsExtractor g, Minecraft mc) {
		var player = mc.player;
		var pin = SeedMap.get().navigation();
		if (player == null || !SeedMapConfig.get().compass || mc.gui.screen() != null || pin == null
				|| !pin.dimensionKey().equals(player.level().dimension())) return;
		double dx = pin.x() + 0.5 - player.getX(), dz = pin.z() + 0.5 - player.getZ();
		boolean gate = pin.key().startsWith("travel|");
		var label = pin.key().startsWith("travel|plan|") ? Component.translatable("jm_seedmap.tunnel.hud", pin.name(), Math.round(Math.hypot(dx, dz)))
			: Component.translatable(gate ? "jm_seedmap.travel.gateDist" : "jm_seedmap.hud.distance", Math.round(Math.hypot(dx, dz)));
		int color = gate ? 0xFFE0B6FF : 0xFFFFDB7F;
		int width = Math.min(mc.font.width(label), g.guiWidth() - 24);
		int x = (g.guiWidth() - width - 13) / 2, y = g.guiHeight() - 76;
		g.fill(x - 4, y - 3, x + width + 17, y + 11, 0xA0101010);
		FitText.draw(g, label, x + 13, y - 6, width, color, false);
		g.pose().pushMatrix();
		g.pose().translate(x + 4f, y + 4f);
		g.pose().rotate((float) (Math.atan2(-dx, dz) - Math.toRadians(player.getYRot())));
		g.text(mc.font, "↑", -mc.font.width("↑") / 2, -4, color);
		g.pose().popMatrix();
	}
}
