package phelms.eiip.config;

import phelms.eiip.rules.Loadout;

/** A named loadout. The id never changes, so renaming keeps every server's mapping. */
public record Profile(String id, String name, Loadout loadout) {
	public static final int MAX_NAME_LENGTH = 32;
}
