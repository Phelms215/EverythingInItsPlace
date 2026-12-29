package phelms.eiip.server;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Vanilla's shulker box menu, so any client can show it. The open box itself can't be moved. */
public final class OpenBoxMenu extends ShulkerBoxMenu {
	private final OpenBox box;

	OpenBoxMenu(int id, Inventory inventory, OpenBox box) {
		super(id, inventory, box);
		this.box = box;
		// Not there for a box in the off hand, which this menu doesn't show.
		findSlot(inventory, box.slot()).ifPresent(index -> slots.set(index, new FixedSlot(slots.get(index))));
	}

	@Override
	public void clicked(int slot, int button, ContainerInput input, Player player) {
		// A number key or F names the box by its place in the inventory, not by a slot of this menu.
		if (slot >= 0 && slots.get(slot) instanceof FixedSlot || input == ContainerInput.SWAP && button == box.slot()) {
			return;
		}
		super.clicked(slot, button, input, player);
		box.setChanged();
	}

	private static final class FixedSlot extends Slot {
		FixedSlot(Slot slot) {
			super(slot.container, slot.getContainerSlot(), slot.x, slot.y, slot.getSection());
			index = slot.index;
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}
	}
}
