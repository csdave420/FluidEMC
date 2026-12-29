package io.github.csdave420.fluidemc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * /fluidemc, to change what fluids are worth while playing
 */
final class FluidEmcCommand {

	private static final int MAX_LISTED = 50;

	private static final DynamicCommandExceptionType UNKNOWN_FLUID = new DynamicCommandExceptionType(id -> Component.translatable("commands.fluidemc.unknown_fluid", id));
	private static final DynamicCommandExceptionType BAD_FILE = new DynamicCommandExceptionType(FluidEmcCommand::badFile);
	private static final SimpleCommandExceptionType NOTHING_HELD = new SimpleCommandExceptionType(Component.translatable("commands.fluidemc.nothing_held"));

	private static final SuggestionProvider<CommandSourceStack> FLUIDS = (context, builder) -> SharedSuggestionProvider.suggestResource(
			ForgeRegistries.FLUIDS.getValues().stream()
					.filter(fluid -> fluid != Fluids.EMPTY && fluid.isSource(fluid.defaultFluidState()))
					.map(FluidEmcCommand::id), builder);
	private static final SuggestionProvider<CommandSourceStack> CHANGED_FLUIDS = (context, builder) -> SharedSuggestionProvider.suggestResource(
			CustomValues.all().keySet().stream()
					.filter(key -> !key.startsWith("#"))
					.map(ResourceLocation::new), builder);

	private FluidEmcCommand() {
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(FluidEmc.MODID)
				.then(Commands.literal("set")
						.requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("hand")
								.then(Commands.argument("emc", LongArgumentType.longArg(0, FluidValues.MAX_PER_BUCKET))
										.executes(context -> set(context, heldFluid(context)))))
						.then(Commands.argument("fluid", ResourceLocationArgument.id())
								.suggests(FLUIDS)
								.then(Commands.argument("emc", LongArgumentType.longArg(0, FluidValues.MAX_PER_BUCKET))
										.executes(context -> set(context, fluid(context))))))
				.then(Commands.literal("remove")
						.requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("hand")
								.executes(context -> remove(context, heldFluid(context))))
						.then(Commands.argument("fluid", ResourceLocationArgument.id())
								.suggests(CHANGED_FLUIDS)
								.executes(context -> remove(context, fluid(context)))))
				.then(Commands.literal("get")
						.then(Commands.literal("hand")
								.executes(context -> get(context, heldFluid(context))))
						.then(Commands.argument("fluid", ResourceLocationArgument.id())
								.suggests(FLUIDS)
								.executes(context -> get(context, fluid(context)))))
				.then(Commands.literal("list")
						.requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.executes(FluidEmcCommand::list)));
	}

	private static int set(CommandContext<CommandSourceStack> context, Fluid fluid) throws CommandSyntaxException {
		long emc = LongArgumentType.getLong(context, "emc");
		change(context, fluid, emc);
		context.getSource().sendSuccess(() -> emc == 0 ? Component.translatable("commands.fluidemc.set.zero", name(fluid))
				: Component.translatable("commands.fluidemc.set", name(fluid), format(emc)), true);
		long cost = FluidValues.costPerBucket(fluid);
		long automatic = FluidValues.automatic(fluid, true);
		if (cost > 0 && cost < automatic) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.fluidemc.set.too_cheap", format(automatic)).withStyle(ChatFormatting.YELLOW), false);
		}
		return 1;
	}

	private static int remove(CommandContext<CommandSourceStack> context, Fluid fluid) throws CommandSyntaxException {
		if (change(context, fluid, null) == null) {
			context.getSource().sendFailure(Component.translatable("commands.fluidemc.remove.none", name(fluid)));
			return 0;
		}
		long value = FluidValues.perBucket(fluid);
		context.getSource().sendSuccess(() -> value == 0 ? Component.translatable("commands.fluidemc.remove.zero", name(fluid))
				: Component.translatable("commands.fluidemc.remove", name(fluid), format(value)), true);
		return 1;
	}

	private static int get(CommandContext<CommandSourceStack> context, Fluid fluid) {
		long value = FluidValues.perBucket(fluid);
		long cost = FluidValues.costPerBucket(fluid);
		Component sells = value == 0 ? Component.translatable("gui.fluidemc.table.not_sellable") : Component.translatable("gui.fluidemc.table.sell_value", format(value));
		Component costs = cost == 0 ? Component.translatable("commands.fluidemc.get.not_buyable") : Component.translatable("gui.fluidemc.table.cost", format(cost));
		context.getSource().sendSuccess(() -> Component.translatable("commands.fluidemc.get", name(fluid), id(fluid).toString(), sells, costs), false);
		return 1;
	}

	private static int list(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		try {
			CustomValues.load();
		} catch (IOException e) {
			throw BAD_FILE.create(e.getMessage());
		}
		Map<String, Long> values = CustomValues.all();
		CommandSourceStack source = context.getSource();
		if (values.isEmpty()) {
			source.sendSuccess(() -> Component.translatable("commands.fluidemc.list.empty"), false);
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.fluidemc.list", values.size()), false);
		values.entrySet().stream().limit(MAX_LISTED).forEach(entry ->
				source.sendSuccess(() -> Component.translatable("commands.fluidemc.list.entry", entry.getKey(), format(entry.getValue())), false));
		if (values.size() > MAX_LISTED) {
			source.sendSuccess(() -> Component.translatable("commands.fluidemc.list.more", values.size() - MAX_LISTED, CustomValues.FILE_NAME), false);
		}
		return values.size();
	}

	@Nullable
	private static Long change(CommandContext<CommandSourceStack> context, Fluid fluid, @Nullable Long value) throws CommandSyntaxException {
		Long previous;
		try {
			previous = CustomValues.set(id(fluid).toString(), value);
		} catch (IOException e) {
			FluidEmc.LOGGER.error("Could not change {}", CustomValues.FILE_NAME, e);
			throw BAD_FILE.create(e.getMessage());
		}
		FluidListMenu.refreshAll(context.getSource().getServer());
		return previous;
	}

	static MutableComponent badFile(Object reason) {
		return Component.translatable("commands.fluidemc.bad_file", CustomValues.FILE_NAME, reason);
	}

	private static Fluid fluid(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ResourceLocation id = ResourceLocationArgument.getId(context, "fluid");
		Fluid fluid = ForgeRegistries.FLUIDS.getValue(id);
		if (fluid == null || fluid == Fluids.EMPTY) {
			throw UNKNOWN_FLUID.create(id);
		}
		return source(fluid);
	}

	private static Fluid heldFluid(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ItemStack held = context.getSource().getPlayerOrException().getMainHandItem();
		return source(FluidUtil.getFluidContained(held).filter(stack -> !stack.isEmpty()).orElseThrow(NOTHING_HELD::create).getFluid());
	}

	/**
	 * Only the source version of a fluid is ever in a bucket or tank
	 */
	private static Fluid source(Fluid fluid) {
		return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
	}

	private static ResourceLocation id(Fluid fluid) {
		return ForgeRegistries.FLUIDS.getKey(fluid);
	}

	private static Component name(Fluid fluid) {
		return new FluidStack(fluid, 1_000).getDisplayName();
	}

	private static String format(long emc) {
		return String.format(Locale.ROOT, "%,d", emc);
	}
}
