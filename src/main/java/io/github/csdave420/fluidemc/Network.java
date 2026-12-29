package io.github.csdave420.fluidemc;

import io.github.csdave420.fluidemc.client.FluidListScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Network {

	private static final String VERSION = "2";
	//Players with this mod can still join servers without it
	private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(FluidEmc.rl("main"), () -> VERSION,
			NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

	private Network() {
	}

	static void register() {
		CHANNEL.messageBuilder(FluidList.class, 0, NetworkDirection.PLAY_TO_CLIENT)
				.encoder(FluidList::encode)
				.decoder(FluidList::decode)
				.consumerMainThread(FluidList::handle)
				.add();
		CHANNEL.messageBuilder(FillContainer.class, 1, NetworkDirection.PLAY_TO_SERVER)
				.encoder(FillContainer::encode)
				.decoder(FillContainer::decode)
				.consumerMainThread(FillContainer::handle)
				.add();
		CHANNEL.messageBuilder(SelectFluid.class, 2, NetworkDirection.PLAY_TO_SERVER)
				.encoder(SelectFluid::encode)
				.decoder(SelectFluid::decode)
				.consumerMainThread(SelectFluid::handle)
				.add();
	}

	static void sendToPlayer(ServerPlayer player, FluidList message) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
	}

	public static void sendToServer(Object message) {
		CHANNEL.sendToServer(message);
	}

	/**
	 * One fluid that can be bought, with its EMC per bucket
	 */
	public record Entry(Fluid fluid, long cost, long sellValue) {
	}

	/**
	 * Tells a player what they can buy in the menu they have open
	 *
	 * @param learned The fluid that was just learned, or the empty fluid
	 */
	public record FluidList(int windowId, List<Entry> entries, Fluid learned) {

		private void encode(FriendlyByteBuf buf) {
			buf.writeVarInt(windowId);
			buf.writeVarInt(entries.size());
			for (Entry entry : entries) {
				buf.writeVarInt(BuiltInRegistries.FLUID.getId(entry.fluid()));
				buf.writeVarLong(entry.cost());
				buf.writeVarLong(entry.sellValue());
			}
			buf.writeVarInt(BuiltInRegistries.FLUID.getId(learned));
		}

		private static FluidList decode(FriendlyByteBuf buf) {
			int windowId = buf.readVarInt();
			int size = buf.readVarInt();
			List<Entry> entries = new ArrayList<>();
			for (int i = 0; i < size; i++) {
				entries.add(new Entry(BuiltInRegistries.FLUID.byId(buf.readVarInt()), buf.readVarLong(), buf.readVarLong()));
			}
			return new FluidList(windowId, entries, BuiltInRegistries.FLUID.byId(buf.readVarInt()));
		}

		private void handle(Supplier<NetworkEvent.Context> context) {
			FluidListScreen.receive(this);
		}
	}

	/**
	 * Asks the server to fill the container on the cursor, or else the one in the fill slot
	 *
	 * @param all Whether to go through the whole stack
	 */
	public record FillContainer(int windowId, Fluid fluid, boolean all) {

		private void encode(FriendlyByteBuf buf) {
			buf.writeVarInt(windowId);
			buf.writeVarInt(BuiltInRegistries.FLUID.getId(fluid));
			buf.writeBoolean(all);
		}

		private static FillContainer decode(FriendlyByteBuf buf) {
			return new FillContainer(buf.readVarInt(), BuiltInRegistries.FLUID.byId(buf.readVarInt()), buf.readBoolean());
		}

		private void handle(Supplier<NetworkEvent.Context> context) {
			ServerPlayer player = context.get().getSender();
			if (player != null && fluid != Fluids.EMPTY && player.containerMenu instanceof FluidTableMenu menu && menu.containerId == windowId && menu.stillValid(player)) {
				menu.fill(player, fluid, all);
			}
		}
	}

	/**
	 * Asks the server to change what the open Fluid EMC Link sends out
	 */
	public record SelectFluid(int windowId, Fluid fluid) {

		private void encode(FriendlyByteBuf buf) {
			buf.writeVarInt(windowId);
			buf.writeVarInt(BuiltInRegistries.FLUID.getId(fluid));
		}

		private static SelectFluid decode(FriendlyByteBuf buf) {
			return new SelectFluid(buf.readVarInt(), BuiltInRegistries.FLUID.byId(buf.readVarInt()));
		}

		private void handle(Supplier<NetworkEvent.Context> context) {
			ServerPlayer player = context.get().getSender();
			if (player != null && player.containerMenu instanceof FluidLinkMenu menu && menu.containerId == windowId && menu.stillValid(player)) {
				menu.select(player, fluid);
			}
		}
	}
}
