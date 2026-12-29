package io.github.csdave420.fluidemc;

import java.math.BigInteger;
import java.util.function.Consumer;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.NotNull;

public class FluidTableMenu extends FluidListMenu {

	public static final int SELL_SLOT = 0;
	public static final int FILL_SLOT = 1;
	private static final int OWN_SLOTS = 2;

	private static final BigInteger THOUSAND = BigInteger.valueOf(1_000);
	/**
	 * Some tanks add this to what they already hold, so stay well below the highest int
	 */
	private static final int MAX_FILL = 1_000_000_000;
	private static final int MAX_STEPS = 4_096;

	private final ContainerLevelAccess access;
	private final Container containers = new SimpleContainer(OWN_SLOTS) {
		@Override
		public void setChanged() {
			super.setChanged();
			sellSlotChanged = true;
		}
	};
	private boolean sellSlotChanged;

	/**
	 * Client side
	 */
	FluidTableMenu(int windowId, Inventory inventory) {
		this(windowId, inventory, ContainerLevelAccess.NULL);
	}

	FluidTableMenu(int windowId, Inventory inventory, ContainerLevelAccess access) {
		super(Registration.FLUID_TABLE_MENU.get(), windowId, inventory.player);
		this.access = access;
		addSlot(new Slot(containers, SELL_SLOT, 9, 111) {
			@Override
			public boolean mayPlace(@NotNull ItemStack stack) {
				return FluidUtil.getFluidContained(stack).isPresent();
			}
		});
		addSlot(new Slot(containers, FILL_SLOT, 100, 111) {
			@Override
			public boolean mayPlace(@NotNull ItemStack stack) {
				return isFluidContainer(stack);
			}
		});
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				addSlot(new Slot(inventory, 9 + row * 9 + column, 9 + column * 18, 142 + row * 18));
			}
		}
		for (int column = 0; column < 9; column++) {
			addSlot(new Slot(inventory, column, 9 + column * 18, 200));
		}
	}

	public static boolean isFluidContainer(ItemStack stack) {
		return !stack.isEmpty() && FluidUtil.getFluidHandler(ItemHandlerHelper.copyStackWithSize(stack, 1)).isPresent();
	}

	@Override
	protected void update(ServerPlayer player, IKnowledgeProvider knowledge) {
		if (sellSlotChanged) {
			sell(player, knowledge);
			//Selling changes the slot as well, but there is nothing new to sell in it
			sellSlotChanged = false;
		}
	}

	/**
	 * Learns the fluids in the sell slot, and turns them into EMC if they are worth any
	 */
	private void sell(ServerPlayer player, IKnowledgeProvider knowledge) {
		int count = containers.getItem(SELL_SLOT).getCount();
		for (int i = 0; i < count; i++) {
			ItemStack stack = containers.getItem(SELL_SLOT);
			ItemStack single = ItemHandlerHelper.copyStackWithSize(stack, 1);
			IFluidHandlerItem handler = FluidUtil.getFluidHandler(single).resolve().orElse(null);
			if (handler == null) {
				return;
			}
			BigInteger earned = null;
			//Some containers hold more than one fluid, and some only let go of a part of it at once
			for (int step = 0; step < MAX_STEPS; step++) {
				FluidStack inside = handler.drain(Integer.MAX_VALUE, FluidAction.SIMULATE);
				if (inside.isEmpty()) {
					break;
				}
				Fluid fluid = inside.getFluid();
				if (FluidKnowledge.learn(player, knowledge, fluid)) {
					onLearned(fluid);
				}
				long value = FluidValues.perBucket(fluid);
				if (value <= 0) {
					break;
				}
				long before = getContents(handler);
				FluidStack drained = handler.drain(inside.copy(), FluidAction.EXECUTE);
				if (drained.isEmpty()) {
					break;
				}
				BigInteger emc = BigInteger.valueOf(drained.getAmount()).multiply(BigInteger.valueOf(value)).divide(THOUSAND);
				earned = earned == null ? emc : earned.add(emc);
				if (getContents(handler) >= before) {
					//Endless, like a creative tank
					break;
				}
			}
			if (earned == null || !replaceOne(stack, handler.getContainer(), result -> {
				//Make room for the next one if we can
				containers.setItem(SELL_SLOT, !result.isEmpty() && hasRoomFor(result) && player.getInventory().add(result) ? ItemStack.EMPTY : result);
			})) {
				return;
			}
			knowledge.setEmc(knowledge.getEmc().add(earned));
			knowledge.syncEmc(player);
		}
	}

	private static long getContents(IFluidHandlerItem handler) {
		long contents = 0;
		for (int tank = 0; tank < handler.getTanks(); tank++) {
			contents += handler.getFluidInTank(tank).getAmount();
		}
		return contents;
	}

	void fill(ServerPlayer player, Fluid fluid, boolean all) {
		player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).ifPresent(knowledge -> {
			long cost = FluidValues.costPerBucket(fluid);
			if (cost > 0 && fluid.isSource(fluid.defaultFluidState()) && FluidKnowledge.knows(player, knowledge, fluid)) {
				for (int i = 0; i < (all ? 64 : 1); i++) {
					if (!fillOne(player, knowledge, fluid, BigInteger.valueOf(cost))) {
						break;
					}
				}
			}
		});
	}

	private boolean fillOne(ServerPlayer player, IKnowledgeProvider knowledge, Fluid fluid, BigInteger cost) {
		boolean onCursor = isFluidContainer(getCarried());
		ItemStack stack = onCursor ? getCarried() : containers.getItem(FILL_SLOT);
		if (stack.isEmpty()) {
			return false;
		}
		//Only this copy is filled at first, so nothing has happened yet if we stop before the end
		ItemStack single = ItemHandlerHelper.copyStackWithSize(stack, 1);
		IFluidHandlerItem handler = FluidUtil.getFluidHandler(single).resolve().orElse(null);
		if (handler == null) {
			return false;
		}
		BigInteger emc = knowledge.getEmc();
		int affordable = emc.multiply(THOUSAND).divide(cost).min(BigInteger.valueOf(MAX_FILL)).intValue();
		int total = 0;
		//Some tanks only accept a part of it at once
		for (int step = 0; step < MAX_STEPS && total < affordable; step++) {
			int filled = handler.fill(new FluidStack(fluid, affordable - total), FluidAction.EXECUTE);
			if (filled <= 0) {
				break;
			}
			total += filled;
		}
		if (total <= 0 || total > affordable) {
			return false;
		}
		//Round up, so that small amounts are never free
		BigInteger price = BigInteger.valueOf(total).multiply(cost).add(THOUSAND.subtract(BigInteger.ONE)).divide(THOUSAND);
		if (!replaceOne(stack, handler.getContainer(), onCursor ? this::setCarried : result -> containers.setItem(FILL_SLOT, result))) {
			return false;
		}
		knowledge.setEmc(emc.subtract(price));
		knowledge.syncEmc(player);
		return true;
	}

	/**
	 * Swaps one item of the stack for the result. The result takes the place of the last one, and all others go to the inventory.
	 *
	 * @return False if there is no room, in which case nothing changed
	 */
	private boolean replaceOne(ItemStack stack, ItemStack result, Consumer<ItemStack> lastOne) {
		if (stack.getCount() == 1) {
			lastOne.accept(result);
			return true;
		}
		if (!result.isEmpty()) {
			if (!hasRoomFor(result)) {
				return false;
			}
			player.getInventory().add(result);
		}
		stack.shrink(1);
		return true;
	}

	private boolean hasRoomFor(ItemStack stack) {
		Inventory inventory = player.getInventory();
		return inventory.getFreeSlot() != -1 || inventory.getSlotWithRemainingSpace(stack) != -1;
	}

	@NotNull
	@Override
	public ItemStack quickMoveStack(@NotNull Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack original = stack.copy();
		int inventoryEnd = slots.size();
		int hotbarStart = inventoryEnd - 9;
		if (index < OWN_SLOTS) {
			if (!moveItemStackTo(stack, OWN_SLOTS, inventoryEnd, true)) {
				return ItemStack.EMPTY;
			}
		} else if (!moveItemStackTo(stack, 0, OWN_SLOTS, false)) {
			//Not a fluid container, or no room for it. Move it between the hotbar and the rest of the inventory like everywhere else.
			boolean fromHotbar = index >= hotbarStart;
			if (!moveItemStackTo(stack, fromHotbar ? OWN_SLOTS : hotbarStart, fromHotbar ? hotbarStart : inventoryEnd, false)) {
				return ItemStack.EMPTY;
			}
		}
		if (stack.isEmpty()) {
			slot.set(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		if (stack.getCount() == original.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(player, stack);
		return original;
	}

	@Override
	public void removed(@NotNull Player player) {
		super.removed(player);
		if (!player.level().isClientSide) {
			clearContainer(player, containers);
		}
	}

	@Override
	public boolean stillValid(@NotNull Player player) {
		return stillValid(access, player, Registration.FLUID_TABLE.get());
	}
}
