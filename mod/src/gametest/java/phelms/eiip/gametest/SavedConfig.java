package phelms.eiip.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import net.fabricmc.loader.api.FabricLoader;

/** What the config file on disk says, not the settings in memory. */
final class SavedConfig {
	private SavedConfig() {}

	static String text() {
		try {
			return Files.readString(FabricLoader.getInstance().getConfigDir().resolve("everything-in-its-place.json"));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Checks one setting of the first profile, written as JSON. */
	static void expect(String what, String key, String wanted) {
		expect(what, JsonParser.parseString(text()).getAsJsonObject().getAsJsonArray("profiles").get(0).getAsJsonObject(),
				key, wanted);
	}

	/** Checks one display setting, written as JSON. */
	static void expectDisplay(String what, String key, String wanted) {
		expect(what, JsonParser.parseString(text()).getAsJsonObject().getAsJsonObject("display"), key, wanted);
	}

	private static void expect(String what, JsonObject json, String key, String wanted) {
		String found = String.valueOf(json.get(key));
		if (!found.equals(wanted)) {
			throw new AssertionError(what + ": the file should have " + key + " " + wanted + ", found " + found);
		}
	}
}
