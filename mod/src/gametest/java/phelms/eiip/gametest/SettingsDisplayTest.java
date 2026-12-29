package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.api.ModMenuApi;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.Display;
import phelms.eiip.rules.Loadout;

/** The Display tab, on the main menu: every setting is saved and changes the preview. */
public final class SettingsDisplayTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private SettingsClicks screen;
	private int[] preview;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		screen = new SettingsClicks(context);
		var profiles = EverythingInItsPlaceClient.config().profiles();
		Loadout before = profiles.active().loadout();
		open();
		screen.expectScreen("from the main menu", "SettingsScreen");
		otherTabsWithoutAWorld();
		screen.click("Display", 0);
		preview = preview("settings-display");
		styles();
		colors();
		reset();
		screen.smallestWindow();
		screen.fits("settings-small-display");
		screen.normalWindow();
		screen.click("Done", 0);
		screen.expectScreen("Done", "TitleScreen");
		profiles.setLoadout(profiles.active().id(), before);
	}

	/** Through Mod Menu's entry point when it is installed. */
	private void open() {
		context.runOnClient(client -> {
			Screen title = new TitleScreen();
			Screen settings = EverythingInItsPlaceClient.settingsScreen(title);
			if (FabricLoader.getInstance().isModLoaded("modmenu")) {
				settings = FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class).stream()
						.filter(e -> e.getProvider().getMetadata().getId().equals("everything-in-its-place"))
						.findFirst().orElseThrow().getEntrypoint().getModConfigScreenFactory().create(title);
			}
			client.gui.setScreen(settings);
		});
	}

	private void otherTabsWithoutAWorld() {
		screen.click("-", 3);
		context.getInput().typeChars("stone");
		context.waitTicks(2);
		context.takeScreenshot("settings-main-menu-suggestions");
		screen.click("Add", 1);
		context.takeScreenshot("settings-main-menu-filter");
		SavedConfig.expect("a filter from the main menu", "filters", "{\"4\":[\"minecraft:stone\"]}");
		screen.click("Clear", 0);
		screen.click("Done", 0);
		screen.click("Behaviour", 0);
		context.takeScreenshot("settings-main-menu-behaviour");
		screen.click("Profiles", 0);
	}

	private void styles() {
		change("Icon", "icon", "false", true);
		change("Frame", "frame", "true", true);
		change("Underline", "underline", "false", true);
		change("Tint", "tint", "true", true);
		change("Show markers", "markers", "false", false);
		change("On the hotbar", "hud", "false", false);
		change("In inventories", "screens", "false", false);
		screen.clickSliderStart("Tint: ");
		changed("Tint opacity", "tintOpacity", "16", true);
		screen.clickSliderStart("Markers: ");
		changed("Marker opacity", "markerOpacity", "16", true);
	}

	private void colors() {
		String[] presets = {"#55AAFF", "#FFAA00", "#FF5555", "#FFFF55"};
		for (int i = 0; i < 4; i++) {
			screen.click("", i);
			changed("preset " + i, "colors", colors(presets, i + 1), true);
		}
		String[] typed = presets.clone();
		for (int i = 0; i < 4; i++) {
			screen.clickInput(i);
			context.runOnClient(client -> ((EditBox) client.gui.screen().getFocused())
					.moveCursorToEnd(false));
			context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			changed("half a colour", "colors", colors(typed, 4), false);
			context.getInput().typeChars("7");
			typed[i] = typed[i].substring(0, 6) + "7";
			changed("typed " + i, "colors", colors(typed, 4), false);
		}
		context.takeScreenshot("settings-display-changed");
	}

	/** The first few changed, the others as they are by default. */
	private static String colors(String[] changed, int count) {
		String[] names = {"PICK", "FILTER", "SOFT", "HARD"};
		String[] all = {"#55FF55", "#55AAFF", "#FFAA00", "#FF5555"};
		System.arraycopy(changed, 0, all, 0, count);
		StringBuilder json = new StringBuilder("{");
		for (int i = 0; i < 4; i++) {
			json.append(i == 0 ? "" : ",").append("\"").append(names[i]).append("\":\"").append(all[i]).append("\"");
		}
		return json.append("}").toString();
	}

	private void reset() {
		screen.click("Reset this tab", 0);
		screen.click("Yes", 0);
		context.waitTicks(2);
		if (!EverythingInItsPlaceClient.config().display().equals(Display.DEFAULT)) {
			throw new AssertionError("not reset: " + EverythingInItsPlaceClient.config().display());
		}
		SavedConfig.expectDisplay("reset", "tint", "false");
	}

	private void change(String button, String key, String wanted, boolean inPreview) {
		screen.click(button, 0);
		changed(button, key, wanted, inPreview);
	}

	/** Checks the file, and whether the preview looks different from before. */
	private void changed(String what, String key, String wanted, boolean inPreview) {
		context.waitTicks(2);
		SavedConfig.expectDisplay(what, key, wanted);
		int[] now = preview("settings-display-preview");
		if (inPreview && Arrays.equals(now, preview)) {
			throw new AssertionError(what + " didn't change the preview");
		}
		preview = now;
	}

	/** The pixels of the preview row, which is 112 to 134 below the top of the tab, 62 down the screen. */
	private int[] preview(String screenshot) {
		var file = context.takeScreenshot(screenshot);
		try {
			BufferedImage image = ImageIO.read(file.toFile());
			int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
			int left = image.getWidth() / 2 - 85 * scale;
			return image.getRGB(left, 172 * scale, 210 * scale, 26 * scale, null, 0, 210 * scale);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
