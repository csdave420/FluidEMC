package io.github.csdave420.fluidemc;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.List;
import moze_intel.projecte.api.event.EMCRemapEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

@Mod(FluidEmc.MODID)
public class FluidEmc {

	public static final String MODID = "fluidemc";
	public static final Logger LOGGER = LogUtils.getLogger();

	private static final ResourceLocation PROJECTE_TAB = new ResourceLocation("projecte", "projecte");

	public FluidEmc() {
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		Registration.register(modBus);
		Network.register();
		modBus.addListener(this::addToCreativeTabs);
		modBus.addListener(this::onConfigReload);
		ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);

		//Fluid values are worked out from item values, so forget them whenever those can have changed
		MinecraftForge.EVENT_BUS.addListener((EMCRemapEvent event) -> FluidValues.clearCache());
		MinecraftForge.EVENT_BUS.addListener(this::onTagsUpdated);
		MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> FluidEmcCommand.register(event.getDispatcher()));
	}

	private void onTagsUpdated(TagsUpdatedEvent event) {
		FluidValues.clearCache();
		//This happens when a world is loaded and after /reload
		if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
			try {
				CustomValues.load();
			} catch (IOException e) {
				LOGGER.error("Could not read {}, so the fluid values from before are kept", CustomValues.FILE_NAME, e);
				MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
				if (server != null) {
					for (ServerPlayer player : server.getPlayerList().getPlayers()) {
						if (player.hasPermissions(Commands.LEVEL_GAMEMASTERS)) {
							player.sendSystemMessage(FluidEmcCommand.badFile(e.getMessage()).withStyle(ChatFormatting.RED));
						}
					}
				}
			}
		}
	}

	private void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS || event.getTabKey().location().equals(PROJECTE_TAB)) {
			for (RegistryObject<BlockItem> item : List.of(Registration.FLUID_TRANSMUTER_ITEM, Registration.FLUID_TABLE_ITEM, Registration.FLUID_LINK_ITEM)) {
				//Forge takes our blocks away while playing on a server that doesn't have this mod. Adding them anyway would break the whole tab.
				if (item.isPresent()) {
					event.accept(item);
				}
			}
		}
	}

	private void onConfigReload(ModConfigEvent event) {
		if (event.getConfig().getSpec() == Config.SPEC) {
			FluidValues.clearCache();
		}
	}

	public static ResourceLocation rl(String path) {
		return new ResourceLocation(MODID, path);
	}
}
