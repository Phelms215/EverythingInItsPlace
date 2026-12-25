package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.level.block.Blocks;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.rules.Loadout;

/** Changes every per-profile setting with the mouse and keyboard, and reads each one back from the config file. */
public final class SettingsScreenTest implements FabricClientGameTest {

	private static final String LONG_ID = "nosuchmod:an_item_name_too_long_for_its_row_in_the_list";

	private ClientGameTestContext context;
	private SettingsClicks screen;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		screen = new SettingsClicks(context);
		ProfileStore profiles = EverythingInItsPlaceClient.config().profiles();
		String first = profiles.active().id();
		Loadout before = profiles.active().loadout();
		profiles.setLoadout(first, Loadout.DEFAULT);
		String second = profiles.create("A profile with a very wide name M").id();
		screen.bindKey();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			PickWorld picks = new PickWorld(context, world);
			picks.reset("creative");
			picks.give(0, "torch");
			picks.give(3, "stone 12");
			screen.open();
			roles();
			pickOrder();
			context.takeScreenshot("settings-slots");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			screen.expectScreen("Escape", null);
			for (int slot = 4; slot < 8; slot++) {
				picks.give(slot, "stone 12"); // With an empty slot, the old order would choose it too.
			}
			picks.pick(Blocks.CLAY);
			picks.expect("the new pick order counts from its start", 5,
					"torch", "-", "-", "stone", "clay", "stone", "stone", "stone", "-");
			context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
			screen.open();
			filters();
			screen.click("Behaviour", 0);
			behaviour();
			reset();
			profileArrows(profiles, first, second);
			fitsTheSmallestWindow();
			screen.click("Done", 0);
			screen.expectScreen("Done", null);
		} finally {
			screen.unbindKey();
			profiles.switchTo(first);
			profiles.delete(second);
			profiles.setLoadout(first, before);
		}
	}

	private void roles() {
		screen.click("Free", 0); // Slot 8.
		SavedConfig.expect("slot 8", "roles", roles("SOFT", "SOFT", "SOFT", "PICK", "PICK", "PICK", "PICK", "SOFT", "FREE"));
		screen.click("Soft", 3);
		SavedConfig.expect("slot 8 again", "roles",
				roles("SOFT", "SOFT", "SOFT", "PICK", "PICK", "PICK", "PICK", "HARD", "FREE"));
		screen.click("Pick", 0);
		SavedConfig.expect("slot 4 leaves the order", "pickOrder", "[5,6,7]");
		screen.click("Hard", 0);
		SavedConfig.expect("slot 8 joins it at the end", "pickOrder", "[5,6,7,8]");
	}

	private static String roles(String... roles) {
		return "[\"" + String.join("\",\"", roles) + "\"]";
	}

	private void pickOrder() {
		screen.click("7", 0);
		screen.click("<", 1);
		SavedConfig.expect("7 earlier", "pickOrder", "[5,7,6,8]");
		screen.click(">", 1);
		screen.click(">", 1);
		SavedConfig.expect("7 later, twice", "pickOrder", "[5,6,8,7]");
	}

	private void filters() {
		screen.click("-", 5);
		screen.expectScreen("slot 6's filter button", "FilterScreen");
		context.getInput().typeChars("#stairs");
		context.waitTicks(2);
		context.takeScreenshot("settings-filter-suggestions");
		screen.click("Add", 1); // The first suggestion.
		SavedConfig.expect("a suggested tag", "filters", "{\"6\":[\"#minecraft:stairs\"]}");

		screen.clickInput();
		context.getInput().typeChars(LONG_ID);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		screen.click("Add held item", 0);
		SavedConfig.expect("a typed id and the held item", "filters",
				"{\"6\":[\"#minecraft:stairs\",\"" + LONG_ID + "\",\"minecraft:torch\"]}");
		context.takeScreenshot("settings-filter");
		screen.click("Remove", 1);
		SavedConfig.expect("one removed", "filters", "{\"6\":[\"#minecraft:stairs\",\"minecraft:torch\"]}");

		screen.clickInput();
		context.getInput().typeChars("not an id!");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		SavedConfig.expect("not an id", "filters", "{\"6\":[\"#minecraft:stairs\",\"minecraft:torch\"]}");
		context.runOnClient(client -> client.gui.screen().onClose());
		screen.expectScreen("closing the filter", "SettingsScreen");
		screen.click("-", 5); // Slot 7: slot 6 now shows a count.
		screen.click("Add held item", 0);
		screen.click("Clear", 0);
		SavedConfig.expect("slot 7 cleared", "filters", "{\"6\":[\"#minecraft:stairs\",\"minecraft:torch\"]}");
		screen.click("Done", 0);
	}

	private void behaviour() {
		screen.click("Fill empty Pick slots first", 0);
		SavedConfig.expect("click", "fillEmptyFirst", "false");
		screen.click("Select a block already in", 0);
		SavedConfig.expect("click", "reuse", "\"PICK_SLOTS_ONLY\"");
		screen.click("Creative mode", 0);
		SavedConfig.expect("click", "creative", "\"VANILLA\"");
		screen.click("Pull from shulker boxes", 0);
		SavedConfig.expect("click", "shulkerPull", "false");
		screen.click("Server-safe picks", 0);
		SavedConfig.expect("click", "serverSafe", "\"STANDING_STILL\"");
		screen.click("Server-safe picks", 0);
		SavedConfig.expect("second click", "serverSafe", "\"SELECT_ONLY\"");
		screen.click("Let the server decide", 0);
		SavedConfig.expect("click", "serverDecides", "true");
		screen.click("Mod: ", 0);
		SavedConfig.expect("click", "enabled", "false");
		context.takeScreenshot("settings-behaviour");
	}

	private void reset() {
		screen.click("Reset this tab", 0);
		screen.click("No", 0);
		SavedConfig.expect("reset, then No", "serverDecides", "true");
		screen.click("Reset this tab", 0);
		screen.click("Yes", 0);
		SavedConfig.expect("behaviour reset", "serverDecides", "false");
		SavedConfig.expect("behaviour reset", "serverSafe", "\"OFF\"");
		SavedConfig.expect("the other tab is left alone", "pickOrder", "[5,6,8,7]");
		screen.click("Slots", 0);
		screen.click("Reset this tab", 0);
		screen.click("Yes", 0);
		SavedConfig.expect("slots reset", "filters", "{}");
		SavedConfig.expect("slots reset", "pickOrder", "[4,5,6,7]");
	}

	private void profileArrows(ProfileStore profiles, String first, String second) {
		for (String wanted : List.of(second, first)) {
			screen.click(wanted.equals(second) ? ">" : "<", 0);
			if (!context.computeOnClient(client -> profiles.active().id()).equals(wanted)) {
				throw new AssertionError("the profile arrows: wanted " + wanted);
			}
			if (wanted.equals(second)) {
				context.takeScreenshot("settings-long-profile-name");
			}
		}
	}

	private void fitsTheSmallestWindow() {
		screen.smallestWindow();
		screen.fits("settings-small-slots");
		screen.click("Behaviour", 0);
		screen.fits("settings-small-behaviour");
		screen.click("Slots", 0);
		screen.click("-", 0);
		screen.fits("settings-small-filter");
		screen.click("Done", 0);
		screen.normalWindow();
	}
}
