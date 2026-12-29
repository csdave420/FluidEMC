package io.github.csdave420.fluidemc;

import java.util.function.LongSupplier;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;

/**
 * Minecraft only sends 16 bits of each number in a menu, so this sends every value as four pieces
 */
record SplitData(LongSupplier... values) implements ContainerData {

	private static final int PIECES = 4;

	/**
	 * @return What receives the values on the client
	 */
	static ContainerData receiver(int values) {
		return new SimpleContainerData(values * PIECES);
	}

	static long read(ContainerData data, int value) {
		long result = 0;
		for (int piece = 0; piece < PIECES; piece++) {
			result |= (data.get(value * PIECES + piece) & 0xFFFFL) << (16 * piece);
		}
		return result;
	}

	@Override
	public int get(int index) {
		return (int) (values[index / PIECES].getAsLong() >>> (16 * (index % PIECES)) & 0xFFFF);
	}

	@Override
	public void set(int index, int value) {
		//The server is the one who knows the values
	}

	@Override
	public int getCount() {
		return values.length * PIECES;
	}
}
