package phelms.eiip.gametest;

import java.util.List;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.Profile;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.config.ProfileStore.NewServerRule;

/** The design's real-client check 14. One server under two addresses counts as servers A and B. */
public final class ProfileTest implements FabricClientGameTest {
	private static final String PORT = "25599";
	private static final String A = "localhost:" + PORT;
	private static final String B = "127.0.0.1:" + PORT;

	private ClientGameTestContext context;
	private ProfileStore profiles;
	private String first;
	private String mining;
	private String building;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		profiles = EverythingInItsPlaceClient.config().profiles();
		first = profiles.active().id();
		mining = profiles.create("Mining").id();
		building = profiles.create("Building").id();
		for (String server : List.copyOf(profiles.servers().keySet())) {
			profiles.forgetServer(server);
		}
		try {
			eachServerKeepsItsProfile();
		} finally {
			profiles.setNewServerRule(NewServerRule.DEFAULT_PROFILE);
			profiles.switchTo(first);
			profiles.delete(mining);
			profiles.delete(building);
		}
	}

	private void eachServerKeepsItsProfile() {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			active("singleplayer, the first time", "Default");
			announced(""); // Nothing changed, so nothing is said.
			switchingStartsThePickOrderOver(new PickWorld(context, world));
		}
		switchTo(mining); // On the main menu this is only the last used profile.

		Properties settings = new Properties();
		settings.setProperty("server-ip", "127.0.0.1");
		settings.setProperty("server-port", PORT);
		settings.setProperty("online-mode", "false");
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(settings)) {
			on(A, () -> {
				active("a new server gets the default profile", "Default");
				announced("Profile: Default");
				switchTo(mining);
				announced("Profile: Mining");
			});
			on(B, () -> {
				active("another new server", "Default");
				switchTo(building);
			});
			on(A, () -> {
				active("server A again", "Mining");
				announced("Profile: Mining");
				context.takeScreenshot("check-14-profile-on-join");
			});
			on(B, () -> active("server B again", "Building"));

			profiles.forgetServer(A);
			profiles.setNewServerRule(NewServerRule.LAST_USED);
			on(A, () -> {
				active("a new server under the other rule", "Building");
				announced("");
			});
		}
		saved("\"" + A + "\": \"" + building + "\"");
		saved("\"" + B + "\": \"" + building + "\"");

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			active("singleplayer again, another world", "Default");
		}
	}

	/** Four full pick slots: without the reset, the second pick would go to 5. */
	private void switchingStartsThePickOrderOver(PickWorld world) {
		world.reset("creative");
		for (int slot = 3; slot < 7; slot++) {
			world.give(slot, "torch");
		}
		world.pick(Blocks.STONE);
		world.expect("before the switch", 4, "-", "-", "-", "stone", "torch", "torch", "torch", "-", "-");
		switchTo(mining);
		world.pick(Blocks.CLAY);
		world.expect("after the switch", 4, "-", "-", "-", "clay", "torch", "torch", "torch", "-", "-");
		switchTo(first);
	}

	private void switchTo(String id) {
		context.runOnClient(client -> EverythingInItsPlaceClient.profiles().switchTo(id));
	}

	/** Joins this address the way the multiplayer screen does, runs the check and leaves. */
	private void on(String address, Runnable check) {
		context.runOnClient(ActionBar::clear);
		context.runOnClient(client -> ConnectScreen.startConnecting(client.gui.screen(), client,
				ServerAddress.parseString(address), new ServerData("Test", address, ServerData.Type.OTHER), false, null));
		context.waitFor(client -> client.player != null && client.level != null && client.gui.screen() == null, 600);
		check.run();
		context.runOnClient(client -> client.disconnectFromWorld(Component.literal("")));
		context.waitFor(client -> client.level == null, 600);
		context.setScreen(TitleScreen::new);
	}

	private void active(String what, String wanted) {
		Profile active = context.computeOnClient(client -> profiles.active());
		if (!active.name().equals(wanted)) {
			throw new AssertionError(what + ": wanted " + wanted + ", found " + active.name());
		}
	}

	private void announced(String wanted) {
		String shown = context.computeOnClient(client -> ActionBar.text(client));
		if (!shown.equals(wanted)) {
			throw new AssertionError("wanted the action bar to say " + wanted + ", found " + shown);
		}
	}

	private static void saved(String wanted) {
		if (!SavedConfig.text().contains(wanted)) {
			throw new AssertionError("not in the config file: " + wanted + "\n" + SavedConfig.text());
		}
	}
}
