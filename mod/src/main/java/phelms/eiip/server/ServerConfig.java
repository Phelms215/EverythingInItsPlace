package phelms.eiip.server;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** What the server's owner decides (DESIGN.md 9). */
public record ServerConfig(boolean allowPull, boolean allowOpen, boolean requirePermission, int cooldownTicks) {
	public static final ServerConfig DEFAULT = new ServerConfig(true, false, false, 4);
	/** For a file that can't be read: it may have been written to forbid something. */
	static final ServerConfig OFF = new ServerConfig(false, false, true, 4);
	private static final int MAX_COOLDOWN = 1200;

	public ServerConfig {
		if (cooldownTicks < 0 || cooldownTicks > MAX_COOLDOWN) {
			throw new IllegalArgumentException("cooldownTicks must be 0 to " + MAX_COOLDOWN);
		}
	}

	/** Reads the file, or writes one with the defaults if there is none. */
	public static ServerConfig load(Path file, Consumer<String> warn) {
		try {
			if (!Files.exists(file)) {
				Files.createDirectories(file.getParent());
				Files.writeString(file, DEFAULT.toJson());
				return DEFAULT;
			}
			return parse(Files.readString(file));
		} catch (IOException | RuntimeException e) {
			warn.accept("Shulker pull and open are off: " + file + " can't be used: " + e.getMessage());
			return OFF;
		}
	}

	static ServerConfig parse(String text) {
		JsonObject json = JsonParser.parseString(text).getAsJsonObject();
		return new ServerConfig(
				flag(json, "allowPull", DEFAULT.allowPull),
				flag(json, "allowOpen", DEFAULT.allowOpen),
				flag(json, "requirePermission", DEFAULT.requirePermission),
				json.has("cooldownTicks") ? json.get("cooldownTicks").getAsInt() : DEFAULT.cooldownTicks);
	}

	/** Gson itself reads anything but "true" as false. */
	private static boolean flag(JsonObject json, String key, boolean fallback) {
		if (!json.has(key)) {
			return fallback;
		}
		if (!json.get(key).isJsonPrimitive() || !json.getAsJsonPrimitive(key).isBoolean()) {
			throw new IllegalArgumentException(key + " must be true or false");
		}
		return json.get(key).getAsBoolean();
	}

	String toJson() {
		JsonObject json = new JsonObject();
		json.addProperty("allowPull", allowPull);
		json.addProperty("allowOpen", allowOpen);
		json.addProperty("requirePermission", requirePermission);
		json.addProperty("cooldownTicks", cooldownTicks);
		return new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n";
	}
}
