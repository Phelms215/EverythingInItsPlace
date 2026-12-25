package phelms.eiip.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import phelms.eiip.config.Display.Marker;
import phelms.eiip.config.ProfileStore.NewServerRule;
import phelms.eiip.rules.FilterEntry;
import phelms.eiip.rules.FilterMatcher;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Role;

/**
 * Turns the config into JSON and back (DESIGN.md section 11). Reading never fails: a bad value
 * becomes its default, with a log line. Slots are 1-9 in the file and 0-8 in the code.
 */
final class ConfigCodec {
	static final int VERSION = 2;

	/** The keys of a profile that hold its loadout. Version 1 had them at the top level. */
	private static final List<String> LOADOUT_KEYS = List.of("enabled", "roles", "filters", "pickOrder",
			"fillEmptyFirst", "reuse", "creative", "shulkerPull", "serverSafe", "serverDecides");

	private final Consumer<String> log;

	ConfigCodec(Consumer<String> log) {
		this.log = log;
	}

	// Writing

	static JsonObject write(ModConfig config) {
		JsonObject root = new JsonObject();
		root.addProperty("configVersion", VERSION);
		root.add("display", writeDisplay(config.display()));
		ProfileStore store = config.profiles();
		JsonObject settings = new JsonObject();
		settings.addProperty("autoSwitch", store.autoSwitch());
		settings.addProperty("onNewServer", store.newServerRule().name());
		settings.addProperty("defaultProfile", store.defaultProfile().id());
		settings.addProperty("lastUsed", store.active().id());
		JsonObject servers = new JsonObject();
		store.servers().forEach(servers::addProperty);
		settings.add("servers", servers);
		root.add("profileSettings", settings);
		JsonArray profiles = new JsonArray();
		store.profiles().forEach(profile -> profiles.add(writeProfile(profile)));
		root.add("profiles", profiles);
		return root;
	}

	private static JsonObject writeDisplay(Display display) {
		JsonObject json = new JsonObject();
		json.addProperty("hud", display.hud());
		json.addProperty("screens", display.screens());
		json.addProperty("icon", display.icon());
		json.addProperty("frame", display.frame());
		json.addProperty("underline", display.underline());
		json.addProperty("tint", display.tint());
		json.addProperty("markerOpacity", display.markerOpacity());
		json.addProperty("tintOpacity", display.tintOpacity());
		JsonObject colors = new JsonObject();
		display.colors().forEach((marker, rgb) ->
				colors.addProperty(marker.name(), Display.formatColor(rgb)));
		json.add("colors", colors);
		return json;
	}

	private static JsonObject writeProfile(Profile profile) {
		Loadout loadout = profile.loadout();
		JsonObject json = new JsonObject();
		json.addProperty("id", profile.id());
		json.addProperty("name", profile.name());
		json.addProperty("enabled", loadout.enabled());
		JsonArray roles = new JsonArray();
		loadout.roles().forEach(role -> roles.add(role.name()));
		json.add("roles", roles);
		JsonObject filters = new JsonObject();
		for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
			List<FilterEntry> entries = loadout.filters().get(slot).entries();
			if (!entries.isEmpty()) {
				JsonArray list = new JsonArray();
				entries.forEach(entry -> list.add(entry.toString()));
				filters.add(String.valueOf(slot + 1), list);
			}
		}
		json.add("filters", filters);
		JsonArray order = new JsonArray();
		loadout.pickOrder().forEach(slot -> order.add(slot + 1));
		json.add("pickOrder", order);
		json.addProperty("fillEmptyFirst", loadout.fillEmptyFirst());
		json.addProperty("reuse", loadout.reuse().name());
		json.addProperty("creative", loadout.creative().name());
		json.addProperty("shulkerPull", loadout.shulkerPull());
		json.addProperty("serverSafe", loadout.serverSafe().name());
		json.addProperty("serverDecides", loadout.serverDecides());
		return json;
	}

	// Reading

	/** The file's version, or the current one when it is missing or not a number. */
	int version(JsonObject root) {
		return integer(root, "configVersion", VERSION, Integer.MIN_VALUE, Integer.MAX_VALUE);
	}

	/** Version 1 was a single loadout at the top level, with one switch for the markers. */
	static JsonObject migrateFromV1(JsonObject old) {
		JsonObject profile = new JsonObject();
		profile.addProperty("id", "p1");
		profile.addProperty("name", "Default");
		for (String key : LOADOUT_KEYS) {
			if (old.has(key)) {
				profile.add(key, old.get(key));
			}
		}
		JsonObject display = new JsonObject();
		if (old.has("lockMarkers")) {
			display.add("hud", old.get("lockMarkers"));
			display.add("screens", old.get("lockMarkers"));
		}
		JsonArray profiles = new JsonArray();
		profiles.add(profile);
		JsonObject root = new JsonObject();
		root.addProperty("configVersion", VERSION);
		root.add("display", display);
		root.add("profiles", profiles);
		return root;
	}

	ModConfig read(JsonObject root) {
		ProfileStore store = new ProfileStore(readProfiles(root));
		JsonObject settings = object(root, "profileSettings");
		store.setAutoSwitch(bool(settings, "autoSwitch", store.autoSwitch()));
		store.setNewServerRule(constant(settings, "onNewServer", store.newServerRule()));
		store.setDefault(profileId(settings, "defaultProfile", store, store.defaultProfile().id()));
		store.restoreActive(profileId(settings, "lastUsed", store, store.defaultProfile().id()));
		JsonObject servers = object(settings, "servers");
		for (String server : servers.keySet()) {
			String id = profileId(servers, server, store, null);
			if (id != null) {
				store.mapServer(server, id);
			}
		}
		return new ModConfig(store, readDisplay(object(root, "display")));
	}

	private Display readDisplay(JsonObject json) {
		Display d = Display.DEFAULT;
		JsonObject saved = object(json, "colors");
		Map<Marker, Integer> colors = new EnumMap<>(Marker.class);
		for (Marker marker : Marker.values()) {
			colors.put(marker, color(saved, marker.name(), d.colors().get(marker)));
		}
		return new Display(
				bool(json, "hud", d.hud()),
				bool(json, "screens", d.screens()),
				bool(json, "icon", d.icon()),
				bool(json, "frame", d.frame()),
				bool(json, "underline", d.underline()),
				bool(json, "tint", d.tint()),
				integer(json, "markerOpacity", d.markerOpacity(), Display.MIN_OPACITY, Display.MAX_OPACITY),
				integer(json, "tintOpacity", d.tintOpacity(), Display.MIN_OPACITY, Display.MAX_OPACITY),
				colors);
	}

	private List<Profile> readProfiles(JsonObject root) {
		List<JsonObject> saved = new ArrayList<>();
		for (JsonElement element : array(root, "profiles")) {
			if (element.isJsonObject()) {
				saved.add(element.getAsJsonObject());
			} else {
				log.accept("ignoring a profile that isn't an object");
			}
		}
		if (saved.isEmpty()) {
			return new ProfileStore().profiles();
		}
		// Every id in the file counts as taken, so a replacement never steals a later profile's servers.
		Set<String> taken = new LinkedHashSet<>();
		saved.forEach(json -> taken.add(string(json, "id", "")));
		Set<String> used = new LinkedHashSet<>();
		List<Profile> profiles = new ArrayList<>();
		for (JsonObject json : saved) {
			String id = string(json, "id", "");
			if (id.isBlank() || !used.add(id)) {
				id = ProfileStore.freeId(taken);
				log.accept("a profile had a missing or repeated id; it is now " + id);
				taken.add(id);
				used.add(id);
			}
			profiles.add(new Profile(id, string(json, "name", ""), readLoadout(json)));
		}
		return profiles;
	}

	private Loadout readLoadout(JsonObject json) {
		Loadout d = Loadout.DEFAULT;
		return new Loadout(
				bool(json, "enabled", d.enabled()),
				readRoles(json),
				readFilters(object(json, "filters")),
				readOrder(json),
				bool(json, "fillEmptyFirst", d.fillEmptyFirst()),
				constant(json, "reuse", d.reuse()),
				constant(json, "creative", d.creative()),
				bool(json, "shulkerPull", d.shulkerPull()),
				constant(json, "serverSafe", d.serverSafe()),
				bool(json, "serverDecides", d.serverDecides()));
	}

	private List<Role> readRoles(JsonObject json) {
		List<Role> roles = new ArrayList<>(Loadout.DEFAULT.roles());
		JsonArray saved = array(json, "roles");
		for (int slot = 0; slot < Math.min(saved.size(), roles.size()); slot++) {
			roles.set(slot, constant(saved.get(slot), "roles, slot " + (slot + 1), roles.get(slot)));
		}
		return roles;
	}

	private List<FilterMatcher> readFilters(JsonObject json) {
		List<FilterMatcher> filters = new ArrayList<>(Collections.nCopies(Loadout.HOTBAR_SIZE, FilterMatcher.NONE));
		for (String key : json.keySet()) {
			if (!key.matches("[1-9]")) {
				log.accept("ignoring a filter for slot \"" + key + "\": slots are 1-9");
				continue;
			}
			Set<FilterEntry> entries = new LinkedHashSet<>();
			for (JsonElement element : array(json, key)) {
				Optional<FilterEntry> entry = isString(element) ? FilterEntry.parse(element.getAsString()) : Optional.empty();
				entry.ifPresentOrElse(entries::add, () -> bad("the filter on slot " + key, element));
			}
			filters.set(Integer.parseInt(key) - 1, new FilterMatcher(List.copyOf(entries)));
		}
		return filters;
	}

	/** Loadout drops slots that aren't Pick, and adds the ones that are missing. */
	private List<Integer> readOrder(JsonObject json) {
		List<Integer> order = new ArrayList<>();
		for (JsonElement element : array(json, "pickOrder")) {
			integer(element).ifPresentOrElse(slot -> order.add(slot - 1), () -> bad("pickOrder", element));
		}
		return order;
	}

	// Single values. A missing one is silently the default; a wrong one is logged.

	private void bad(String key, JsonElement value) {
		log.accept("ignoring a bad value for " + key + ": " + value);
	}

	private static boolean isString(JsonElement value) {
		return value instanceof JsonPrimitive primitive && primitive.isString();
	}

	private boolean bool(JsonObject json, String key, boolean fallback) {
		JsonElement value = json.get(key);
		if (value instanceof JsonPrimitive primitive && primitive.isBoolean()) {
			return primitive.getAsBoolean();
		}
		if (value != null) {
			bad(key, value);
		}
		return fallback;
	}

	private String string(JsonObject json, String key, String fallback) {
		JsonElement value = json.get(key);
		if (value != null && isString(value)) {
			return value.getAsString();
		}
		if (value != null) {
			bad(key, value);
		}
		return fallback;
	}

	private int integer(JsonObject json, String key, int fallback, int min, int max) {
		JsonElement value = json.get(key);
		if (value == null) {
			return fallback;
		}
		OptionalInt number = integer(value);
		if (number.isPresent() && number.getAsInt() >= min && number.getAsInt() <= max) {
			return number.getAsInt();
		}
		bad(key, value);
		return fallback;
	}

	private static OptionalInt integer(JsonElement value) {
		if (value instanceof JsonPrimitive primitive && primitive.isNumber()) {
			try {
				return OptionalInt.of(primitive.getAsBigDecimal().intValueExact());
			} catch (ArithmeticException | NumberFormatException e) {
				return OptionalInt.empty();
			}
		}
		return OptionalInt.empty();
	}

	private int color(JsonObject json, String key, int fallback) {
		String text = string(json, key, null);
		if (text == null) {
			return fallback;
		}
		OptionalInt rgb = Display.parseColor(text);
		if (rgb.isPresent()) {
			return rgb.getAsInt();
		}
		bad(key, json.get(key));
		return fallback;
	}

	private <E extends Enum<E>> E constant(JsonObject json, String key, E fallback) {
		return json.has(key) ? constant(json.get(key), key, fallback) : fallback;
	}

	private <E extends Enum<E>> E constant(JsonElement value, String key, E fallback) {
		for (E candidate : fallback.getDeclaringClass().getEnumConstants()) {
			if (isString(value) && candidate.name().equalsIgnoreCase(value.getAsString())) {
				return candidate;
			}
		}
		bad(key, value);
		return fallback;
	}

	private String profileId(JsonObject json, String key, ProfileStore store, String fallback) {
		String id = string(json, key, null);
		if (id != null && store.has(id)) {
			return id;
		}
		if (id != null) {
			log.accept(key + " points at a profile that doesn't exist: " + id);
		}
		return fallback;
	}

	private JsonObject object(JsonObject json, String key) {
		JsonElement value = json.get(key);
		if (value != null && !value.isJsonObject()) {
			bad(key, value);
		}
		return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
	}

	private JsonArray array(JsonObject json, String key) {
		JsonElement value = json.get(key);
		if (value != null && !value.isJsonArray()) {
			bad(key, value);
		}
		return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
	}
}
