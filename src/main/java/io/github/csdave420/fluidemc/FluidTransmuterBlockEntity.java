package io.github.csdave420.fluidemc;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import moze_intel.projecte.api.block_entity.BaseEmcBlockEntity;
import moze_intel.projecte.api.capabilities.PECapabilities;
import moze_intel.projecte.api.capabilities.block_entity.IEmcStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Burns the fluid in its tank into EMC. The EMC goes to touching relays, condensers and other EMC blocks first, and what they don't take goes into the
 * transmutation tablet of whoever placed the machine.
 */
public class FluidTransmuterBlockEntity extends BaseEmcBlockEntity implements MenuProvider {

	static final String NBT_TANK = "Tank";
	private static final String NBT_REMAINDER = "Remainder";
	private static final String NBT_OWNER = "Owner";
	private static final String NBT_OWNER_NAME = "OwnerName";
	private static final String NBT_LINKED = "Linked";

	private static final long MAX_STORED_EMC = 1_000_000_000_000L;
	/**
	 * The machine stays lit this long after it last did something, so a slow trickle of fluid doesn't make it flicker
	 */
	private static final int LIT_TICKS = 20;

	private final FluidTank tank = new FluidTank(Config.TANK_CAPACITY.get(), FluidValues::hasValue) {
		@Override
		protected void onContentsChanged() {
			setChanged();
		}
	};
	private LazyOptional<IFluidHandler> fluidCapability = LazyOptional.of(() -> new FillOnly(tank));

	/**
	 * Thousandths of an EMC left over from the last conversion, so small amounts of cheap fluids aren't rounded away
	 */
	private int remainder;
	private int litTicks;
	@Nullable
	private UUID owner;
	private String ownerName = "";
	private boolean linked = true;

	public FluidTransmuterBlockEntity(BlockPos pos, BlockState state) {
		super(Registration.FLUID_TRANSMUTER_BE.get(), pos, state);
		setMaximumEMC(MAX_STORED_EMC);
	}

	static void serverTick(Level level, BlockPos pos, BlockState state, FluidTransmuterBlockEntity transmuter) {
		if (transmuter.convertFluid()) {
			transmuter.litTicks = LIT_TICKS;
		} else if (transmuter.litTicks > 0) {
			transmuter.litTicks--;
		}
		transmuter.sendToNeighbors(level);
		if (transmuter.linked && level.getGameTime() % 20 == 0) {
			transmuter.sendToOwner(level);
		}
		boolean lit = transmuter.litTicks > 0;
		if (state.getValue(FluidTransmuterBlock.LIT) != lit) {
			level.setBlock(pos, state.setValue(FluidTransmuterBlock.LIT, lit), Block.UPDATE_ALL);
		}
	}

	private boolean convertFluid() {
		if (tank.isEmpty()) {
			return false;
		}
		long perBucket = FluidValues.perBucket(tank.getFluid().getFluid());
		long room = getNeededEmc();
		if (perBucket <= 0 || room <= 0) {
			return false;
		}
		//Never burn more than there is room for
		long fits = (room * 1_000 + 999 - remainder) / perBucket;
		int amount = (int) Math.min(fits, Math.min(Config.CONVERSION_RATE.get(), tank.getFluidAmount()));
		if (amount <= 0) {
			return false;
		}
		long total = remainder + amount * perBucket;
		remainder = (int) (total % 1_000);
		forceInsertEmc(total / 1_000, EmcAction.EXECUTE);
		tank.drain(amount, FluidAction.EXECUTE);
		return true;
	}

	private void sendToNeighbors(Level level) {
		if (getStoredEmc() <= 0) {
			return;
		}
		List<IEmcStorage> targets = new ArrayList<>();
		for (Direction side : Direction.values()) {
			BlockPos neighborPos = worldPosition.relative(side);
			if (level.isLoaded(neighborPos)) {
				BlockEntity neighbor = level.getBlockEntity(neighborPos);
				if (neighbor != null) {
					neighbor.getCapability(PECapabilities.EMC_STORAGE_CAPABILITY, side.getOpposite())
							.filter(storage -> storage.insertEmc(1, EmcAction.SIMULATE) > 0)
							.ifPresent(targets::add);
				}
			}
		}
		for (int i = 0; i < targets.size(); i++) {
			//Split what is left evenly over the targets that are left
			int targetsLeft = targets.size() - i;
			long share = (getStoredEmc() + targetsLeft - 1) / targetsLeft;
			if (share <= 0) {
				return;
			}
			long accepted = targets.get(i).insertEmc(share, EmcAction.EXECUTE);
			if (accepted > 0) {
				forceExtractEmc(accepted, EmcAction.EXECUTE);
			}
		}
	}

	private void sendToOwner(Level level) {
		if (owner == null || getStoredEmc() <= 0 || level.getServer() == null) {
			return;
		}
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
		if (player == null) {
			//ProjectE can't change the tablet of a player who is offline. The EMC waits in here until they are back.
			return;
		}
		player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).ifPresent(knowledge -> {
			long sent = forceExtractEmc(getStoredEmc(), EmcAction.EXECUTE);
			knowledge.setEmc(knowledge.getEmc().add(BigInteger.valueOf(sent)));
			knowledge.syncEmc(player);
		});
	}

	@Override
	protected boolean canAcceptEmc() {
		//This makes EMC, it isn't a battery
		return false;
	}

	@Override
	protected void storedEmcChanged() {
		//Only the tank matters for comparators, so there is no need to update neighbors every time EMC moves
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	public FluidTank getTank() {
		return tank;
	}

	public boolean isLinked() {
		return linked;
	}

	public boolean isOwner(Player player) {
		return player.getUUID().equals(owner);
	}

	void setOwner(ServerPlayer player) {
		owner = player.getUUID();
		ownerName = player.getGameProfile().getName();
		setChanged();
	}

	void toggleLinked() {
		linked = !linked;
		setChanged();
	}

	int getComparatorSignal() {
		if (tank.isEmpty()) {
			return 0;
		}
		return 1 + Mth.floor(14F * tank.getFluidAmount() / tank.getCapacity());
	}

	boolean hasContents() {
		return !tank.isEmpty() || getStoredEmc() > 0;
	}

	/**
	 * Saves only what is inside of the machine and not who it belongs to
	 */
	CompoundTag saveContents(CompoundTag tag) {
		tag.putLong("EMC", getStoredEmc());
		tag.put(NBT_TANK, tank.writeToNBT(new CompoundTag()));
		tag.putInt(NBT_REMAINDER, remainder);
		return tag;
	}

	@Override
	protected void saveAdditional(@NotNull CompoundTag tag) {
		super.saveAdditional(tag);
		saveContents(tag);
		if (owner != null) {
			tag.putUUID(NBT_OWNER, owner);
			tag.putString(NBT_OWNER_NAME, ownerName);
		}
		tag.putBoolean(NBT_LINKED, linked);
	}

	@Override
	public void load(@NotNull CompoundTag tag) {
		super.load(tag);
		tank.readFromNBT(tag.getCompound(NBT_TANK));
		remainder = Mth.clamp(tag.getInt(NBT_REMAINDER), 0, 999);
		owner = tag.hasUUID(NBT_OWNER) ? tag.getUUID(NBT_OWNER) : null;
		ownerName = tag.getString(NBT_OWNER_NAME);
		linked = !tag.contains(NBT_LINKED) || tag.getBoolean(NBT_LINKED);
	}

	@NotNull
	@Override
	public Component getDisplayName() {
		return Component.translatable("block.fluidemc.fluid_transmuter");
	}

	void writeMenuData(FriendlyByteBuf buf, Player viewer) {
		buf.writeBlockPos(worldPosition);
		buf.writeUtf(ownerName);
		buf.writeBoolean(isOwner(viewer));
	}

	@Override
	public AbstractContainerMenu createMenu(int windowId, @NotNull Inventory inventory, @NotNull Player player) {
		return new FluidTransmuterMenu(windowId, this, ownerName, isOwner(player));
	}

	@NotNull
	@Override
	public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
		if (cap == ForgeCapabilities.FLUID_HANDLER && !isRemoved()) {
			return fluidCapability.cast();
		}
		return super.getCapability(cap, side);
	}

	@Override
	public void invalidateCaps() {
		super.invalidateCaps();
		fluidCapability.invalidate();
	}

	@Override
	public void reviveCaps() {
		super.reviveCaps();
		fluidCapability = LazyOptional.of(() -> new FillOnly(tank));
	}

	/**
	 * What pipes see: they can put fluid in, but can't pull it back out and send it in circles
	 */
	private record FillOnly(FluidTank tank) implements IFluidHandler {

		@Override
		public int getTanks() {
			return tank.getTanks();
		}

		@NotNull
		@Override
		public FluidStack getFluidInTank(int index) {
			return tank.getFluidInTank(index);
		}

		@Override
		public int getTankCapacity(int index) {
			return tank.getTankCapacity(index);
		}

		@Override
		public boolean isFluidValid(int index, @NotNull FluidStack stack) {
			return tank.isFluidValid(index, stack);
		}

		@Override
		public int fill(FluidStack resource, FluidAction action) {
			return tank.fill(resource, action);
		}

		@NotNull
		@Override
		public FluidStack drain(FluidStack resource, FluidAction action) {
			return FluidStack.EMPTY;
		}

		@NotNull
		@Override
		public FluidStack drain(int maxDrain, FluidAction action) {
			return FluidStack.EMPTY;
		}
	}
}
