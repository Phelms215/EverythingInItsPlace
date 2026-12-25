package phelms.eiip.client;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import phelms.eiip.config.Profile;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.config.ServerKey;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Role;

/** Gives each server its profile on join, and remembers a switch made there (DESIGN.md 4.7). */
public final class ProfileSwitcher {
	private final Minecraft minecraft = Minecraft.getInstance();
	private final ProfileStore profiles;
	private final Runnable save;
	private final Runnable resetPointer;

	ProfileSwitcher(ProfileStore profiles, Runnable save, Runnable resetPointer) {
		this.profiles = profiles;
		this.save = save;
		this.resetPointer = resetPointer;
	}

	void join(ClientPacketListener connection) {
		String key = serverKey(connection.getServerData());
		if (key == null) {
			profiles.disconnect(); // Nothing to remember this connection by.
		} else {
			if (profiles.join(key)) {
				announce();
			}
			save.run();
		}
		resetPointer.run();
	}

	/**
	 * After leaving a server, a switch must not be remembered for it. Checked at the switch, because
	 * Fabric's disconnect event may come from the network thread, after the next server was joined.
	 */
	private void forgetServerIfLeft() {
		if (minecraft.getConnection() == null) {
			profiles.disconnect();
		}
	}

	/** Switches by hand. The server the player is on gets this profile from now on. */
	public void switchTo(String id) {
		change(store -> store.switchTo(id));
		announce();
	}

	/** To read from. Changes go through {@link #change}. */
	public ProfileStore store() {
		return profiles;
	}

	/** Changes the profiles or the remembered servers, and saves them. */
	public void change(Consumer<ProfileStore> change) {
		forgetServerIfLeft();
		Profile before = profiles.active();
		change.accept(profiles);
		save.run();
		Profile after = profiles.active();
		if (!after.id().equals(before.id()) || !after.loadout().rotation().equals(before.loadout().rotation())) {
			resetPointer.run();
		}
	}

	/** Gives a remembered server this profile: now if the player is on it, or else at the next join. */
	public void giveServer(String server, String id) {
		forgetServerIfLeft();
		if (server.equals(profiles.currentServer())) {
			switchTo(id);
		} else {
			change(store -> store.mapServer(server, id));
		}
	}

	/** Turns the mod off or on in the active profile, like the switch in the settings screen. */
	void toggleMod(LocalPlayer player) {
		edit(loadout -> loadout.withEnabled(!loadout.enabled()));
		player.sendOverlayMessage(Component.translatable(
				"everything-in-its-place.mod." + (profiles.active().loadout().enabled() ? "on" : "off")));
	}

	/** Toggles this lock on the selected hotbar slot, in the active profile. */
	void toggleLock(LocalPlayer player, Role lock) {
		int slot = player.getInventory().getSelectedSlot();
		edit(loadout -> loadout.toggleLock(slot, lock));
		Role role = profiles.active().loadout().roles().get(slot);
		player.sendOverlayMessage(Component.translatable(
				"everything-in-its-place.slot." + role.name().toLowerCase(Locale.ROOT), slot + 1));
	}

	public Profile active() {
		return profiles.active();
	}

	/** Changes the active profile's settings and saves them. */
	public void edit(UnaryOperator<Loadout> change) {
		Loadout before = profiles.active().loadout();
		Loadout after = change.apply(before);
		if (!after.equals(before)) {
			change(store -> store.setLoadout(store.active().id(), after));
		}
	}

	/** Switches to the profile this many places further in the list, wrapping around. */
	public void switchBy(int places) {
		switchTo(profiles.neighbour(places).id());
	}

	private void announce() {
		if (minecraft.player != null) {
			minecraft.player.sendOverlayMessage(
					Component.translatable("everything-in-its-place.profile", profiles.active().name()));
		}
	}

	private String serverKey(ServerData server) {
		if (minecraft.hasSingleplayerServer()) {
			return ServerKey.SINGLEPLAYER;
		}
		if (server == null) {
			return null;
		}
		return switch (server.type()) {
			case LAN -> ServerKey.lan(server.ip);
			case REALM -> ServerKey.realms(server.name);
			case OTHER -> ServerKey.of(server.ip);
		};
	}
}
