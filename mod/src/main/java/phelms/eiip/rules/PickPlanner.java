package phelms.eiip.rules;

import java.util.List;
import java.util.Optional;
import phelms.eiip.rules.Loadout.CreativeMode;
import phelms.eiip.rules.Loadout.Reuse;
import phelms.eiip.rules.TargetChooser.Target;

/** Decides what a press of Pick Block does (DESIGN.md 4.1 and 4.4). */
public final class PickPlanner {
	public enum GameMode { SURVIVAL_OR_ADVENTURE, CREATIVE, SPECTATOR }

	/** What Shulker pull can do with the picked item, whatever the profile says. */
	public enum Pull {
		/** The item is in no carried box, or the server refuses. */
		NO,
		/** The server can pull the item out of a carried box. */
		YES,
		/** The item is in a carried box, but the server doesn't have the mod. */
		SERVER_LACKS_MOD
	}

	/**
	 * @param inventory slots 0-35, hotbar first, null for an empty slot
	 * @param selected the selected hotbar slot
	 * @param picked the picked item without block data, or null when it can't be worked out
	 * @param copyData Ctrl was held
	 * @param moving the player is moving (for Server-safe picks)
	 * @param pull whether the item can be pulled out of a carried shulker box
	 */
	public record Request(
			GameMode mode,
			List<ItemKey> inventory,
			int selected,
			ItemKey picked,
			boolean copyData,
			boolean moving,
			Pull pull) {
		public static final int INVENTORY_SIZE = 36;

		public Request {
			if (inventory.size() != INVENTORY_SIZE) {
				throw new IllegalArgumentException("expected slots 0-35");
			}
		}

		List<ItemKey> hotbar() {
			return inventory.subList(0, Loadout.HOTBAR_SIZE);
		}
	}

	private PickPlanner() {}

	public static PickPlan plan(Loadout loadout, Request request, RoundRobin pointer) {
		boolean creative = request.mode() == GameMode.CREATIVE;
		if (!loadout.enabled() || request.mode() == GameMode.SPECTATOR
				|| creative && loadout.creative() == CreativeMode.VANILLA) {
			return new PickPlan.Vanilla();
		}
		ItemKey picked = request.picked();
		Optional<Target> target = TargetChooser.choose(loadout, request.hotbar(), picked, pointer);
		if (picked == null) {
			return fallback(loadout, request, target);
		}
		if (creative && request.copyData()) {
			return copyData(request, target);
		}
		if (picked.equals(request.hotbar().get(request.selected()))) {
			return new PickPlan.Nothing(); // It is in the player's hand already.
		}

		int reused = findInHotbar(loadout, request, loadout.reuse() == Reuse.PICK_SLOTS_ONLY);
		if (reused >= 0) {
			return new PickPlan.Select(reused);
		}

		int stored = findFrom(request.inventory(), Loadout.HOTBAR_SIZE, picked);
		if (stored >= 0) {
			return target.isPresent() && mayClick(loadout, request)
					? new PickPlan.SwapFromInventory(stored, target.get())
					: fallback(loadout, request, target);
		}
		if (creative && target.isPresent()) {
			return new PickPlan.CreativePut(target.get(), roomForDisplaced(request, target.get()));
		}
		if (!creative && target.isPresent() && loadout.shulkerPull()
				&& !request.hotbar().contains(picked)) {
			if (request.pull() == Pull.YES) {
				return new PickPlan.PullFromShulker(target.get());
			}
			if (request.pull() == Pull.SERVER_LACKS_MOD && !loadout.serverDecides()) {
				return new PickPlan.ServerCannotPull();
			}
		}
		return fallback(loadout, request, target);
	}

	private static PickPlan copyData(Request request, Optional<Target> target) {
		if (target.isEmpty()) {
			return new PickPlan.Nothing();
		}
		int displacedTo = roomForDisplaced(request, target.get());
		boolean targetEmpty = request.hotbar().get(target.get().slot()) == null;
		// With the target still full, vanilla could choose another slot, even a locked one.
		return targetEmpty || displacedTo != PickPlan.NO_SLOT
				? new PickPlan.CreativeCopyData(target.get(), displacedTo)
				: new PickPlan.Nothing();
	}

	/** Step 4: select a slot holding the item, or let the server decide when that is on. */
	private static PickPlan fallback(Loadout loadout, Request request, Optional<Target> target) {
		int held = findInHotbar(loadout, request, false);
		if (held >= 0) {
			return new PickPlan.Select(held);
		}
		return loadout.serverDecides() && target.isPresent()
				? new PickPlan.LetServerDecide(target.get())
				: new PickPlan.Nothing();
	}

	/** A Pick slot holding the item, else the lowest slot that does; -1 if there is none. */
	private static int findInHotbar(Loadout loadout, Request request, boolean pickSlotsOnly) {
		ItemKey picked = request.picked();
		int other = -1;
		for (int slot = 0; picked != null && slot < Loadout.HOTBAR_SIZE; slot++) {
			if (!picked.equals(request.hotbar().get(slot))) {
				continue;
			}
			if (loadout.roles().get(slot) == Role.PICK) {
				return slot;
			}
			if (other < 0 && (!pickSlotsOnly || loadout.filters().get(slot).matches(picked))) {
				other = slot;
			}
		}
		return other;
	}

	private static boolean mayClick(Loadout loadout, Request request) {
		return switch (loadout.serverSafe()) {
			case OFF -> true;
			case STANDING_STILL -> !request.moving();
			case SELECT_ONLY -> false;
		};
	}

	private static int roomForDisplaced(Request request, Target target) {
		return request.hotbar().get(target.slot()) == null
				? PickPlan.NO_SLOT
				: findFrom(request.inventory(), Loadout.HOTBAR_SIZE, null);
	}

	/** The first slot from {@code start} holding the item; null finds an empty slot. */
	private static int findFrom(List<ItemKey> inventory, int start, ItemKey item) {
		for (int slot = start; slot < inventory.size(); slot++) {
			ItemKey held = inventory.get(slot);
			if (item == null ? held == null : item.equals(held)) {
				return slot;
			}
		}
		return PickPlan.NO_SLOT;
	}
}
