package io.github.csdave420.fluidemc;

import moze_intel.projecte.api.capabilities.PECapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class FluidLinkMenu extends FluidListMenu {

	public static final int BUTTON_TOGGLE_SELL = 0;

	private static final int OUTPUT = 0;
	private static final int SELL = 1;
	private static final int VALUES = 2;

	private final ContainerData data;
	@Nullable
	private final FluidLinkBlockEntity link;

	/**
	 * Client side
	 */
	FluidLinkMenu(int windowId, Inventory inventory) {
		super(Registration.FLUID_LINK_MENU.get(), windowId, inventory.player);
		this.link = null;
		this.data = SplitData.receiver(VALUES);
		addDataSlots(data);
	}

	/**
	 * Server side
	 */
	FluidLinkMenu(int windowId, Inventory inventory, FluidLinkBlockEntity link) {
		super(Registration.FLUID_LINK_MENU.get(), windowId, inventory.player);
		this.link = link;
		this.data = new SplitData(
				() -> BuiltInRegistries.FLUID.getId(link.getOutput()),
				() -> link.isSellIncoming() ? 1 : 0
		);
		addDataSlots(data);
	}

	public Fluid getOutput() {
		return BuiltInRegistries.FLUID.byId((int) SplitData.read(data, OUTPUT));
	}

	public boolean isSellIncoming() {
		return SplitData.read(data, SELL) != 0;
	}

	/**
	 * @param fluid The fluid to send out, or the empty one to stop
	 */
	void select(ServerPlayer player, Fluid fluid) {
		if (link == null || !link.claim(player)) {
			return;
		}
		if (fluid == Fluids.EMPTY) {
			link.setOutput(fluid);
			return;
		}
		player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).ifPresent(knowledge -> {
			if (fluid.isSource(fluid.defaultFluidState()) && FluidValues.costPerBucket(fluid) > 0 && FluidKnowledge.knows(player, knowledge, fluid)) {
				link.setOutput(fluid);
			}
		});
	}

	@Override
	public boolean clickMenuButton(@NotNull Player player, int button) {
		if (button == BUTTON_TOGGLE_SELL && link != null && player instanceof ServerPlayer serverPlayer && link.claim(serverPlayer)) {
			link.toggleSellIncoming();
			return true;
		}
		return false;
	}

	@NotNull
	@Override
	public ItemStack quickMoveStack(@NotNull Player player, int slot) {
		//There are no slots
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(@NotNull Player player) {
		if (link == null) {
			return true;
		}
		BlockPos pos = link.getBlockPos();
		return !link.isRemoved() && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
	}
}
