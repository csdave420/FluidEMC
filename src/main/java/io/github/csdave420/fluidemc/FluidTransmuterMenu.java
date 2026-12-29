package io.github.csdave420.fluidemc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class FluidTransmuterMenu extends AbstractContainerMenu {

	public static final int BUTTON_TOGGLE_LINK = 0;

	private static final int FLUID = 0;
	private static final int AMOUNT = 1;
	private static final int CAPACITY = 2;
	private static final int PER_BUCKET = 3;
	private static final int STORED = 4;
	private static final int LINKED = 5;
	private static final int VALUES = 6;

	private final BlockPos pos;
	private final Level level;
	private final String ownerName;
	private final boolean owner;
	private final ContainerData data;
	@Nullable
	private final FluidTransmuterBlockEntity transmuter;

	/**
	 * Client side
	 */
	public FluidTransmuterMenu(int windowId, Inventory inventory, FriendlyByteBuf buf) {
		super(Registration.FLUID_TRANSMUTER_MENU.get(), windowId);
		this.transmuter = null;
		this.level = inventory.player.level();
		this.pos = buf.readBlockPos();
		this.ownerName = buf.readUtf();
		this.owner = buf.readBoolean();
		this.data = SplitData.receiver(VALUES);
		addDataSlots(data);
	}

	/**
	 * Server side
	 */
	FluidTransmuterMenu(int windowId, FluidTransmuterBlockEntity transmuter, String ownerName, boolean owner) {
		super(Registration.FLUID_TRANSMUTER_MENU.get(), windowId);
		this.transmuter = transmuter;
		this.level = transmuter.getLevel();
		this.pos = transmuter.getBlockPos();
		this.ownerName = ownerName;
		this.owner = owner;
		this.data = new SplitData(
				() -> BuiltInRegistries.FLUID.getId(transmuter.getTank().getFluid().getFluid()),
				() -> transmuter.getTank().getFluidAmount(),
				() -> transmuter.getTank().getCapacity(),
				() -> FluidValues.perBucket(transmuter.getTank().getFluid().getFluid()),
				transmuter::getStoredEmc,
				() -> transmuter.isLinked() ? 1 : 0
		);
		addDataSlots(data);
	}

	private long get(int value) {
		return SplitData.read(data, value);
	}

	public FluidStack getFluid() {
		int amount = (int) get(AMOUNT);
		if (amount <= 0) {
			return FluidStack.EMPTY;
		}
		Fluid fluid = BuiltInRegistries.FLUID.byId((int) get(FLUID));
		return new FluidStack(fluid, amount);
	}

	public int getCapacity() {
		return Math.max(1, (int) get(CAPACITY));
	}

	public long getEmcPerBucket() {
		return get(PER_BUCKET);
	}

	public long getStoredEmc() {
		return get(STORED);
	}

	public boolean isLinked() {
		return get(LINKED) != 0;
	}

	public String getOwnerName() {
		return ownerName;
	}

	/**
	 * @return Whether the player looking at this menu is the one that placed the machine
	 */
	public boolean isOwner() {
		return owner;
	}

	@Override
	public boolean clickMenuButton(@NotNull Player player, int button) {
		if (button == BUTTON_TOGGLE_LINK && transmuter != null && transmuter.isOwner(player)) {
			transmuter.toggleLinked();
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
		return level.getBlockState(pos).is(Registration.FLUID_TRANSMUTER.get()) && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
	}
}
