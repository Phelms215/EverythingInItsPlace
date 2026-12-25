package phelms.eiip.gametest;

import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.client.ServerSupport;
import phelms.eiip.client.ServerSupport.State;
import phelms.eiip.network.HelloPayload;
import phelms.eiip.network.HelloPayload.Access;

/** The server part's hello, and what the settings screen makes of it. */
public final class HandshakeTest implements FabricClientGameTest {
	private ClientGameTestContext context;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		expect("on the main menu", State.NOT_CONNECTED);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			expect("in singleplayer", State.ALLOWED);
			for (Access access : Access.values()) {
				hello(world, HelloPayload.PROTOCOL, access);
				expect("told " + access, State.valueOf(access.name()));
				screen(access.name());
			}
			hello(world, 2, Access.ALLOWED);
			expect("another protocol", State.OTHER_VERSION);
			screen("OTHER_VERSION");
		}
		expect("back on the main menu", State.NOT_CONNECTED);

		Properties settings = new Properties();
		settings.setProperty("server-ip", "127.0.0.1");
		settings.setProperty("server-port", "25599");
		settings.setProperty("online-mode", "false");
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(settings)) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				expect("on a dedicated server", State.ALLOWED);
			}
		}
	}

	private void hello(TestSingleplayerContext world, int protocol, Access access) {
		world.getServer().runOnServer(server -> ServerPlayNetworking.send(PickWorld.player(server),
				new HelloPayload(protocol, access, 4)));
	}

	private void expect(String what, State wanted) {
		context.waitTicks(5);
		State found = context.computeOnClient(client -> ServerSupport.state());
		if (found != wanted) {
			throw new AssertionError(what + ": wanted " + wanted + ", found " + found);
		}
	}

	private void screen(String state) {
		context.runOnClient(client -> client.gui.setScreen(EverythingInItsPlaceClient.settingsScreen(null)));
		SettingsClicks clicks = new SettingsClicks(context);
		clicks.click("Behaviour", 0);
		clicks.smallestWindow();
		context.takeScreenshot("server-line-" + state);
		clicks.normalWindow();
		clicks.click("Done", 0);
	}
}
