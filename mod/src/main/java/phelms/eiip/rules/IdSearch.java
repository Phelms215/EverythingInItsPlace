package phelms.eiip.rules;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Finds item or tag ids for what the player has typed so far. */
public final class IdSearch {
	private IdSearch() {}

	/** Ids that contain the text, those whose name starts with it first, then the shortest. */
	public static List<String> search(Stream<String> ids, String typed, int limit) {
		String text = typed.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
		return ids.filter(id -> id.contains(text))
				.sorted(Comparator.comparing((String id) -> !id.substring(id.indexOf(':') + 1).startsWith(text))
						.thenComparing(String::length).thenComparing(Comparator.naturalOrder()))
				.limit(limit).toList();
	}
}
