package io.github.csdave420.fluidemc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;

final class FluidRendering {

	private FluidRendering() {
	}

	/**
	 * Fills the area with the fluid's texture, tiled from the bottom up
	 */
	static void draw(GuiGraphics graphics, FluidStack fluid, int x, int y, int width, int height) {
		IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
		ResourceLocation texture = extensions.getStillTexture(fluid);
		if (texture == null) {
			return;
		}
		TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
		int tint = extensions.getTintColor(fluid);
		float red = (tint >> 16 & 0xFF) / 255F;
		float green = (tint >> 8 & 0xFF) / 255F;
		float blue = (tint & 0xFF) / 255F;
		graphics.enableScissor(x, y, x + width, y + height);
		for (int tileX = 0; tileX < width; tileX += 16) {
			for (int tileY = 16; tileY < height + 16; tileY += 16) {
				graphics.blit(x + tileX, y + height - tileY, 0, 16, 16, sprite, red, green, blue, 1);
			}
		}
		graphics.disableScissor();
	}
}
