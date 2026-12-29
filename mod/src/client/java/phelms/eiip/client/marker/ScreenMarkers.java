package phelms.eiip.client.marker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.Slot;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.client.lock.HardLock;
import phelms.eiip.config.ModConfig;

/** Markers on the hotbar row of every inventory screen (DESIGN.md 4.8). */
public final class ScreenMarkers {
	private ScreenMarkers() {}

	/** @param x the left of the item, not of the slot around it */
	public static void draw(GuiGraphicsExtractor graphics, Slot slot, int x, int y) {
		ModConfig config = EverythingInItsPlaceClient.config();
		LocalPlayer player = Minecraft.getInstance().player;
		if (!config.display().markers() || !config.display().screens() || player == null || player.isSpectator()) {
			return;
		}
		int hotbar = HardLock.hotbarIndex(slot, player.getInventory());
		if (hotbar >= 0) {
			SlotMarkers.draw(graphics, config, hotbar, x, y);
		}
	}
}
