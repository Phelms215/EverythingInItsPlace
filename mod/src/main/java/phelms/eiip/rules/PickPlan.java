package phelms.eiip.rules;

/** What one press of Pick Block should do. The client carries it out. */
public sealed interface PickPlan {
	/** Stands for "no slot" where a displaced item has nowhere to go, or nothing is displaced. */
	int NO_SLOT = -1;

	/** Leave this press to vanilla. */
	record Vanilla() implements PickPlan {}

	/** Do nothing, silently. */
	record Nothing() implements PickPlan {}

	/** Move the selector to a slot that already holds the item. */
	record Select(int slot) implements PickPlan {}

	/** Swap a main-inventory slot (9-35) with the target, then select the target. */
	record SwapFromInventory(int inventorySlot, TargetChooser.Target target) implements PickPlan {}

	/** Creative: put a new copy in the target. The old item goes to displacedTo, or is overwritten. */
	record CreativePut(TargetChooser.Target target, int displacedTo) implements PickPlan {}

	/**
	 * Creative Ctrl+pick: move the target's item to displacedTo (NO_SLOT when the target is
	 * already empty), select the target, then let the server fill it with the block's data.
	 */
	record CreativeCopyData(TargetChooser.Target target, int displacedTo) implements PickPlan {}

	/** Ask the server to pull the item out of a carried shulker box into the target. */
	record PullFromShulker(TargetChooser.Target target) implements PickPlan {}

	/** Do nothing, but say that the item is in a carried shulker box and this server can't pull it out. */
	record ServerCannotPull() implements PickPlan {}

	/** Select the target, then send the vanilla pick packet without block data. */
	record LetServerDecide(TargetChooser.Target target) implements PickPlan {}
}
