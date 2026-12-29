package phelms.eiip.server;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Opens a shulker box that is right-clicked in the player's own inventory (DESIGN.md 6.4).
 * Only that player is told: no sound, game event or angry piglin, unlike a placed box.
 */
public final class ShulkerOpen {
	private static final int RIGHT = 1;

	private final ServerConfig config;

	public ShulkerOpen(ServerConfig config) {
		this.config = config;
	}

	/** Whether the server lets its players open boxes; each can still turn it off for themselves. */
	public boolean allowed() {
		return config.allowOpen();
	}

	/** Handles a click that vanilla has found valid. False leaves it to vanilla. */
	public boolean click(ServerPlayer player, int slotIndex, int button, ContainerInput input) {
		GameType mode = player.gameMode();
		if (!allowed() || PlayerChoices.openOff(player) || input != ContainerInput.PICKUP || button != RIGHT || slotIndex < 0
				|| player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
				|| mode != GameType.SURVIVAL && mode != GameType.ADVENTURE) {
			return false;
		}
		Inventory inventory = player.getInventory();
		Slot slot = player.inventoryMenu.getSlot(slotIndex);
		if (slot.container != inventory) {
			return false;
		}
		ItemStack box = slot.getItem();
		NonNullList<ItemStack> contents = CarriedBoxes.openable(box).orElse(null);
		if (contents == null) {
			return false;
		}
		// The client already shows the box on the cursor. Once another menu is open, it can't be told otherwise.
		player.inventoryMenu.sendAllDataToRemote();
		player.openMenu(new SimpleMenuProvider((id, own, user) ->
				new OpenBoxMenu(id, own, new OpenBox(own, slot.getContainerSlot(), contents)), box.getHoverName()));
		return true;
	}
}
