package phelms.eiip.rules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The per-profile settings the rules need. The pick order is cleaned on creation: slots that
 * aren't Pick and duplicates are dropped, and Pick slots missing from it are appended.
 */
public record Loadout(
		boolean enabled,
		List<Role> roles,
		List<FilterMatcher> filters,
		List<Integer> pickOrder,
		boolean fillEmptyFirst,
		Reuse reuse,
		CreativeMode creative,
		boolean shulkerPull,
		ServerSafe serverSafe,
		boolean serverDecides) {
	public static final int HOTBAR_SIZE = 9;

	/** Which hotbar slots count as "already holding" the picked item. */
	public enum Reuse { WHOLE_HOTBAR, PICK_SLOTS_ONLY }

	/** Who handles pick block in creative. */
	public enum CreativeMode { MOD_RULES, VANILLA }

	/** Limits the inventory click that brings an item down from the main inventory. */
	public enum ServerSafe { OFF, STANDING_STILL, SELECT_ONLY }

	/** What a new profile starts with: tools locked in 1-3, picks into 4-7, 8-9 left alone. */
	public static final Loadout DEFAULT = new Loadout(true,
			List.of(Role.SOFT, Role.SOFT, Role.SOFT, Role.PICK, Role.PICK, Role.PICK, Role.PICK, Role.FREE, Role.FREE),
			Collections.nCopies(HOTBAR_SIZE, FilterMatcher.NONE),
			List.of(3, 4, 5, 6), true, Reuse.WHOLE_HOTBAR, CreativeMode.MOD_RULES, true, ServerSafe.OFF, false);

	public Loadout {
		if (roles.size() != HOTBAR_SIZE || filters.size() != HOTBAR_SIZE) {
			throw new IllegalArgumentException("a loadout needs 9 roles and 9 filters");
		}
		roles = List.copyOf(roles);
		filters = List.copyOf(filters);
		pickOrder = cleanOrder(roles, pickOrder);
	}

	/** The slots that take turns: Pick slots in pick order, without those that have a filter. */
	public List<Integer> rotation() {
		return pickOrder.stream().filter(slot -> filters.get(slot).isEmpty()).toList();
	}

	/**
	 * Puts this lock on the slot, or makes the slot Free if it already has it. The filter stays,
	 * and a slot that was a Pick slot leaves the pick order.
	 */
	public Loadout toggleLock(int slot, Role lock) {
		if (!lock.isLocked()) {
			throw new IllegalArgumentException(lock + " is not a lock");
		}
		return withRole(slot, roles.get(slot) == lock ? Role.FREE : lock);
	}

	public Loadout withEnabled(boolean value) {
		return new Loadout(value, roles, filters, pickOrder, fillEmptyFirst, reuse, creative,
				shulkerPull, serverSafe, serverDecides);
	}

	/** A slot that becomes a Pick slot goes to the end of the pick order. */
	public Loadout withRole(int slot, Role role) {
		List<Role> changed = new ArrayList<>(roles);
		changed.set(slot, role);
		return new Loadout(enabled, changed, filters, pickOrder, fillEmptyFirst, reuse, creative,
				shulkerPull, serverSafe, serverDecides);
	}

	public Loadout withFilter(int slot, FilterMatcher filter) {
		List<FilterMatcher> changed = new ArrayList<>(filters);
		changed.set(slot, filter);
		return new Loadout(enabled, roles, changed, pickOrder, fillEmptyFirst, reuse, creative,
				shulkerPull, serverSafe, serverDecides);
	}

	/** Swaps a slot with the one before it (-1) or after it (1) in the {@link #rotation}, if there is one. */
	public Loadout movePick(int slot, int by) {
		int to = rotation().indexOf(slot) + by;
		if (!rotation().contains(slot) || to < 0 || to >= rotation().size()) {
			return this;
		}
		List<Integer> changed = new ArrayList<>(pickOrder);
		Collections.swap(changed, pickOrder.indexOf(slot), pickOrder.indexOf(rotation().get(to)));
		return new Loadout(enabled, roles, filters, changed, fillEmptyFirst, reuse, creative,
				shulkerPull, serverSafe, serverDecides);
	}

	public Loadout withFillEmptyFirst(boolean value) {
		return new Loadout(enabled, roles, filters, pickOrder, value, reuse, creative,
				shulkerPull, serverSafe, serverDecides);
	}

	public Loadout withReuse(Reuse value) {
		return new Loadout(enabled, roles, filters, pickOrder, fillEmptyFirst, value, creative,
				shulkerPull, serverSafe, serverDecides);
	}

	public Loadout withCreative(CreativeMode value) {
		return new Loadout(enabled, roles, filters, pickOrder, fillEmptyFirst, reuse, value,
				shulkerPull, serverSafe, serverDecides);
	}

	public Loadout withShulkerPull(boolean value) {
		return new Loadout(enabled, roles, filters, pickOrder, fillEmptyFirst, reuse, creative,
				value, serverSafe, serverDecides);
	}

	public Loadout withServerSafe(ServerSafe value) {
		return new Loadout(enabled, roles, filters, pickOrder, fillEmptyFirst, reuse, creative,
				shulkerPull, value, serverDecides);
	}

	public Loadout withServerDecides(boolean value) {
		return new Loadout(enabled, roles, filters, pickOrder, fillEmptyFirst, reuse, creative,
				shulkerPull, serverSafe, value);
	}

	private static List<Integer> cleanOrder(List<Role> roles, List<Integer> order) {
		List<Integer> clean = new ArrayList<>();
		for (int slot : order) {
			if (slot >= 0 && slot < HOTBAR_SIZE && roles.get(slot) == Role.PICK && !clean.contains(slot)) {
				clean.add(slot);
			}
		}
		for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
			if (roles.get(slot) == Role.PICK && !clean.contains(slot)) {
				clean.add(slot);
			}
		}
		return List.copyOf(clean);
	}
}
