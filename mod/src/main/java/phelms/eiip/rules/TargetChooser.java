package phelms.eiip.rules;

import java.util.List;
import java.util.Optional;
import phelms.eiip.rules.FilterMatcher.Match;

/** Chooses the slot a picked item goes to: filter, then empty, then round robin (DESIGN.md 4.2). */
public final class TargetChooser {
	/**
	 * @param slot the hotbar slot to fill
	 * @param fromRotation whether the pointer moves past it once it is filled
	 */
	public record Target(int slot, boolean fromRotation) {}

	private TargetChooser() {}

	/**
	 * @param hotbar 9 items, null for an empty slot
	 * @param picked the picked item, or null when the client couldn't work it out (no filter applies)
	 */
	public static Optional<Target> choose(Loadout loadout, List<ItemKey> hotbar, ItemKey picked, RoundRobin pointer) {
		int filtered = picked == null ? -1 : bestFilterSlot(loadout, hotbar, picked);
		if (filtered >= 0) {
			return Optional.of(new Target(filtered, false));
		}
		List<Integer> candidates = pointer.fromPointer();
		if (loadout.fillEmptyFirst()) {
			for (int slot : candidates) {
				if (hotbar.get(slot) == null) {
					return Optional.of(new Target(slot, true));
				}
			}
		}
		return candidates.stream().findFirst().map(slot -> new Target(slot, true));
	}

	/** An id match beats a tag match, then empty beats full, then the lowest slot wins. */
	private static int bestFilterSlot(Loadout loadout, List<ItemKey> hotbar, ItemKey picked) {
		int best = -1;
		int bestRank = Integer.MAX_VALUE;
		for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
			FilterMatcher filter = loadout.filters().get(slot);
			Match match = filter.match(picked);
			ItemKey held = hotbar.get(slot);
			if (match == Match.NONE || !letsIn(loadout.roles().get(slot), held)) {
				continue;
			}
			int rank = (match == Match.ID ? 0 : 2) + (held == null ? 0 : 1);
			if (rank < bestRank) {
				best = slot;
				bestRank = rank;
			}
		}
		return best;
	}

	/** Whether a matching item may go into this slot, given what is there (the table in 4.3). */
	private static boolean letsIn(Role role, ItemKey held) {
		return held == null || switch (role) {
			case PICK, FREE -> true;
			case SOFT, HARD -> false;
		};
	}
}
