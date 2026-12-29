package io.github.csdave420.fluidemc;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings("deprecation")
public class FluidTransmuterBlock extends BaseEntityBlock {

	public static final BooleanProperty LIT = BlockStateProperties.LIT;

	public FluidTransmuterBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LIT, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LIT);
	}

	@NotNull
	@Override
	public RenderShape getRenderShape(@NotNull BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
		return new FluidTransmuterBlockEntity(pos, state);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
		return level.isClientSide ? null : createTickerHelper(type, Registration.FLUID_TRANSMUTER_BE.get(), FluidTransmuterBlockEntity::serverTick);
	}

	@Override
	public void setPlacedBy(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state, @Nullable LivingEntity placer, @NotNull ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (placer instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof FluidTransmuterBlockEntity transmuter) {
			transmuter.setOwner(player);
		}
	}

	@NotNull
	@Override
	public InteractionResult use(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull InteractionHand hand,
			@NotNull BlockHitResult hit) {
		if (level.isClientSide) {
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof FluidTransmuterBlockEntity transmuter) {
			ItemStack held = player.getItemInHand(hand);
			if (FluidUtil.getFluidHandler(held).isPresent()) {
				if (FluidUtil.interactWithFluidHandler(player, hand, transmuter.getTank())) {
					return InteractionResult.CONSUME;
				}
				FluidStack contained = FluidUtil.getFluidContained(held).orElse(FluidStack.EMPTY);
				if (!contained.isEmpty() && !FluidValues.hasValue(contained)) {
					//Say why nothing happened instead of silently ignoring the bucket
					player.displayClientMessage(Component.translatable("message.fluidemc.no_value", contained.getDisplayName()).withStyle(ChatFormatting.RED), true);
					return InteractionResult.CONSUME;
				}
			}
			NetworkHooks.openScreen(serverPlayer, transmuter, buf -> transmuter.writeMenuData(buf, serverPlayer));
		}
		return InteractionResult.CONSUME;
	}

	@Override
	public boolean hasAnalogOutputSignal(@NotNull BlockState state) {
		return true;
	}

	@Override
	public int getAnalogOutputSignal(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos) {
		return level.getBlockEntity(pos) instanceof FluidTransmuterBlockEntity transmuter ? transmuter.getComparatorSignal() : 0;
	}

	/**
	 * Fluid and EMC that are still inside stay in the dropped item
	 */
	@NotNull
	@Override
	public List<ItemStack> getDrops(@NotNull BlockState state, @NotNull LootParams.Builder params) {
		List<ItemStack> drops = super.getDrops(state, params);
		if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof FluidTransmuterBlockEntity transmuter && transmuter.hasContents()) {
			for (ItemStack drop : drops) {
				if (drop.is(asItem())) {
					BlockItem.setBlockEntityData(drop, Registration.FLUID_TRANSMUTER_BE.get(), transmuter.saveContents(new CompoundTag()));
				}
			}
		}
		return drops;
	}

	@Override
	public void appendHoverText(@NotNull ItemStack stack, @Nullable BlockGetter level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
		super.appendHoverText(stack, level, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.fluidemc.fluid_transmuter").withStyle(ChatFormatting.GRAY));
		CompoundTag data = BlockItem.getBlockEntityData(stack);
		if (data != null) {
			FluidStack fluid = FluidStack.loadFluidStackFromNBT(data.getCompound(FluidTransmuterBlockEntity.NBT_TANK));
			if (!fluid.isEmpty()) {
				tooltip.add(Component.translatable("gui.fluidemc.fluid_amount", fluid.getDisplayName(), String.format("%,d", fluid.getAmount())).withStyle(ChatFormatting.AQUA));
			}
			long emc = data.getLong("EMC");
			if (emc > 0) {
				tooltip.add(Component.translatable("gui.fluidemc.stored", String.format("%,d", emc)).withStyle(ChatFormatting.YELLOW));
			}
		}
	}
}
