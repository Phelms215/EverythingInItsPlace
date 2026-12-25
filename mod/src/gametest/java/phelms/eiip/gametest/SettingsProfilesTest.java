package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.ConfigFile;
import phelms.eiip.config.Profile;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.config.ProfileStore.NewServerRule;

/** Every operation on the Profiles tab. Each result is read by loading the config file, as a restart would. */
public final class SettingsProfilesTest implements FabricClientGameTest {
	private static final String SERVER = "play.example.net";

	private ClientGameTestContext context;
	private SettingsClicks screen;
	private ProfileStore profiles;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		screen = new SettingsClicks(context);
		profiles = EverythingInItsPlaceClient.config().profiles();
		String first = profiles.active().id();
		forgetServers();
		screen.bindKey();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.runOnClient(client -> profiles.mapServer(SERVER, first));
			screen.open();
			screen.click("Profiles", 0);
			managing();
			rulesAndServers();
			deleting();
			reset();
			fitsTheSmallestWindow();
		} finally {
			screen.unbindKey();
			profiles.setNewServerRule(NewServerRule.DEFAULT_PROFILE);
			profiles.setAutoSwitch(true);
			profiles.switchTo(first);
			for (Profile profile : List.copyOf(profiles.profiles())) {
				if (!profile.id().equals(first)) {
					profiles.delete(profile.id());
				}
			}
			forgetServers();
		}
	}

	private void forgetServers() {
		List.copyOf(profiles.servers().keySet()).forEach(profiles::forgetServer);
	}

	private void managing() {
		screen.click("New", 0);
		context.getInput().typeChars("Mining");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		expect("New", "[Default] Mining*", "singleplayer=Mining play.example.net=Default");

		screen.click("New", 0);
		context.getInput().typeChars("mining");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.takeScreenshot("settings-name-taken");
		screen.expectScreen("a name that is taken", "NameScreen");
		screen.click("Cancel", 0);
		expect("Cancel", "[Default] Mining*", "singleplayer=Mining play.example.net=Default");

		screen.click("Duplicate", 0);
		expect("Duplicate", "[Default] Mining Mining (2)*", "singleplayer=Mining (2) play.example.net=Default");

		screen.click("Rename", 0);
		context.getInput().typeChars("b");
		screen.click("Done", 0);
		expect("Rename", "[Default] Mining Mining (2)b*", "singleplayer=Mining (2)b play.example.net=Default");

		screen.click("Make this the default", 0);
		expect("default", "Default Mining [Mining (2)b]*", "singleplayer=Mining (2)b play.example.net=Default");
		context.takeScreenshot("settings-profiles");
	}

	private void rulesAndServers() {
		screen.click("Switch on join", 0);
		screen.click("On a new server", 0);
		ProfileStore saved = load();
		if (saved.autoSwitch() || saved.newServerRule() != NewServerRule.LAST_USED) {
			throw new AssertionError("the join rules were not saved");
		}

		screen.click("Default", 0); // The other server's profile: only the next join changes.
		expect("another server", "Default Mining [Mining (2)b]*", "singleplayer=Mining (2)b play.example.net=Mining");
		screen.click("Mining (2)b", 0); // This server's profile: changes at once.
		expect("this server", "Default* Mining [Mining (2)b]", "singleplayer=Default play.example.net=Mining");
		screen.click("Forget", 1);
		expect("Forget", "Default* Mining [Mining (2)b]", "singleplayer=Default");
	}

	private void deleting() {
		screen.click("<", 0);
		expect("the last profile", "Default Mining [Mining (2)b]*", "singleplayer=Mining (2)b");
		screen.click("Delete", 0);
		context.takeScreenshot("settings-delete");
		screen.click("No", 0);
		expect("Delete, then No", "Default Mining [Mining (2)b]*", "singleplayer=Mining (2)b");
		screen.click("Delete", 0);
		screen.click("Yes", 0);
		expect("Delete, then Yes", "[Default]* Mining", "");
	}

	private void reset() {
		screen.click("Reset this tab", 0);
		screen.click("Yes", 0);
		ProfileStore saved = load();
		if (!saved.autoSwitch() || saved.newServerRule() != NewServerRule.DEFAULT_PROFILE) {
			throw new AssertionError("the join rules were not reset");
		}
		expect("reset keeps the profiles", "[Default]* Mining", "");
	}

	private void fitsTheSmallestWindow() {
		context.runOnClient(client -> {
			profiles.mapServer(SERVER, profiles.active().id());
			profiles.mapServer("a-server-with-a-very-long-address.example.net:25599", profiles.active().id());
		});
		screen.smallestWindow();
		screen.fits("settings-small-profiles");
		screen.click("New", 0);
		screen.fits("settings-small-name");
		screen.click("Cancel", 0);
		screen.normalWindow();
	}

	private static ProfileStore load() {
		return new ConfigFile(FabricLoader.getInstance().getConfigDir().resolve("everything-in-its-place.json"),
				message -> {
					throw new AssertionError("loading the file: " + message);
				}).load().profiles();
	}

	/** Profile names in order, with [ ] around the default and * after the active one; then the servers. */
	private void expect(String what, String wantedProfiles, String wantedServers) {
		String wanted = wantedProfiles + " | " + wantedServers;
		String shown = context.computeOnClient(client -> describe(profiles));
		String saved = describe(load());
		if (!shown.equals(wanted) || !saved.equals(wanted)) {
			throw new AssertionError(what + "\n  wanted " + wanted + "\n  client " + shown + "\n  file " + saved);
		}
	}

	private static String describe(ProfileStore store) {
		String profiles = store.profiles().stream().map(p ->
				(p.id().equals(store.defaultProfile().id()) ? "[" + p.name() + "]" : p.name())
						+ (p.id().equals(store.active().id()) ? "*" : "")).collect(Collectors.joining(" "));
		String servers = store.servers().entrySet().stream().map(e -> e.getKey() + "=" + store.profiles().stream()
				.filter(p -> p.id().equals(e.getValue())).findFirst().orElseThrow().name()).collect(Collectors.joining(" "));
		return profiles + " | " + servers;
	}
}
