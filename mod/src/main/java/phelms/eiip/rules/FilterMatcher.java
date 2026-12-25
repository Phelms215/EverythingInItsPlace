package phelms.eiip.rules;

import java.util.List;

/** A slot's filter: an item matches when any entry does (DESIGN.md 4.3). */
public record FilterMatcher(List<FilterEntry> entries) {
	/** How an item matched, best first. */
	public enum Match { ID, TAG, NONE }

	public static final FilterMatcher NONE = new FilterMatcher(List.of());

	public FilterMatcher {
		entries = List.copyOf(entries);
	}

	public boolean isEmpty() {
		return entries.isEmpty();
	}

	public Match match(ItemKey item) {
		Match best = Match.NONE;
		for (FilterEntry entry : entries) {
			if (entry.matches(item)) {
				if (!entry.isTag()) {
					return Match.ID;
				}
				best = Match.TAG;
			}
		}
		return best;
	}

	public boolean matches(ItemKey item) {
		return match(item) != Match.NONE;
	}
}
