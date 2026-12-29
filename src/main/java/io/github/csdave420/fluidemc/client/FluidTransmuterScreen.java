package io.github.csdave420.fluidemc.client;

import io.github.csdave420.fluidemc.FluidEmc;
import io.github.csdave420.fluidemc.FluidTransmuterMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;

public class FluidTransmuterScreen extends AbstractContainerScreen<FluidTransmuterMenu> {

	private static final ResourceLocation TEXTURE = FluidEmc.rl("textures/gui/fluid_transmuter.png");

	private static final int TANK_X = 9;
	private static final int TANK_Y = 21;
	private static final int TANK_WIDTH = 16;
	private static final int TANK_HEIGHT = 64;
	private static final int TEXT_X = 34;
	private static final int TEXT_WIDTH = 134;
	private static final int DARK = 0x404040;

	private Button linkButton;

	public FluidTransmuterScreen(FluidTransmuterMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = 176;
		imageHeight = 94;
	}

	@Override
	protected void init() {
		super.init();
		titleLabelX = (imageWidth - font.width(title)) / 2;
		linkButton = addRenderableWidget(Button.builder(Component.empty(), button -> toggleLink())
				.bounds(leftPos + TEXT_X - 1, topPos + 66, TEXT_WIDTH + 1, 20)
				.build());
		linkButton.active = menu.isOwner();
		linkButton.setTooltip(Tooltip.create(getLinkTooltip()));
		updateButton();
	}

	private void toggleLink() {
		if (minecraft != null && minecraft.gameMode != null) {
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId, FluidTransmuterMenu.BUTTON_TOGGLE_LINK);
		}
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		updateButton();
	}

	private void updateButton() {
		linkButton.setMessage(Component.translatable(menu.isLinked() ? "gui.fluidemc.link_on" : "gui.fluidemc.link_off"));
	}

	private Component getLinkTooltip() {
		if (menu.getOwnerName().isEmpty()) {
			return Component.translatable("gui.fluidemc.link.no_owner");
		} else if (menu.isOwner()) {
			return Component.translatable("gui.fluidemc.link.owner");
		}
		return Component.translatable("gui.fluidemc.link.other", menu.getOwnerName());
	}

	@Override
	public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics);
		super.render(graphics, mouseX, mouseY, partialTick);
		if (isHovering(TANK_X, TANK_Y, TANK_WIDTH, TANK_HEIGHT, mouseX, mouseY)) {
			FluidStack fluid = menu.getFluid();
			Component name = fluid.isEmpty() ? Component.translatable("gui.fluidemc.empty") : fluid.getDisplayName();
			Component amount = Component.translatable("gui.fluidemc.tank", format(fluid.getAmount()), format(menu.getCapacity()));
			graphics.renderComponentTooltip(font, List.of(name, amount), mouseX, mouseY);
		}
	}

	@Override
	protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
		renderFluid(graphics, menu.getFluid());
		//Tick marks go on top of the fluid
		graphics.blit(TEXTURE, leftPos + TANK_X, topPos + TANK_Y, imageWidth, 0, TANK_WIDTH, TANK_HEIGHT);
	}

	private void renderFluid(GuiGraphics graphics, FluidStack fluid) {
		if (!fluid.isEmpty()) {
			int height = (int) Math.min(TANK_HEIGHT, Math.max(1, (long) TANK_HEIGHT * fluid.getAmount() / menu.getCapacity()));
			FluidRendering.draw(graphics, fluid, leftPos + TANK_X, topPos + TANK_Y + TANK_HEIGHT - height, TANK_WIDTH, height);
		}
	}

	@Override
	protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.drawString(font, title, titleLabelX, titleLabelY, DARK, false);
		FluidStack fluid = menu.getFluid();
		if (fluid.isEmpty()) {
			graphics.drawString(font, Component.translatable("gui.fluidemc.empty"), TEXT_X, 23, DARK, false);
		} else {
			graphics.drawString(font, font.plainSubstrByWidth(fluid.getDisplayName().getString(), TEXT_WIDTH), TEXT_X, 23, DARK, false);
			graphics.drawString(font, Component.translatable("gui.fluidemc.per_bucket", format(menu.getEmcPerBucket())), TEXT_X, 36, DARK, false);
		}
		graphics.drawString(font, Component.translatable("gui.fluidemc.stored", format(menu.getStoredEmc())), TEXT_X, 49, DARK, false);
	}

	private static String format(long number) {
		return String.format("%,d", number);
	}
}
