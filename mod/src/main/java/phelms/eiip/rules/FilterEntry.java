package phelms.eiip.rules;

import java.util.Optional;
import java.util.regex.Pattern;

/** One filter entry: an exact item id, or a tag written with a leading {@code #}. */
public record FilterEntry(boolean isTag, String id) {
	// The characters Minecraft's Identifier accepts.
	private static final Pattern FULL_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

	/** Reads {@code minecraft:ladder}, {@code ladder} or {@code #minecraft:stairs}. */
	public static Optional<FilterEntry> parse(String text) {
		String id = text.trim();
		boolean tag = id.startsWith("#");
		if (tag) {
			id = id.substring(1);
		}
		if (id.indexOf(':') < 0) {
			id = "minecraft:" + id;
		} else if (id.startsWith(":")) {
			id = "minecraft" + id;
		}
		return FULL_ID.matcher(id).matches() ? Optional.of(new FilterEntry(tag, id)) : Optional.empty();
	}

	public boolean matches(ItemKey item) {
		return isTag ? item.hasTag(id) : id.equals(item.id());
	}

	@Override
	public String toString() {
		return isTag ? "#" + id : id;
	}
}
