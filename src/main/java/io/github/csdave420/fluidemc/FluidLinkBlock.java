package io.github.csdave420.fluidemc;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings("deprecation")
public class FluidLinkBlock extends BaseEntityBlock {

	/**
	 * Whether a fluid has been chosen
	 */
	public static final BooleanProperty LIT = BlockStateProperties.LIT;

	public FluidLinkBlock(Properties properties) {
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
		return new FluidLinkBlockEntity(pos, state);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
		return level.isClientSide ? null : createTickerHelper(type, Registration.FLUID_LINK_BE.get(), FluidLinkBlockEntity::serverTick);
	}

	@Override
	public void setPlacedBy(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state, @Nullable LivingEntity placer, @NotNull ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (placer instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof FluidLinkBlockEntity link) {
			link.setOwner(player);
		}
	}

	@NotNull
	@Override
	public InteractionResult use(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull InteractionHand hand,
			@NotNull BlockHitResult hit) {
		if (level.isClientSide) {
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof FluidLinkBlockEntity link) {
			if (!link.claim(serverPlayer)) {
				tell(player, Component.translatable("message.fluidemc.link.not_yours", link.getOwnerName()), ChatFormatting.RED);
			} else if (!useContainer(serverPlayer, hand, link)) {
				NetworkHooks.openScreen(serverPlayer, link);
			}
		}
		return InteractionResult.CONSUME;
	}

	/**
	 * @return Whether the held item was a container that did something
	 */
	private static boolean useContainer(ServerPlayer player, InteractionHand hand, FluidLinkBlockEntity link) {
		ItemStack held = player.getItemInHand(hand);
		if (!FluidUtil.getFluidHandler(held).isPresent()) {
			return false;
		}
		FluidStack contained = FluidUtil.getFluidContained(held).orElse(FluidStack.EMPTY);
		if (!contained.isEmpty() && link.getOutput() == Fluids.EMPTY) {
			//Same as with an EMC Link, the first thing it is shown is what it sends out
			if (link.teach(player, contained.getFluid())) {
				tell(player, Component.translatable("message.fluidemc.link.output_set", contained.getDisplayName()), ChatFormatting.GREEN);
			} else {
				tell(player, Component.translatable("message.fluidemc.no_value", contained.getDisplayName()), ChatFormatting.RED);
			}
			return true;
		}
		if (FluidUtil.interactWithFluidHandler(player, hand, link.getHandler())) {
			return true;
		}
		if (!contained.isEmpty() && !FluidValues.hasValue(contained)) {
			tell(player, Component.translatable("message.fluidemc.no_value", contained.getDisplayName()), ChatFormatting.RED);
			return true;
		}
		return false;
	}

	private static void tell(Player player, MutableComponent message, ChatFormatting color) {
		player.displayClientMessage(message.withStyle(color), true);
	}

	@Override
	public void appendHoverText(@NotNull ItemStack stack, @Nullable BlockGetter level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
		super.appendHoverText(stack, level, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.fluidemc.fluid_link").withStyle(ChatFormatting.GRAY));
	}
}
