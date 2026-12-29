package io.github.csdave420.fluidemc.client;

import io.github.csdave420.fluidemc.FluidEmc;
import io.github.csdave420.fluidemc.FluidTableMenu;
import io.github.csdave420.fluidemc.Network;
import java.math.BigInteger;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidUtil;
import org.jetbrains.annotations.NotNull;

public class FluidTableScreen extends FluidListScreen<FluidTableMenu> {

	private static final int STATUS_Y = 130;

	public FluidTableScreen(FluidTableMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, FluidEmc.rl("textures/gui/fluid_table.png"), 224);
	}

	@Override
	protected void onClicked(Listed fluid) {
		boolean onCursor = FluidTableMenu.isFluidContainer(menu.getCarried());
		if (!onCursor && !menu.getSlot(FluidTableMenu.FILL_SLOT).hasItem()) {
			showStatus(Component.translatable("gui.fluidemc.table.no_container"), RED);
		} else if (getEmc().compareTo(BigInteger.valueOf(fluid.entry().cost())) < 0) {
			showStatus(Component.translatable("gui.fluidemc.table.too_expensive"), RED);
		} else {
			Network.sendToServer(new Network.FillContainer(menu.containerId, fluid.entry().fluid(), hasShiftDown()));
			playClick();
		}
	}

	@Override
	protected void addHints(List<Component> tooltip) {
		tooltip.add(Component.translatable("gui.fluidemc.table.click").withStyle(ChatFormatting.DARK_GRAY));
		tooltip.add(Component.translatable("gui.fluidemc.table.shift_click").withStyle(ChatFormatting.DARK_GRAY));
	}

	@Override
	protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
		super.renderLabels(graphics, mouseX, mouseY);
		graphics.drawString(font, Component.translatable("gui.fluidemc.table.sell"), 30, 115, DARK, false);
		graphics.drawString(font, Component.translatable("gui.fluidemc.table.fill"), 121, 115, DARK, false);

		ItemStack selling = menu.getSlot(FluidTableMenu.SELL_SLOT).getItem();
		if (!renderStatus(graphics, STATUS_Y) && !selling.isEmpty()) {
			//Everything that can be sold is gone right away, so whatever is left can't be
			FluidUtil.getFluidContained(selling).ifPresent(fluid ->
					graphics.drawString(font, Component.translatable("gui.fluidemc.table.cant_sell", fluid.getDisplayName()), GRID_X, STATUS_Y, RED, false));
		}
	}
}
