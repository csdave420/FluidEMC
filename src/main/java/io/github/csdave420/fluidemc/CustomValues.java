package io.github.csdave420.fluidemc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

/**
 * The fluid values that were set with the /fluidemc command. They have their own file, because Forge resets a config that is changed at a bad moment.
 */
final class CustomValues {

	static final String FILE_NAME = "fluidemc_values.json";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private static volatile Map<String, Long> values = Collections.emptyMap();

	private CustomValues() {
	}

	/**
	 * @return EMC per bucket for every fluid id, and for every fluid tag with a # in front
	 */
	static Map<String, Long> all() {
		return values;
	}

	/**
	 * Reads the file again. If that fails, the values from before stay.
	 */
	static void load() throws IOException {
		values = Collections.unmodifiableMap(read());
		FluidValues.clearCache();
	}

	/**
	 * Changes one value and saves the file
	 *
	 * @param value EMC per bucket, or null to remove the value
	 *
	 * @return The value it had before, or null if it had none
	 */
	@Nullable
	static Long set(String key, @Nullable Long value) throws IOException {
		//Start from the file, so that changes somebody made by hand aren't lost
		Map<String, Long> changed = read();
		Long previous = value == null ? changed.remove(key) : changed.put(key, value);
		write(changed);
		values = Collections.unmodifiableMap(changed);
		FluidValues.clearCache();
		return previous;
	}

	private static Path file() {
		return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
	}

	private static Map<String, Long> read() throws IOException {
		Map<String, Long> result = new TreeMap<>();
		Path file = file();
		if (!Files.exists(file)) {
			return result;
		}
		JsonObject json;
		try {
			json = GsonHelper.parse(Files.readString(file));
		} catch (JsonParseException e) {
			throw new IOException(e.getCause() == null ? e.getMessage() : e.getCause().getMessage(), e);
		}
		for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
			String key = normalizeKey(entry.getKey());
			if (key == null) {
				throw new IOException("\"" + entry.getKey() + "\" is not a fluid id or tag");
			}
			long value;
			try {
				value = entry.getValue().getAsBigDecimal().longValueExact();
			} catch (RuntimeException e) {
				throw new IOException("the value of " + key + " is not a whole number", e);
			}
			if (value < 0 || value > FluidValues.MAX_PER_BUCKET) {
				throw new IOException("the value of " + key + " has to be between 0 and " + FluidValues.MAX_PER_BUCKET);
			}
			result.put(key, value);
		}
		return result;
	}

	private static void write(Map<String, Long> values) throws IOException {
		//Never leave half a file behind
		Path file = file();
		Path temporary = file.resolveSibling(FILE_NAME + ".tmp");
		Files.writeString(temporary, GSON.toJson(values) + "\n");
		try {
			Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/**
	 * @return The full id ("lava" becomes "minecraft:lava"), or null if it can't be the id of a fluid or tag
	 */
	@Nullable
	static String normalizeKey(String key) {
		boolean tag = key.startsWith("#");
		String id = tag ? key.substring(1) : key;
		if (id.isEmpty()) {
			return null;
		}
		ResourceLocation location = ResourceLocation.tryParse(id);
		if (location == null) {
			return null;
		}
		return tag ? "#" + location : location.toString();
	}
}
