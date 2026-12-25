package phelms.eiip.rules;

import java.util.List;

/**
 * The hard lock (DESIGN.md 4.5 and 5.3): blocks whatever would take a hard-locked slot's item
 * out of the slot. An empty slot has nothing to protect, so it can always be filled.
 */
public final class ClickGuard {
	/** Vanilla's container inputs. */
	public enum Input { PICKUP, QUICK_MOVE, SWAP, CLONE, THROW, QUICK_CRAFT, PICKUP_ALL }

	/**
	 * @param hotbarSlot the clicked slot's hotbar index, or -1 for any other slot
	 * @param button the click's button; for SWAP, the hotbar index or 40 for the offhand
	 * @param cursor the item on the cursor, or null
	 * @param roomInSlot the clicked slot's stack isn't full
	 */
	public record Click(Input input, int hotbarSlot, int button, ItemKey cursor, boolean roomInSlot) {}

	private ClickGuard() {}

	/** @param hotbar 9 items, null for an empty slot */
	public static boolean allows(List<Role> roles, List<ItemKey> hotbar, Click click) {
		boolean onProtected = protects(roles, hotbar, click.hotbarSlot());
		return switch (click.input()) {
			// Allowed only when it merges more of the same item in.
			case PICKUP -> !onProtected
					|| hotbar.get(click.hotbarSlot()).equals(click.cursor()) && click.roomInSlot();
			case QUICK_MOVE, THROW -> !onProtected;
			case SWAP -> !onProtected && !protects(roles, hotbar, click.button());
			case PICKUP_ALL -> !collectsFromProtected(roles, hotbar, click.cursor());
			case CLONE, QUICK_CRAFT -> true;
		};
	}

	/** Whether Q, Ctrl+Q and the offhand swap are blocked while this slot is selected. */
	public static boolean protects(List<Role> roles, List<ItemKey> hotbar, int slot) {
		return slot >= 0 && slot < Loadout.HOTBAR_SIZE && roles.get(slot) == Role.HARD && hotbar.get(slot) != null;
	}

	private static boolean collectsFromProtected(List<Role> roles, List<ItemKey> hotbar, ItemKey cursor) {
		for (int slot = 0; cursor != null && slot < Loadout.HOTBAR_SIZE; slot++) {
			if (protects(roles, hotbar, slot) && cursor.equals(hotbar.get(slot))) {
				return true;
			}
		}
		return false;
	}
}
