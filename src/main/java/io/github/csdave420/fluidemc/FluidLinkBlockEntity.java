package io.github.csdave420.fluidemc;

import java.math.BigInteger;
import java.util.UUID;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Looks like a tank to pipes, but is directly connected to the EMC in the owner's transmutation tablet. Taking out the chosen fluid buys it, and putting in any
 * fluid sells it.
 */
public class FluidLinkBlockEntity extends BlockEntity implements MenuProvider {

	private static final String NBT_OUTPUT = "Output";
	private static final String NBT_SELL = "SellIncoming";
	private static final String NBT_REMAINDER = "Remainder";
	private static final String NBT_OWNER = "Owner";
	private static final String NBT_OWNER_NAME = "OwnerName";

	private static final BigInteger THOUSAND = BigInteger.valueOf(1_000);
	private static final int SYNC_INTERVAL = 5;

	private final IFluidHandler handler = new Handler();
	private LazyOptional<IFluidHandler> fluidCapability = LazyOptional.of(() -> handler);

	private Fluid output = Fluids.EMPTY;
	private boolean sellIncoming = true;
	/**
	 * Thousandths of an EMC that belong to the owner, but are too little to put in the tablet. Always less than a whole EMC.
	 */
	private int remainder;
	@Nullable
	private UUID owner;
	private String ownerName = "";

	private boolean emcChanged;
	private long limitedTick = -1;
	private int bought;
	private int sold;

	public FluidLinkBlockEntity(BlockPos pos, BlockState state) {
		super(Registration.FLUID_LINK_BE.get(), pos, state);
	}

	static void serverTick(Level level, BlockPos pos, BlockState state, FluidLinkBlockEntity link) {
		//Pipes can move fluid many times per tick, so don't tell the player about every single time
		if (link.emcChanged && level.getGameTime() % SYNC_INTERVAL == 0) {
			link.emcChanged = false;
			Account account = link.getAccount();
			if (account != null) {
				account.knowledge().syncEmc(account.player());
			}
		}
	}

	private record Account(ServerPlayer player, IKnowledgeProvider knowledge) {
	}

	/**
	 * @return Null if the owner is offline or dead. ProjectE can't change their EMC then.
	 */
	@Nullable
	private Account getAccount() {
		if (owner == null || level == null || level.getServer() == null) {
			return null;
		}
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
		if (player == null) {
			return null;
		}
		return player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).resolve().map(knowledge -> new Account(player, knowledge)).orElse(null);
	}

	/**
	 * @return How many mB of the chosen fluid the owner can afford right now
	 */
	private int getAffordable(@Nullable Account account) {
		if (account == null || output == Fluids.EMPTY) {
			return 0;
		}
		long cost = FluidValues.costPerBucket(output);
		if (cost <= 0 || !FluidKnowledge.knows(account.player(), account.knowledge(), output)) {
			return 0;
		}
		BigInteger thousandths = account.knowledge().getEmc().multiply(THOUSAND).add(BigInteger.valueOf(remainder));
		return thousandths.divide(BigInteger.valueOf(cost)).min(BigInteger.valueOf(Integer.MAX_VALUE)).intValue();
	}

	private void buy(Account account, int amount) {
		BigInteger missing = BigInteger.valueOf(amount).multiply(BigInteger.valueOf(FluidValues.costPerBucket(output))).subtract(BigInteger.valueOf(remainder));
		if (missing.signum() <= 0) {
			remainder = missing.negate().intValue();
		} else {
			//Pay in whole EMC and keep the change for the next time
			BigInteger price = missing.add(THOUSAND.subtract(BigInteger.ONE)).divide(THOUSAND);
			remainder = price.multiply(THOUSAND).subtract(missing).intValue();
			account.knowledge().setEmc(account.knowledge().getEmc().subtract(price));
			emcChanged = true;
		}
		saveLater();
	}

	private void sell(Account account, Fluid fluid, int amount) {
		BigInteger[] earned = BigInteger.valueOf(amount).multiply(BigInteger.valueOf(FluidValues.perBucket(fluid))).add(BigInteger.valueOf(remainder))
				.divideAndRemainder(THOUSAND);
		remainder = earned[1].intValue();
		if (earned[0].signum() > 0) {
			account.knowledge().setEmc(account.knowledge().getEmc().add(earned[0]));
			emcChanged = true;
		}
		FluidKnowledge.learn(account.player(), account.knowledge(), fluid);
		saveLater();
	}

	private void saveLater() {
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	private static int limit(int amount, int used) {
		int rate = Config.LINK_RATE.get();
		return rate == 0 ? amount : Math.min(amount, Math.max(0, rate - used));
	}

	private void resetLimits() {
		long tick = level == null ? 0 : level.getGameTime();
		if (tick != limitedTick) {
			limitedTick = tick;
			bought = 0;
			sold = 0;
		}
	}

	public Fluid getOutput() {
		return output;
	}

	void setOutput(Fluid fluid) {
		if (output != fluid) {
			output = fluid;
			setChanged();
			if (level != null && !level.isClientSide) {
				BlockState state = getBlockState().setValue(FluidLinkBlock.LIT, output != Fluids.EMPTY);
				level.setBlock(worldPosition, state, Block.UPDATE_ALL);
				level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
			}
		}
	}

	/**
	 * Learns the fluid if needed and starts sending it out
	 *
	 * @return False if the fluid can't be bought
	 */
	boolean teach(ServerPlayer player, Fluid fluid) {
		if (FluidValues.costPerBucket(fluid) <= 0) {
			return false;
		}
		return player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).map(knowledge -> {
			FluidKnowledge.learn(player, knowledge, fluid);
			if (!FluidKnowledge.knows(player, knowledge, fluid)) {
				return false;
			}
			setOutput(fluid);
			return true;
		}).orElse(false);
	}

	boolean isSellIncoming() {
		return sellIncoming;
	}

	void toggleSellIncoming() {
		sellIncoming = !sellIncoming;
		setChanged();
	}

	IFluidHandler getHandler() {
		return handler;
	}

	String getOwnerName() {
		return ownerName;
	}

	void setOwner(ServerPlayer player) {
		owner = player.getUUID();
		ownerName = player.getGameProfile().getName();
		setChanged();
	}

	/**
	 * @return Whether the link belongs to the player. A link that was not placed by a player belongs to the first one that uses it.
	 */
	boolean claim(ServerPlayer player) {
		if (owner == null) {
			setOwner(player);
		}
		return player.getUUID().equals(owner);
	}

	@Override
	protected void saveAdditional(@NotNull CompoundTag tag) {
		super.saveAdditional(tag);
		saveOutput(tag);
		tag.putBoolean(NBT_SELL, sellIncoming);
		tag.putInt(NBT_REMAINDER, remainder);
		if (owner != null) {
			tag.putUUID(NBT_OWNER, owner);
			tag.putString(NBT_OWNER_NAME, ownerName);
		}
	}

	private void saveOutput(CompoundTag tag) {
		ResourceLocation id = ForgeRegistries.FLUIDS.getKey(output);
		if (id != null) {
			tag.putString(NBT_OUTPUT, id.toString());
		}
	}

	@Override
	public void load(@NotNull CompoundTag tag) {
		super.load(tag);
		ResourceLocation id = ResourceLocation.tryParse(tag.getString(NBT_OUTPUT));
		Fluid fluid = id == null ? null : ForgeRegistries.FLUIDS.getValue(id);
		output = fluid == null ? Fluids.EMPTY : fluid;
		sellIncoming = !tag.contains(NBT_SELL) || tag.getBoolean(NBT_SELL);
		remainder = Mth.clamp(tag.getInt(NBT_REMAINDER), 0, 999);
		owner = tag.hasUUID(NBT_OWNER) ? tag.getUUID(NBT_OWNER) : null;
		ownerName = tag.getString(NBT_OWNER_NAME);
	}

	/**
	 * Other players only need to know which fluid to show
	 */
	@NotNull
	@Override
	public CompoundTag getUpdateTag() {
		CompoundTag tag = new CompoundTag();
		saveOutput(tag);
		return tag;
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@NotNull
	@Override
	public Component getDisplayName() {
		return Component.translatable("block.fluidemc.fluid_link");
	}

	@Override
	public AbstractContainerMenu createMenu(int windowId, @NotNull Inventory inventory, @NotNull Player player) {
		return new FluidLinkMenu(windowId, inventory, this);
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
		fluidCapability = LazyOptional.of(() -> handler);
	}

	/**
	 * Two tanks, so that pipes which look for free space before inserting don't mistake the fluid that can be bought for a full tank
	 */
	private class Handler implements IFluidHandler {

		private static final int OUTPUT_TANK = 0;

		@Override
		public int getTanks() {
			return 2;
		}

		@NotNull
		@Override
		public FluidStack getFluidInTank(int tank) {
			int affordable = tank == OUTPUT_TANK ? getAffordable(getAccount()) : 0;
			return affordable == 0 ? FluidStack.EMPTY : new FluidStack(output, affordable);
		}

		@Override
		public int getTankCapacity(int tank) {
			return Integer.MAX_VALUE;
		}

		@Override
		public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
			return tank != OUTPUT_TANK && sellIncoming && FluidValues.hasValue(stack);
		}

		@Override
		public int fill(FluidStack resource, FluidAction action) {
			if (!sellIncoming || !FluidValues.hasValue(resource)) {
				return 0;
			}
			resetLimits();
			int amount = limit(resource.getAmount(), sold);
			Account account = amount <= 0 ? null : getAccount();
			if (account == null) {
				return 0;
			}
			if (action.execute()) {
				sell(account, resource.getFluid(), amount);
				sold += amount;
			}
			return amount;
		}

		@NotNull
		@Override
		public FluidStack drain(FluidStack resource, FluidAction action) {
			if (output == Fluids.EMPTY || resource.isEmpty() || !resource.isFluidEqual(new FluidStack(output, 1))) {
				return FluidStack.EMPTY;
			}
			return drain(resource.getAmount(), action);
		}

		@NotNull
		@Override
		public FluidStack drain(int maxDrain, FluidAction action) {
			resetLimits();
			Account account = getAccount();
			int amount = Math.min(limit(maxDrain, bought), getAffordable(account));
			if (account == null || amount <= 0) {
				return FluidStack.EMPTY;
			}
			FluidStack drained = new FluidStack(output, amount);
			if (action.execute()) {
				buy(account, amount);
				bought += amount;
			}
			return drained;
		}
	}
}
