package io.github.csdave420.fluidemc;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToLongFunction;
import moze_intel.projecte.api.proxy.IEMCProxy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Works out how much EMC a bucket (1000 mB) of any fluid is worth. ProjectE itself only keeps values for items.
 */
public final class FluidValues {

	/**
	 * Keeps (value per bucket) * (mB per tick) safely inside a long
	 */
	public static final long MAX_PER_BUCKET = 1_000_000_000_000L;

	private static final String MOLTEN = "molten_";
	private static final Map<Fluid, Long> SELL_CACHE = new ConcurrentHashMap<>();
	private static final Map<Fluid, Long> COST_CACHE = new ConcurrentHashMap<>();

	private FluidValues() {
	}

	public static void clearCache() {
		SELL_CACHE.clear();
		COST_CACHE.clear();
	}

	public static boolean hasValue(FluidStack stack) {
		return !stack.isEmpty() && perBucket(stack.getFluid()) > 0;
	}

	/**
	 * @return EMC that 1000 mB of the fluid is turned into, or zero if it isn't worth anything
	 */
	public static long perBucket(Fluid fluid) {
		return cached(SELL_CACHE, fluid, f -> calculate(f, false));
	}

	/**
	 * @return EMC that 1000 mB of the fluid costs in the Fluid Table, or zero if it can't be bought. Never less than {@link #perBucket(Fluid)}.
	 */
	public static long costPerBucket(Fluid fluid) {
		return cached(COST_CACHE, fluid, f -> {
			long sell = perBucket(f);
			if (sell > 0) {
				return Math.max(sell, calculate(f, true));
			}
			return isFree(f) ? 1 : Config.UNVALUED_COST.get();
		});
	}

	private static long cached(Map<Fluid, Long> cache, Fluid fluid, ToLongFunction<Fluid> calculation) {
		if (fluid == Fluids.EMPTY) {
			return 0;
		}
		Long cached = cache.get(fluid);
		if (cached == null) {
			cached = Math.max(0, Math.min(MAX_PER_BUCKET, calculation.applyAsLong(fluid)));
			cache.put(fluid, cached);
		}
		return cached;
	}

	/**
	 * @param buying Whether this is for buying the fluid. Everything that could go either way is then rounded up instead of down, so that buying a fluid,
	 *               turning it into something else and selling that doesn't make free EMC.
	 */
	private static long calculate(Fluid fluid, boolean buying) {
		long custom = custom(fluid);
		if (custom >= 0) {
			return custom;
		}
		long value = automatic(fluid, buying);
		return value > 0 ? value : Config.DEFAULT_VALUE.get();
	}

	/**
	 * @return What the fluid is worth going by the EMC of items, or zero if that is unknown
	 */
	static long automatic(Fluid fluid, boolean buying) {
		long value = fromBucket(fluid, buying);
		if (value <= 0 && Config.MOLTEN_MATERIALS.get()) {
			value = fromMoltenMaterial(fluid, buying);
		}
		return Math.max(0, value);
	}

	/**
	 * @return Whether ProjectE has a value for the full bucket, but it is no higher than the one of the empty bucket. That is how it treats water.
	 */
	private static boolean isFree(Fluid fluid) {
		Item bucket = fluid.getBucket();
		return bucket != Items.AIR && IEMCProxy.INSTANCE.hasValue(bucket) && fromBucket(fluid, true) <= 0;
	}

	private static long value(ItemStack stack, boolean buying) {
		//The sell value is lower when ProjectE's covalence loss is turned on
		return buying ? IEMCProxy.INSTANCE.getValue(stack) : IEMCProxy.INSTANCE.getSellValue(stack);
	}

	/**
	 * @return The value set with the command or in the config, or -1 if there is none. An exact fluid id wins over a tag, and the command wins over the config.
	 */
	private static long custom(Fluid fluid) {
		String id = String.valueOf(ForgeRegistries.FLUIDS.getKey(fluid));
		Map<String, Long> commandValues = CustomValues.all();
		Long exact = commandValues.get(id);
		if (exact != null) {
			return exact;
		}
		Map<String, Long> configValues = new LinkedHashMap<>();
		for (String entry : Config.FLUID_VALUES.get()) {
			int split = entry.lastIndexOf('=');
			configValues.putIfAbsent(CustomValues.normalizeKey(entry.substring(0, split).trim()), Long.parseLong(entry.substring(split + 1).trim()));
		}
		exact = configValues.get(id);
		if (exact != null) {
			return exact;
		}
		long fromTag = fromTag(fluid, commandValues);
		return fromTag >= 0 ? fromTag : fromTag(fluid, configValues);
	}

	private static long fromTag(Fluid fluid, Map<String, Long> values) {
		for (Map.Entry<String, Long> entry : values.entrySet()) {
			if (entry.getKey().startsWith("#")) {
				TagKey<Fluid> tag = FluidTags.create(new ResourceLocation(entry.getKey().substring(1)));
				if (ForgeRegistries.FLUIDS.tags().getTag(tag).contains(fluid)) {
					return entry.getValue();
				}
			}
		}
		return -1;
	}

	static boolean isValidEntry(Object entry) {
		if (!(entry instanceof String text)) {
			return false;
		}
		int split = text.lastIndexOf('=');
		if (split < 1) {
			return false;
		}
		if (CustomValues.normalizeKey(text.substring(0, split).trim()) == null) {
			return false;
		}
		try {
			long value = Long.parseLong(text.substring(split + 1).trim());
			return value >= 0 && value <= MAX_PER_BUCKET;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	/**
	 * A full bucket minus the empty bucket is what the fluid inside is worth. This is how lava ends up at ProjectE's own 64 EMC.
	 */
	private static long fromBucket(Fluid fluid, boolean buying) {
		Item bucket = fluid.getBucket();
		if (bucket == Items.AIR) {
			return 0;
		}
		ItemStack filled = new ItemStack(bucket);
		ItemStack empty = filled.getCraftingRemainingItem();
		if (empty.isEmpty()) {
			empty = new ItemStack(Items.BUCKET);
		}
		long emptyValue = value(empty, buying);
		if (emptyValue <= 0) {
			//Without a value for the container we can't tell which part of the EMC is the fluid
			return 0;
		}
		return value(filled, buying) - emptyValue;
	}

	private static long fromMoltenMaterial(Fluid fluid, boolean buying) {
		Set<String> materials = new LinkedHashSet<>();
		ForgeRegistries.FLUIDS.tags().getReverseTag(fluid).ifPresent(tags -> tags.getTagKeys()
				.map(TagKey::location)
				.filter(tag -> tag.getNamespace().equals("forge") && tag.getPath().startsWith(MOLTEN))
				.forEach(tag -> materials.add(tag.getPath().substring(MOLTEN.length()))));
		ResourceLocation id = ForgeRegistries.FLUIDS.getKey(fluid);
		if (id != null && id.getPath().startsWith(MOLTEN)) {
			materials.add(id.getPath().substring(MOLTEN.length()));
		}
		for (String material : materials) {
			int mbPerIngot = Config.MB_PER_INGOT.get();
			long ingot = valueOfTag("ingots/" + material, buying);
			if (ingot > 0) {
				return perBucket(ingot, mbPerIngot, buying);
			}
			long gem = valueOfTag("gems/" + material, buying);
			if (gem > 0) {
				//Mods don't agree on how much fluid makes a gem, so ask for enough to cover the smaller amount
				int mbPerGem = Config.MB_PER_GEM.get();
				return perBucket(gem, buying ? Math.min(mbPerGem, mbPerIngot) : mbPerGem, buying);
			}
		}
		return 0;
	}

	private static long perBucket(long itemValue, int mbPerItem, boolean buying) {
		long total = Math.min(itemValue, MAX_PER_BUCKET) * 1_000;
		return buying ? (total + mbPerItem - 1) / mbPerItem : total / mbPerItem;
	}

	/**
	 * @return The value of the cheapest item in the tag, or of the most expensive one when buying
	 */
	private static long valueOfTag(String path, boolean buying) {
		long result = 0;
		for (Item item : ForgeRegistries.ITEMS.tags().getTag(ItemTags.create(new ResourceLocation("forge", path)))) {
			long value = value(new ItemStack(item), buying);
			if (value > 0 && (result == 0 || (buying ? value > result : value < result))) {
				result = value;
			}
		}
		return result;
	}
}
