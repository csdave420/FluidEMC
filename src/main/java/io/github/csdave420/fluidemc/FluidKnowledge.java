package io.github.csdave420.fluidemc;

import java.util.ArrayList;
import java.util.List;
import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.event.PlayerAttemptLearnEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Which fluids a player knows. Knowing a fluid means knowing its bucket in ProjectE, so everything that works with ProjectE's knowledge (the Tome of Knowledge,
 * shared team knowledge, ...) works for fluids as well. The few fluids without a bucket are remembered separately.
 */
final class FluidKnowledge {

	private static final String NBT_FLUIDS = FluidEmc.MODID + ":fluids";

	private FluidKnowledge() {
	}

	static boolean knows(ServerPlayer player, IKnowledgeProvider knowledge, Fluid fluid) {
		if (knowledge.hasFullKnowledge()) {
			return true;
		}
		Item bucket = fluid.getBucket();
		if (bucket == Items.AIR) {
			return withoutBucket(player).contains(name(fluid));
		}
		return knowledge.hasKnowledge(ItemInfo.fromItem(bucket));
	}

	/**
	 * @return Whether the player didn't know the fluid before
	 */
	static boolean learn(ServerPlayer player, IKnowledgeProvider knowledge, Fluid fluid) {
		if (knows(player, knowledge, fluid)) {
			return false;
		}
		Item bucket = fluid.getBucket();
		if (bucket == Items.AIR) {
			CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
			ListTag fluids = withoutBucket(player);
			fluids.add(name(fluid));
			persisted.put(NBT_FLUIDS, fluids);
			//Only this part is kept when the player dies
			player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
			return true;
		}
		ItemInfo info = ItemInfo.fromItem(bucket);
		if (MinecraftForge.EVENT_BUS.post(new PlayerAttemptLearnEvent(player, info, info)) || !knowledge.addKnowledge(info)) {
			return false;
		}
		knowledge.syncKnowledgeChange(player, info, true);
		return true;
	}

	/**
	 * @return Everything that can be bought by this player
	 */
	static List<Fluid> getAvailable(ServerPlayer player, IKnowledgeProvider knowledge) {
		List<Fluid> fluids = new ArrayList<>();
		for (Fluid fluid : ForgeRegistries.FLUIDS) {
			//Skip the flowing versions, those are never in a bucket or tank
			if (fluid.isSource(fluid.defaultFluidState()) && FluidValues.costPerBucket(fluid) > 0 && knows(player, knowledge, fluid)) {
				fluids.add(fluid);
			}
		}
		return fluids;
	}

	private static ListTag withoutBucket(ServerPlayer player) {
		return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(NBT_FLUIDS, Tag.TAG_STRING);
	}

	private static StringTag name(Fluid fluid) {
		ResourceLocation id = ForgeRegistries.FLUIDS.getKey(fluid);
		return StringTag.valueOf(String.valueOf(id));
	}
}
