package phelms.eiip.client.lock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.client.mixin.SlotWrapperAccessor;
import phelms.eiip.client.pick.StackKey;
import phelms.eiip.rules.ClickGuard;
import phelms.eiip.rules.Loadout;

/** Asks the active profile's hard locks what may leave the hotbar (DESIGN.md 4.5 and 5.3). */
public final class HardLock {
	private static final int NOT_IN_HOTBAR = -1;

	private HardLock() {}

	/** Whether the item in the selected slot has to stay there: no Q, Ctrl+Q or offhand swap. */
	public static boolean holdsSelected(Inventory inventory) {
		return holds(inventory, inventory.getSelectedSlot());
	}

	/** Whether this inventory slot is hard-locked with an item in it. */
	public static boolean holds(Inventory inventory, int slot) {
		Loadout loadout = loadout();
		return loadout.enabled()
				&& ClickGuard.protects(loadout.roles(), StackKey.of(inventory.getNonEquipmentItems()), slot);
	}

	/** The same for a slot in any menu. */
	public static boolean holds(Slot slot) {
		Inventory inventory = Minecraft.getInstance().player.getInventory();
		return holds(inventory, hotbarIndex(slot, inventory));
	}

	/** Whether a click in the open screen may go ahead; the slot is null for a click outside the slots. */
	public static boolean allowsClick(Slot slot, int button, ContainerInput input) {
		LocalPlayer player = Minecraft.getInstance().player;
		Loadout loadout = loadout();
		if (player == null || !loadout.enabled()) {
			return true;
		}
		Inventory inventory = player.getInventory();
		ItemStack held = slot == null ? ItemStack.EMPTY : slot.getItem();
		boolean room = slot != null && held.getCount() < slot.getMaxStackSize(held);
		return ClickGuard.allows(loadout.roles(), StackKey.of(inventory.getNonEquipmentItems()), new ClickGuard.Click(
				ClickGuard.Input.valueOf(input.name()), hotbarIndex(slot, inventory), button,
				StackKey.of(player.containerMenu.getCarried()), room));
	}

	/**
	 * Whether the player's own menu has this stack in this slot. The creative screen changes a
	 * slot and then sends it; when a hard lock stopped the change, there is nothing to send.
	 */
	public static boolean isInSlot(ItemStack stack, int menuSlot) {
		return ItemStack.matches(stack, Minecraft.getInstance().player.inventoryMenu.getSlot(menuSlot).getItem());
	}

	private static Loadout loadout() {
		return EverythingInItsPlaceClient.config().profiles().active().loadout();
	}

	/** The hotbar slot (0-8) this slot of any menu shows, or a negative number. */
	public static int hotbarIndex(Slot slot, Inventory inventory) {
		Slot real = slot instanceof SlotWrapperAccessor wrapper ? wrapper.eiip$target() : slot;
		return real != null && real.container == inventory && Inventory.isHotbarSlot(real.getContainerSlot())
				? real.getContainerSlot()
				: NOT_IN_HOTBAR;
	}
}
