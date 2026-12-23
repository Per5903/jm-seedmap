package ru.per.jmseedmap.map;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Keep a reloadable copy of a generated icon or map tile. The manager owns the GPU texture. */
public final class TileTexture extends TextureProvider2d {
	private final int width, height;
	private final int[] pixels;

	private TileTexture(NativeImage image) {
		width = image.getWidth();
		height = image.getHeight();
		pixels = image.getPixels();
	}

	public static void register(Identifier id, NativeImage image) {
		Minecraft.getInstance().getTextureManager().registerProvider(id, new TileTexture(image));
	}

	@Override
	public TextureContents prepareState(ResourceManager resources, Identifier id) {
		var image = new NativeImage(width, height, false);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) image.setPixel(x, y, pixels[y * width + x]);
		}
		return new TextureContents(image, null);
	}
}
