package phelms.eiip.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import phelms.eiip.config.Display.Marker;
import phelms.eiip.config.ProfileStore.NewServerRule;
import phelms.eiip.rules.FilterEntry;
import phelms.eiip.rules.FilterMatcher;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Loadout.CreativeMode;
import phelms.eiip.rules.Loadout.Reuse;
import phelms.eiip.rules.Loadout.ServerSafe;
import phelms.eiip.rules.Role;

class ConfigFileTest {
	private static final String NAME = "everything-in-its-place.json";

	@TempDir
	Path folder;
	private Path path;
	private ConfigFile file;
	private final List<String> log = new ArrayList<>();

	@BeforeEach
	void open() {
		path = folder.resolve("config").resolve(NAME);
		file = new ConfigFile(path, log::add);
	}

	private ModConfig load(String text) throws IOException {
		Files.createDirectories(path.getParent());
		Files.writeString(path, text);
		return file.load();
	}

	private Path backup(String suffix) {
		return path.resolveSibling(NAME + suffix);
	}

	private static JsonObject json(ModConfig config) {
		return ConfigCodec.write(config);
	}

	private static void assertDefaults(ModConfig config) {
		assertEquals(json(new ModConfig()), json(config));
	}

	// Defaults and round trips

	@Test
	void withoutAFileTheDefaultsApplyAndNothingIsWritten() {
		assertDefaults(file.load());
		assertFalse(Files.exists(path));
		assertEquals(List.of(), log);
	}

	/** The defaults in the design's section 9, spelled out. */
	@Test
	void theDefaultsAreTheDesigns() {
		assertEquals(JsonParser.parseString("""
				{ "configVersion": 2,
				  "display": { "hud": true, "screens": true, "icon": true, "frame": false, "underline": true,
				    "tint": false, "markerOpacity": 100, "tintOpacity": 35,
				    "colors": { "PICK": "#55FF55", "FILTER": "#55AAFF", "SOFT": "#FFAA00", "HARD": "#FF5555" } },
				  "profileSettings": { "autoSwitch": true, "onNewServer": "DEFAULT_PROFILE",
				    "defaultProfile": "p1", "lastUsed": "p1", "servers": {} },
				  "profiles": [ { "id": "p1", "name": "Default", "enabled": true,
				    "roles": ["SOFT","SOFT","SOFT","PICK","PICK","PICK","PICK","FREE","FREE"],
				    "filters": {}, "pickOrder": [4,5,6,7], "fillEmptyFirst": true, "reuse": "WHOLE_HOTBAR",
				    "creative": "MOD_RULES", "shulkerPull": true, "serverSafe": "OFF", "serverDecides": false } ] }
				"""), json(new ModConfig()));
	}

	@Test
	void everySettingSurvivesSavingAndLoading() {
		ModConfig config = new ModConfig();
		config.setDisplay(new Display(false, false, false, true, false, true, 40, 10,
				Map.of(Marker.PICK, 0x000001, Marker.FILTER, 0x00AB00, Marker.SOFT, 0xFFFFFF, Marker.HARD, 0)));
		ProfileStore store = config.profiles();
		Profile mining = store.create("Mining");
		List<FilterMatcher> filters = new ArrayList<>(Loadout.DEFAULT.filters());
		filters.set(8, new FilterMatcher(List.of(FilterEntry.parse("#minecraft:stairs").orElseThrow(),
				FilterEntry.parse("minecraft:ladder").orElseThrow())));
		Loadout loadout = new Loadout(false,
				List.of(Role.HARD, Role.PICK, Role.PICK, Role.SOFT, Role.FREE, Role.FREE, Role.PICK, Role.HARD, Role.FREE),
				filters, List.of(6, 1, 2), false, Reuse.PICK_SLOTS_ONLY, CreativeMode.VANILLA, false,
				ServerSafe.SELECT_ONLY, true);
		store.setLoadout(mining.id(), loadout);
		store.setAutoSwitch(false);
		store.setNewServerRule(NewServerRule.LAST_USED);
		store.setDefault(mining.id());
		store.mapServer("play.example.net", "p1");
		store.mapServer("singleplayer", mining.id());

		assertTrue(file.save(config));
		ModConfig loaded = file.load();
		assertEquals(json(config), json(loaded));
		assertEquals(config.display(), loaded.display());
		assertEquals(loadout, loaded.profiles().defaultProfile().loadout());
		assertEquals("p1", loaded.profiles().active().id(), "the last used profile, not the default");
		assertEquals(List.of(), log);
		assertFalse(Files.exists(backup(".tmp")));
	}

	// Bad values

	@Test
	void unknownKeysAreIgnoredAndMissingOnesAreDefaults() throws IOException {
		assertDefaults(load("{\"configVersion\": 2, \"later\": {\"x\": 1}, \"display\": {\"glow\": true}}"));
		assertDefaults(load("{}"));
		assertEquals(List.of(), log);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"'display': 7", "'display': {'hud': 'yes'}", "'display': {'markerOpacity': 9}",
			"'display': {'markerOpacity': 101}", "'display': {'tintOpacity': 35.5}", "'display': {'tintOpacity': 1e999}",
			"'display': {'tintOpacity': '35'}", "'display': {'colors': {'PICK': 'green'}}",
			"'display': {'colors': {'PICK': '#55FF5'}}", "'display': {'colors': []}",
			"'profileSettings': {'autoSwitch': null}", "'profileSettings': {'onNewServer': 'ASK'}",
			"'profileSettings': {'defaultProfile': 'p9'}", "'profileSettings': {'lastUsed': 'p9'}",
			"'profileSettings': {'servers': {'a': 'p9'}}", "'profileSettings': {'servers': {'a': 1}}",
			"'profiles': {}", "'profiles': [3]", "'configVersion': 'two'",
			"'profiles': [{'id': 'p1', 'name': 'Default', 'roles': 'PICK'}]",
			"'profiles': [{'id': 'p1', 'name': 'Default', 'roles': ['LOCKED']}]",
			"'profiles': [{'id': 'p1', 'name': 'Default', 'filters': {'0': ['stone']}}]",
			"'profiles': [{'id': 'p1', 'name': 'Default', 'filters': {'5': ['Not an id', 4]}}]",
			"'profiles': [{'id': 'p1', 'name': 'Default', 'pickOrder': ['x', null]}]",
			"'profiles': [{'id': 'p1', 'name': 'Default', 'serverSafe': 3}]"})
	void aBadValueBecomesItsDefaultWithALogLine(String setting) throws IOException {
		assertDefaults(load("{" + setting.replace('\'', '"') + "}"));
		assertFalse(log.isEmpty());
		assertFalse(file.isReadOnly());
	}

	@Test
	void oneBadValueDoesNotTouchItsNeighbours() throws IOException {
		ModConfig config = load("""
				{"display": {"hud": 1, "frame": true, "colors": {"PICK": "?", "SOFT": "#abcdef"}},
				 "profiles": [{"id": "p1", "name": "Default", "roles": ["HARD", "?", "free"],
				               "filters": {"5": ["bad id", "stone", "minecraft:stone", "#stairs"]}}]}""");
		assertTrue(config.display().hud());
		assertTrue(config.display().frame());
		assertEquals(0xABCDEF, config.display().colors().get(Marker.SOFT));
		Loadout loadout = config.profiles().active().loadout();
		assertEquals(List.of(Role.HARD, Role.SOFT, Role.FREE, Role.PICK), loadout.roles().subList(0, 4));
		assertEquals("[minecraft:stone, #minecraft:stairs]", loadout.filters().get(4).entries().toString());
	}

	@Test
	void aLockedSlotLeavesThePickOrder() throws IOException {
		ModConfig config = load("""
				{"profiles": [{"id": "p1", "roles": ["SOFT","SOFT","SOFT","HARD","PICK","PICK","PICK","FREE","FREE"],
				               "pickOrder": [4, 7, 7, 12, 5]}]}""");
		assertEquals(List.of(6, 4, 5), config.profiles().active().loadout().pickOrder());
	}

	@Test
	void repeatedIdsAndNamesAreRepaired() throws IOException {
		ProfileStore store = load("""
				{"profileSettings": {"servers": {"a": "p1", "b": "p3"}, "lastUsed": "p3"},
				 "profiles": [{"id": "p1", "name": "Mining"}, {"id": "p1", "name": "mining"}, {"name": "Mining"},
				              {"id": "p3", "name": "Building"}]}""").profiles();
		assertEquals(List.of("Mining", "mining (2)", "Mining (3)", "Building"),
				store.profiles().stream().map(Profile::name).toList());
		assertEquals(4, store.profiles().stream().map(Profile::id).distinct().count());
		assertEquals(Map.of("a", "p1", "b", "p3"), store.servers());
		assertEquals("Building", store.active().name());
	}

	// Files that need care

	@ParameterizedTest
	@ValueSource(strings = {"", "{", "[]", "{} {}", "hello"})
	void aBrokenFileIsKeptAndDefaultsAreUsed(String text) throws IOException {
		assertDefaults(load(text));
		assertEquals(text, Files.readString(backup(".bak")));
		assertFalse(log.isEmpty());
		assertTrue(file.save(new ModConfig()));
		assertDefaults(file.load());
	}

	@Test
	void aFileThatIsNotTextIsKeptToo() throws IOException {
		Files.createDirectories(path.getParent());
		byte[] bytes = {(byte) 0xFF, (byte) 0xFE, 0, 1};
		Files.write(path, bytes);
		assertDefaults(file.load());
		assertEquals(List.of(bytes[0], bytes[1]), List.of(Files.readAllBytes(backup(".bak"))[0], Files.readAllBytes(backup(".bak"))[1]));
	}

	@ParameterizedTest
	@CsvSource({"true, true", "false, false"})
	void versionOneIsMigratedAndTheOldFileKept(boolean markers, boolean shown) throws IOException {
		String old = """
				{"configVersion": 1, "enabled": false, "roles": ["HARD","PICK"], "pickOrder": [5, 2],
				 "reuse": "PICK_SLOTS_ONLY", "lockMarkers": %s}""".formatted(markers);
		ModConfig config = load(old);
		assertEquals(shown, config.display().hud());
		assertEquals(shown, config.display().screens());
		Profile profile = config.profiles().active();
		assertEquals("Default", profile.name());
		assertFalse(profile.loadout().enabled());
		assertEquals(Reuse.PICK_SLOTS_ONLY, profile.loadout().reuse());
		assertEquals(List.of(4, 1, 3, 5, 6), profile.loadout().pickOrder());
		assertEquals(Map.of(), config.profiles().servers());
		assertEquals(old, Files.readString(backup(".v1.bak")));
		assertEquals(json(config), JsonParser.parseString(Files.readString(path)), "already saved as version 2");
	}

	@Test
	void aNewerFileIsNeverTouched() throws IOException {
		String newer = "{\"configVersion\": 3, \"profiles\": \"different\"}";
		assertDefaults(load(newer));
		assertTrue(file.isReadOnly());
		assertFalse(file.save(new ModConfig()));
		assertEquals(newer, Files.readString(path));
		assertEquals(1, log.size());
	}

	@Test
	void aFileThatCannotBeReadOrBackedUpIsLeftAlone() throws IOException {
		Files.createDirectories(path);
		assertDefaults(file.load());
		assertTrue(file.isReadOnly());
		assertFalse(file.save(new ModConfig()));
		Files.delete(path);

		Files.createDirectories(backup(".bak").resolve("in the way"));
		assertDefaults(load("{"));
		assertTrue(file.isReadOnly());
		assertEquals("{", Files.readString(path));
	}

	@Test
	void aFailedSaveIsReportedAndKeepsTheOldFile() throws IOException {
		assertTrue(file.save(new ModConfig()));
		String before = Files.readString(path);
		Files.createDirectories(backup(".tmp"));
		assertFalse(file.save(new ModConfig()));
		assertEquals(before, Files.readString(path));
		assertEquals(1, log.size());
	}
}
