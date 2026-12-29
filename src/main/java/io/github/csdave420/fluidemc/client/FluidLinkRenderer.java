package io.github.csdave420.fluidemc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.csdave420.fluidemc.FluidLinkBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Shows the chosen fluid behind the windows of the Fluid EMC Link
 */
public class FluidLinkRenderer implements BlockEntityRenderer<FluidLinkBlockEntity> {

	private static final float WINDOW_START = 3 / 16F;
	private static final float WINDOW_END = 13 / 16F;
	/**
	 * Just in front of the dark core of the model, which starts one pixel in
	 */
	private static final float DEPTH = 0.95F / 16F;

	@Override
	public void render(@NotNull FluidLinkBlockEntity link, float partialTick, @NotNull PoseStack pose, @NotNull MultiBufferSource buffers, int light, int overlay) {
		if (link.getOutput() == Fluids.EMPTY) {
			return;
		}
		FluidStack fluid = new FluidStack(link.getOutput(), 1_000);
		IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(link.getOutput());
		ResourceLocation texture = extensions.getStillTexture(fluid);
		if (texture == null) {
			return;
		}
		TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
		int tint = extensions.getTintColor(fluid);
		VertexConsumer buffer = buffers.getBuffer(Sheets.translucentCullBlockSheet());
		for (Direction side : Direction.values()) {
			pose.pushPose();
			//Turn the side so that it faces up, which only leaves one case to draw
			pose.translate(0.5, 0.5, 0.5);
			pose.mulPose(side.getRotation());
			pose.translate(-0.5, -0.5, -0.5);
			Matrix4f matrix = pose.last().pose();
			Vector3f normal = side.step();
			vertex(buffer, matrix, normal, sprite, tint, light, WINDOW_START, WINDOW_START);
			vertex(buffer, matrix, normal, sprite, tint, light, WINDOW_START, WINDOW_END);
			vertex(buffer, matrix, normal, sprite, tint, light, WINDOW_END, WINDOW_END);
			vertex(buffer, matrix, normal, sprite, tint, light, WINDOW_END, WINDOW_START);
			pose.popPose();
		}
	}

	private static void vertex(VertexConsumer buffer, Matrix4f matrix, Vector3f normal, TextureAtlasSprite sprite, int tint, int light, float x, float z) {
		buffer.vertex(matrix, x, 1 - DEPTH, z)
				.color(tint >> 16 & 0xFF, tint >> 8 & 0xFF, tint & 0xFF, 0xFF)
				.uv(sprite.getU(x * 16), sprite.getV(z * 16))
				.overlayCoords(OverlayTexture.NO_OVERLAY)
				.uv2(light)
				.normal(normal.x(), normal.y(), normal.z())
				.endVertex();
	}
}
