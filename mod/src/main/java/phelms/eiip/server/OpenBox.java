package phelms.eiip.server;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * The inside of a carried shulker box while it is open. Every change goes into the box item at once:
 * a leaving player is saved before the menu closes, so writing on close would come too late.
 */
final class OpenBox extends SimpleContainer {
	private final Inventory inventory;
	private final int slot;
	private final ItemStack box;
	private ItemContainerContents written;

	/** @param contents what is in the box, as {@link CarriedBoxes#openable} gives it */
	OpenBox(Inventory inventory, int slot, NonNullList<ItemStack> contents) {
		super(contents.size());
		this.inventory = inventory;
		this.slot = slot;
		this.box = inventory.getItem(slot);
		this.written = box.get(DataComponents.CONTAINER);
		for (int i = 0; i < contents.size(); i++) {
			getItems().set(i, contents.get(i));
		}
	}

	int slot() {
		return slot;
	}

	/** Whether this very box is still where it was, and nothing else has changed what is in it. */
	@Override
	public boolean stillValid(Player player) {
		return inventory.getItem(slot) == box && CarriedBoxes.isOpenBox(box) && box.get(DataComponents.CONTAINER) == written;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		if (stillValid(inventory.player)) {
			box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
			written = box.get(DataComponents.CONTAINER);
		}
	}
}
