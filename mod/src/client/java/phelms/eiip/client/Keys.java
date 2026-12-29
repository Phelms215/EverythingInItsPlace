package phelms.eiip.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import phelms.eiip.EverythingInItsPlace;
import phelms.eiip.config.Display;
import phelms.eiip.config.ModConfig;
import phelms.eiip.rules.Role;

/** The mod's keys, all unbound until the player binds them in Controls (DESIGN.md 5.4). */
final class Keys {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
			Identifier.fromNamespaceAndPath(EverythingInItsPlace.MOD_ID, "main"));

	private Keys() {}

	static void register(ProfileSwitcher profiles, ModConfig config, Runnable save) {
		KeyMapping onOff = key("on_off", -1);
		KeyMapping softLock = key("soft_lock", 0);
		KeyMapping hardLock = key("hard_lock", 0);
		KeyMapping nextProfile = key("next_profile", 0);
		KeyMapping markers = key("markers", 0);
		KeyMapping settings = key("settings", 0);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) {
				return;
			}
			while (onOff.consumeClick()) {
				profiles.toggleMod(client.player);
			}
			while (softLock.consumeClick()) {
				profiles.toggleLock(client.player, Role.SOFT);
			}
			while (hardLock.consumeClick()) {
				profiles.toggleLock(client.player, Role.HARD);
			}
			while (nextProfile.consumeClick()) {
				profiles.switchBy(1);
			}
			while (markers.consumeClick()) {
				Display display = config.display();
				config.setDisplay(display.withMarkers(!display.markers()));
				save.run();
				client.player.sendOverlayMessage(Component.translatable(
						"everything-in-its-place.markers." + (display.markers() ? "off" : "on")));
			}
			while (settings.consumeClick()) {
				client.gui.setScreen(EverythingInItsPlaceClient.settingsScreen(null));
			}
		});
	}

	/** @param order the lowest is first in Controls; keys with the same one are sorted by name */
	private static KeyMapping key(String name, int order) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + EverythingInItsPlace.MOD_ID + "." + name,
				InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY, order));
	}
}
