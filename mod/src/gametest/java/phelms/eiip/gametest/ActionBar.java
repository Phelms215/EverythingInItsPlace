package phelms.eiip.gametest;

import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;

/** Reads the line above the hotbar. */
final class ActionBar {
	private ActionBar() {}

	/** The line stays when a world closes, so a check for silence clears it first. */
	static void clear(Minecraft client) {
		client.gui.hud.setOverlayMessage(Component.empty(), false);
	}

	static String text(Minecraft client) {
		try {
			Field field = Hud.class.getDeclaredField("overlayMessageString");
			field.setAccessible(true);
			Component message = (Component) field.get(client.gui.hud);
			return message == null ? "" : message.getString();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
