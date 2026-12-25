package phelms.eiip.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import phelms.eiip.rules.Loadout;

/**
 * The profiles, which one is active, and which one each server gets (DESIGN.md 4.7).
 * There is always at least one profile. The active one is also the last used one.
 */
public final class ProfileStore {
	/** The profile a server gets the first time it is joined. */
	public enum NewServerRule { DEFAULT_PROFILE, LAST_USED }

	private static final String FIRST_NAME = "Default";

	private final List<Profile> profiles = new ArrayList<>();
	private final Map<String, String> servers = new LinkedHashMap<>();
	private boolean autoSwitch = true;
	private NewServerRule newServerRule = NewServerRule.DEFAULT_PROFILE;
	private String defaultId;
	private String activeId;
	private String currentServer;

	/** A store with one profile that has the default settings. */
	public ProfileStore() {
		this(List.of(new Profile("p1", FIRST_NAME, Loadout.DEFAULT)));
	}

	/** Profiles from a file. Their ids must be unique; names are made valid and unique here. */
	ProfileStore(List<Profile> loaded) {
		if (loaded.isEmpty()) {
			throw new IllegalArgumentException("there must be at least one profile");
		}
		for (Profile profile : loaded) {
			profiles.add(new Profile(profile.id(), uniqueName(profile.name()), profile.loadout()));
		}
		defaultId = profiles.getFirst().id();
		activeId = defaultId;
	}

	public List<Profile> profiles() {
		return Collections.unmodifiableList(profiles);
	}

	public Profile active() {
		return get(activeId);
	}

	public Profile defaultProfile() {
		return get(defaultId);
	}

	/** Remembered servers and the id of the profile each one gets, oldest first. */
	public Map<String, String> servers() {
		return Collections.unmodifiableMap(servers);
	}

	public boolean autoSwitch() {
		return autoSwitch;
	}

	public void setAutoSwitch(boolean value) {
		autoSwitch = value;
	}

	public NewServerRule newServerRule() {
		return newServerRule;
	}

	public void setNewServerRule(NewServerRule rule) {
		newServerRule = rule;
	}

	public boolean has(String id) {
		return profiles.stream().anyMatch(p -> p.id().equals(id));
	}

	private Profile get(String id) {
		return profiles.get(indexOf(id));
	}

	private int indexOf(String id) {
		for (int i = 0; i < profiles.size(); i++) {
			if (profiles.get(i).id().equals(id)) {
				return i;
			}
		}
		throw new IllegalArgumentException("no profile " + id);
	}

	// Joining and switching

	/** Applies the server's profile. Returns whether the active profile changed. */
	public boolean join(String serverKey) {
		currentServer = serverKey;
		if (!autoSwitch) {
			return false;
		}
		String before = activeId;
		String known = servers.get(serverKey);
		if (known != null) {
			activeId = known;
		} else {
			if (newServerRule == NewServerRule.DEFAULT_PROFILE) {
				activeId = defaultId;
			}
			servers.put(serverKey, activeId);
		}
		return !activeId.equals(before);
	}

	/** The key of the server the player is on, or null. */
	public String currentServer() {
		return currentServer;
	}

	public void disconnect() {
		currentServer = null;
	}

	/** Makes a profile active, and remembers it for the server the player is on. */
	public void switchTo(String id) {
		activeId = get(id).id();
		if (currentServer != null) {
			servers.put(currentServer, id);
		}
	}

	/** The profile this many places after the active one in the list, wrapping around. */
	public Profile neighbour(int places) {
		return profiles.get(Math.floorMod(indexOf(activeId) + places, profiles.size()));
	}

	// Managing

	/** A new profile with the default settings. The name is adjusted if it is taken. */
	public Profile create(String name) {
		return add(name, Loadout.DEFAULT);
	}

	public Profile duplicate(String id) {
		Profile original = get(id);
		return add(original.name(), original.loadout());
	}

	private Profile add(String name, Loadout loadout) {
		Profile profile = new Profile(freeId(profiles.stream().map(Profile::id).toList()), uniqueName(name), loadout);
		profiles.add(profile);
		return profile;
	}

	/** Whether this name is 1-32 characters and no other profile has it, ignoring case. */
	public boolean canRename(String id, String name) {
		String trimmed = name.trim();
		return !trimmed.isEmpty() && trimmed.length() <= Profile.MAX_NAME_LENGTH
				&& profiles.stream().noneMatch(p -> !p.id().equals(id) && p.name().equalsIgnoreCase(trimmed));
	}

	/** Returns false, changing nothing, when {@link #canRename} says no. */
	public boolean rename(String id, String name) {
		if (!canRename(id, name)) {
			return false;
		}
		replace(id, p -> new Profile(id, name.trim(), p.loadout()));
		return true;
	}

	public void setLoadout(String id, Loadout loadout) {
		replace(id, p -> new Profile(id, p.name(), loadout));
	}

	private void replace(String id, UnaryOperator<Profile> change) {
		profiles.set(indexOf(id), change.apply(get(id)));
	}

	/** Deletes a profile and forgets its servers. The last profile can't be deleted. */
	public boolean delete(String id) {
		if (profiles.size() == 1) {
			return false;
		}
		profiles.remove(indexOf(id));
		servers.values().removeIf(id::equals);
		if (defaultId.equals(id)) {
			defaultId = profiles.getFirst().id();
		}
		if (activeId.equals(id)) {
			activeId = defaultId;
		}
		return true;
	}

	public void setDefault(String id) {
		defaultId = get(id).id();
	}

	/** Changes the profile a remembered server gets next time. */
	public void mapServer(String serverKey, String id) {
		servers.put(serverKey, get(id).id());
	}

	public void forgetServer(String serverKey) {
		servers.remove(serverKey);
	}

	/** Sets the active profile without touching the server map, for loading. */
	void restoreActive(String id) {
		activeId = get(id).id();
	}

	/** An id of the form p1, p2, ... that is not taken. */
	static String freeId(Collection<String> taken) {
		int n = taken.size() + 1;
		while (taken.contains("p" + n)) {
			n++;
		}
		return "p" + n;
	}

	private String uniqueName(String wanted) {
		String base = shorten(wanted.trim(), Profile.MAX_NAME_LENGTH);
		if (base.isEmpty()) {
			base = "Profile";
		}
		String name = base;
		for (int n = 2; !canRename("", name); n++) {
			String suffix = " (" + n + ")";
			name = shorten(base, Profile.MAX_NAME_LENGTH - suffix.length()) + suffix;
		}
		return name;
	}

	private static String shorten(String text, int length) {
		return text.length() <= length ? text : text.substring(0, length).trim();
	}
}
