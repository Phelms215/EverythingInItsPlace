package phelms.eiip.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;

/** The client's config file on disk (DESIGN.md section 11). */
public final class ConfigFile {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private final Path path;
	private final Consumer<String> log;
	private boolean readOnly;

	public ConfigFile(Path path, Consumer<String> log) {
		this.path = path;
		this.log = log;
	}

	/**
	 * Whether changes can't be saved this session, because the file on disk must be kept: it is
	 * from a newer version of the mod, or it couldn't be read or backed up.
	 */
	public boolean isReadOnly() {
		return readOnly;
	}

	/** Never fails: whatever is wrong with the file, the player gets a working config. */
	public ModConfig load() {
		readOnly = false;
		if (Files.notExists(path)) {
			return new ModConfig();
		}
		try {
			return parse(Files.readString(path));
		} catch (JsonParseException | CharacterCodingException e) {
			log.accept(path.getFileName() + " can't be parsed, so the defaults are used: " + e.getMessage());
			backUp(".bak");
		} catch (IOException e) {
			log.accept(path.getFileName() + " can't be read, so the defaults are used: " + e);
			readOnly = true;
		}
		return new ModConfig();
	}

	private ModConfig parse(String text) {
		JsonElement parsed = JsonParser.parseString(text);
		if (!parsed.isJsonObject()) {
			throw new JsonParseException("it isn't a JSON object");
		}
		JsonObject root = parsed.getAsJsonObject();
		ConfigCodec codec = new ConfigCodec(log);
		int version = codec.version(root);
		if (version > ConfigCodec.VERSION) {
			log.accept(path.getFileName() + " is from a newer version of the mod (" + version
					+ "), so the defaults are used and changes won't be saved");
			readOnly = true;
			return new ModConfig();
		}
		if (version == ConfigCodec.VERSION) {
			return codec.read(root);
		}
		ModConfig migrated = codec.read(ConfigCodec.migrateFromV1(root));
		backUp(".v1.bak");
		save(migrated);
		return migrated;
	}

	/** Keeps a copy next to the file. If that fails, the original is left alone from here on. */
	private void backUp(String suffix) {
		try {
			Files.copy(path, path.resolveSibling(path.getFileName() + suffix), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			log.accept(path.getFileName() + " can't be backed up, so changes won't be saved: " + e);
			readOnly = true;
		}
	}

	/** Writes a temporary file and moves it into place. Returns whether the config was saved. */
	public boolean save(ModConfig config) {
		if (readOnly) {
			return false;
		}
		Path temp = path.resolveSibling(path.getFileName() + ".tmp");
		try {
			Files.createDirectories(path.toAbsolutePath().getParent());
			Files.writeString(temp, GSON.toJson(ConfigCodec.write(config)) + "\n");
			try {
				Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
			}
			return true;
		} catch (IOException e) {
			log.accept(path.getFileName() + " can't be saved: " + e);
			return false;
		}
	}
}
