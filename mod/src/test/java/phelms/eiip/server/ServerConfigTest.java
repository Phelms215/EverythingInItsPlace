package phelms.eiip.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerConfigTest {
	@TempDir
	Path folder;

	@Test
	void aMissingFileIsWrittenWithTheDefaults() throws IOException {
		Path file = folder.resolve("config/server.json");
		assertEquals(ServerConfig.DEFAULT, ServerConfig.load(file, warning -> { throw new AssertionError(warning); }));
		assertEquals(ServerConfig.DEFAULT, ServerConfig.parse(Files.readString(file)));
	}

	/** An owner who meant to forbid something must not get the defaults for a typing mistake. */
	@Test
	void aBrokenFileSwitchesPullAndOpenOff() throws IOException {
		Path file = folder.resolve("server.json");
		for (String text : List.of("{\"allowPull\": fals", "{\"allowOpen\": \"no\"}", "{\"requirePermission\": \"yes\"}", "{\"cooldownTicks\": -1}", "")) {
			Files.writeString(file, text);
			List<String> warnings = new ArrayList<>();
			assertEquals(ServerConfig.OFF, ServerConfig.load(file, warnings::add), text);
			assertEquals(1, warnings.size(), text);
			assertEquals(text, Files.readString(file));
		}
	}
}
