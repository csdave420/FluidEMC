package io.github.csdave420.fluidemc;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {

	public static final ForgeConfigSpec SPEC;

	public static final ForgeConfigSpec.IntValue CONVERSION_RATE;
	public static final ForgeConfigSpec.IntValue TANK_CAPACITY;
	public static final ForgeConfigSpec.ConfigValue<List<? extends String>> FLUID_VALUES;
	public static final ForgeConfigSpec.LongValue DEFAULT_VALUE;
	public static final ForgeConfigSpec.BooleanValue MOLTEN_MATERIALS;
	public static final ForgeConfigSpec.IntValue MB_PER_INGOT;
	public static final ForgeConfigSpec.IntValue MB_PER_GEM;
	public static final ForgeConfigSpec.LongValue UNVALUED_COST;
	public static final ForgeConfigSpec.IntValue LINK_RATE;

	static {
		ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

		builder.push("machine");
		CONVERSION_RATE = builder
				.comment("How many mB of fluid one Fluid Transmuter turns into EMC every tick. There are 20 ticks in a second and 1000 mB in a bucket.")
				.defineInRange("conversionRate", 100, 1, 1_000_000);
		TANK_CAPACITY = builder
				.comment("How many mB of fluid one Fluid Transmuter can hold. Placed machines pick up a change when their chunk is loaded again.")
				.defineInRange("tankCapacity", 16_000, 1_000, 1_000_000_000);
		builder.pop();

		builder.push("values");
		FLUID_VALUES = builder
				.comment("Your own EMC values, per bucket (1000 mB). These always win over the automatic values.",
						"Use a fluid id or a fluid tag, for example:",
						"  fluidValues = [\"minecraft:water=1\", \"mekanism:hydrogen=200\", \"#forge:crude_oil=500\"]",
						"Set a fluid to 0 to stop it from being turned into EMC.",
						"Close the game before you edit this file. To change values while playing, use /fluidemc set. Those are kept in fluidemc_values.json and win over these.")
				.defineListAllowEmpty("fluidValues", List.of(), FluidValues::isValidEntry);
		DEFAULT_VALUE = builder
				.comment("EMC per bucket for every fluid that has no other value. 0 means those fluids are refused.")
				.defineInRange("defaultValue", 0L, 0L, FluidValues.MAX_PER_BUCKET);
		MOLTEN_MATERIALS = builder
				.comment("Work out values for molten metals and gems (such as the ones from Tinkers' Construct) from the EMC of their ingot or gem.")
				.define("moltenMaterials", true);
		MB_PER_INGOT = builder
				.comment("How many mB of molten metal make one ingot. Tinkers' Construct uses 90. If this is lower than what your mods use, melting ingots makes free EMC.")
				.defineInRange("mbPerIngot", 90, 1, 10_000);
		MB_PER_GEM = builder
				.comment("How many mB of molten gem make one gem. Tinkers' Construct uses 100.")
				.defineInRange("mbPerGem", 100, 1, 10_000);
		builder.pop();

		builder.push("table");
		UNVALUED_COST = builder
				.comment("What the Fluid Table and Fluid EMC Link charge per bucket for fluids that are worth no EMC. They can be learned and bought, but never sold.",
						"0 hides these fluids. Fluids that ProjectE counts as free, like water, always cost 1.")
				.defineInRange("unvaluedFluidCost", 100_000L, 0L, FluidValues.MAX_PER_BUCKET);
		builder.pop();

		builder.push("link");
		LINK_RATE = builder
				.comment("How many mB per tick one Fluid EMC Link can buy, and how many it can sell. 0 means there is no limit.",
						"With a limit, big AE2 crafting jobs can fail to start, because AE2 wants to take everything it sees at once.")
				.defineInRange("linkRate", 0, 0, 1_000_000_000);
		builder.pop();

		SPEC = builder.build();
	}

	private Config() {
	}
}
