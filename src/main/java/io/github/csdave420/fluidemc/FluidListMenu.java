package io.github.csdave420.fluidemc;

import java.util.ArrayList;
import java.util.List;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * A menu that shows its player all the fluids they can buy
 */
public abstract class FluidListMenu extends AbstractContainerMenu {

	protected final Player player;
	private boolean listChanged = true;
	private Fluid learned = Fluids.EMPTY;

	protected FluidListMenu(MenuType<?> type, int windowId, Player player) {
		super(type, windowId);
		this.player = player;
	}

	@Override
	public void broadcastChanges() {
		if (player instanceof ServerPlayer serverPlayer && player.containerMenu == this) {
			serverPlayer.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).ifPresent(knowledge -> {
				update(serverPlayer, knowledge);
				if (listChanged) {
					listChanged = false;
					sendList(serverPlayer, knowledge);
				}
			});
		}
		super.broadcastChanges();
	}

	/**
	 * Called every tick on the server
	 */
	protected void update(ServerPlayer player, IKnowledgeProvider knowledge) {
	}

	protected void onLearned(Fluid fluid) {
		learned = fluid;
		listChanged = true;
	}

	/**
	 * Tells everyone who is looking at a list of fluids about new prices
	 */
	static void refreshAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.containerMenu instanceof FluidListMenu menu) {
				menu.listChanged = true;
			}
		}
	}

	private void sendList(ServerPlayer player, IKnowledgeProvider knowledge) {
		List<Network.Entry> entries = new ArrayList<>();
		for (Fluid fluid : FluidKnowledge.getAvailable(player, knowledge)) {
			entries.add(new Network.Entry(fluid, FluidValues.costPerBucket(fluid), FluidValues.perBucket(fluid)));
		}
		Network.sendToPlayer(player, new Network.FluidList(containerId, entries, learned));
		learned = Fluids.EMPTY;
	}
}
