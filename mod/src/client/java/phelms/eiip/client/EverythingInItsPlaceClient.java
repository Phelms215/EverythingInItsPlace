package phelms.eiip.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import phelms.eiip.EverythingInItsPlace;
import phelms.eiip.client.marker.HudMarkers;
import phelms.eiip.client.pick.PickHandler;
import phelms.eiip.client.screen.SettingsScreen;
import phelms.eiip.config.ConfigFile;
import phelms.eiip.config.ModConfig;

/** Client entrypoint. */
public final class EverythingInItsPlaceClient implements ClientModInitializer {
	private static ModConfig config;
	private static PickHandler picks;
	private static ProfileSwitcher profiles;
	private static Runnable save;

	public static ModConfig config() {
		return config;
	}

	public static PickHandler picks() {
		return picks;
	}

	public static ProfileSwitcher profiles() {
		return profiles;
	}

	public static Screen settingsScreen(Screen parent) {
		return new SettingsScreen(parent, profiles, config, save);
	}

	@Override
	public void onInitializeClient() {
		ConfigFile file = new ConfigFile(
				FabricLoader.getInstance().getConfigDir().resolve(EverythingInItsPlace.MOD_ID + ".json"),
				EverythingInItsPlace.LOGGER::warn);
		config = file.load();
		save = () -> file.save(config);
		picks = new PickHandler(() -> config.profiles().active().loadout());
		profiles = new ProfileSwitcher(config.profiles(), save, picks::resetPointer);
		Keys.register(profiles, config, save);
		ServerSupport.register();
		HudMarkers.register(config);
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> profiles.join(listener));
	}
}
