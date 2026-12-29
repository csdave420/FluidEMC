package io.github.csdave420.fluidemc;

import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class Registration {

	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, FluidEmc.MODID);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, FluidEmc.MODID);
	private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, FluidEmc.MODID);
	private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, FluidEmc.MODID);

	public static final RegistryObject<FluidTransmuterBlock> FLUID_TRANSMUTER = BLOCKS.register("fluid_transmuter",
			() -> new FluidTransmuterBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BLACK)
					.requiresCorrectToolForDrops()
					.strength(5, 1_200)
					.sound(SoundType.STONE)
					.lightLevel(state -> state.getValue(FluidTransmuterBlock.LIT) ? 10 : 0)));

	public static final RegistryObject<BlockItem> FLUID_TRANSMUTER_ITEM = ITEMS.register("fluid_transmuter",
			() -> new BlockItem(FLUID_TRANSMUTER.get(), new Item.Properties()));

	public static final RegistryObject<FluidTableBlock> FLUID_TABLE = BLOCKS.register("fluid_table",
			() -> new FluidTableBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BLACK)
					.requiresCorrectToolForDrops()
					.strength(5, 1_200)
					.sound(SoundType.STONE)
					.lightLevel(state -> 7)
					.noOcclusion()));

	public static final RegistryObject<BlockItem> FLUID_TABLE_ITEM = ITEMS.register("fluid_table",
			() -> new BlockItem(FLUID_TABLE.get(), new Item.Properties()));

	public static final RegistryObject<FluidLinkBlock> FLUID_LINK = BLOCKS.register("fluid_link",
			() -> new FluidLinkBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BLACK)
					.requiresCorrectToolForDrops()
					.strength(5, 1_200)
					.sound(SoundType.STONE)
					.lightLevel(state -> state.getValue(FluidLinkBlock.LIT) ? 7 : 0)
					.noOcclusion()));

	public static final RegistryObject<BlockItem> FLUID_LINK_ITEM = ITEMS.register("fluid_link",
			() -> new BlockItem(FLUID_LINK.get(), new Item.Properties()));

	@SuppressWarnings("ConstantConditions")
	public static final RegistryObject<BlockEntityType<FluidLinkBlockEntity>> FLUID_LINK_BE = BLOCK_ENTITIES.register("fluid_link",
			() -> BlockEntityType.Builder.of(FluidLinkBlockEntity::new, FLUID_LINK.get()).build(null));

	@SuppressWarnings("ConstantConditions")
	public static final RegistryObject<BlockEntityType<FluidTransmuterBlockEntity>> FLUID_TRANSMUTER_BE = BLOCK_ENTITIES.register("fluid_transmuter",
			() -> BlockEntityType.Builder.of(FluidTransmuterBlockEntity::new, FLUID_TRANSMUTER.get()).build(null));

	public static final RegistryObject<MenuType<FluidTransmuterMenu>> FLUID_TRANSMUTER_MENU = MENUS.register("fluid_transmuter",
			() -> IForgeMenuType.create(FluidTransmuterMenu::new));

	public static final RegistryObject<MenuType<FluidTableMenu>> FLUID_TABLE_MENU = MENUS.register("fluid_table",
			() -> IForgeMenuType.create((windowId, inventory, buf) -> new FluidTableMenu(windowId, inventory)));

	public static final RegistryObject<MenuType<FluidLinkMenu>> FLUID_LINK_MENU = MENUS.register("fluid_link",
			() -> IForgeMenuType.create((windowId, inventory, buf) -> new FluidLinkMenu(windowId, inventory)));

	private Registration() {
	}

	static void register(IEventBus modBus) {
		BLOCKS.register(modBus);
		ITEMS.register(modBus);
		BLOCK_ENTITIES.register(modBus);
		MENUS.register(modBus);
	}
}
