package io.github.csdave420.fluidemc.client;

import io.github.csdave420.fluidemc.FluidEmc;
import io.github.csdave420.fluidemc.Registration;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = FluidEmc.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FluidEmcClient {

	private FluidEmcClient() {
	}

	@SubscribeEvent
	public static void clientSetup(FMLClientSetupEvent event) {
		event.enqueueWork(() -> {
			MenuScreens.register(Registration.FLUID_TRANSMUTER_MENU.get(), FluidTransmuterScreen::new);
			MenuScreens.register(Registration.FLUID_TABLE_MENU.get(), FluidTableScreen::new);
			MenuScreens.register(Registration.FLUID_LINK_MENU.get(), FluidLinkScreen::new);
		});
	}

	@SubscribeEvent
	public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerBlockEntityRenderer(Registration.FLUID_LINK_BE.get(), context -> new FluidLinkRenderer());
	}
}
