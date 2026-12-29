package io.github.csdave420.fluidemc.client;

import io.github.csdave420.fluidemc.FluidEmc;
import io.github.csdave420.fluidemc.FluidLinkMenu;
import io.github.csdave420.fluidemc.Network;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;

public class FluidLinkScreen extends FluidListScreen<FluidLinkMenu> {

	private static final int OUTPUT_X = 9;
	private static final int OUTPUT_Y = 111;
	private static final int TEXT_X = 31;
	private static final int TEXT_WIDTH = 155;

	private Button sellButton;

	public FluidLinkScreen(FluidLinkMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, FluidEmc.rl("textures/gui/fluid_link.png"), 162);
	}

	@Override
	protected void init() {
		super.init();
		sellButton = addRenderableWidget(Button.builder(Component.empty(), button -> toggleSell())
				.bounds(leftPos + 8, topPos + 134, 179, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.fluidemc.link.sell_info")))
				.build());
		updateButton();
	}

	private void toggleSell() {
		if (minecraft != null && minecraft.gameMode != null) {
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId, FluidLinkMenu.BUTTON_TOGGLE_SELL);
		}
	}

	private void updateButton() {
		sellButton.setMessage(Component.translatable(menu.isSellIncoming() ? "gui.fluidemc.link.sell_on" : "gui.fluidemc.link.sell_off"));
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		updateButton();
	}

	private boolean isOutputHovered(double mouseX, double mouseY) {
		return menu.getOutput() != Fluids.EMPTY && isHovering(OUTPUT_X, OUTPUT_Y, 16, 16, mouseX, mouseY);
	}

	private void select(Fluid fluid) {
		Network.sendToServer(new Network.SelectFluid(menu.containerId, fluid));
		playClick();
	}

	@Override
	protected void onClicked(Listed fluid) {
		select(fluid.entry().fluid());
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (isOutputHovered(mouseX, mouseY)) {
			select(Fluids.EMPTY);
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	protected boolean isSelected(Listed fluid) {
		return fluid.entry().fluid() == menu.getOutput();
	}

	@Override
	protected void addHints(List<Component> tooltip) {
		tooltip.add(Component.translatable("gui.fluidemc.link.click").withStyle(ChatFormatting.DARK_GRAY));
	}

	@Override
	public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		if (isOutputHovered(mouseX, mouseY)) {
			graphics.renderTooltip(font, Component.translatable("gui.fluidemc.link.clear"), mouseX, mouseY);
		}
	}

	@Override
	protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		super.renderBg(graphics, partialTick, mouseX, mouseY);
		if (menu.getOutput() != Fluids.EMPTY) {
			FluidRendering.draw(graphics, new FluidStack(menu.getOutput(), 1_000), leftPos + OUTPUT_X, topPos + OUTPUT_Y, 16, 16);
		}
	}

	@Override
	protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
		super.renderLabels(graphics, mouseX, mouseY);
		if (menu.getOutput() == Fluids.EMPTY) {
			graphics.drawString(font, Component.translatable("gui.fluidemc.link.nothing"), TEXT_X, 110, DARK, false);
			graphics.drawString(font, Component.translatable("gui.fluidemc.link.pick"), TEXT_X, 121, DARK, false);
		} else {
			String name = new FluidStack(menu.getOutput(), 1_000).getDisplayName().getString();
			graphics.drawString(font, Component.translatable("gui.fluidemc.link.output"), TEXT_X, 110, DARK, false);
			graphics.drawString(font, font.plainSubstrByWidth(name, TEXT_WIDTH), TEXT_X, 121, DARK, false);
		}
	}
}
