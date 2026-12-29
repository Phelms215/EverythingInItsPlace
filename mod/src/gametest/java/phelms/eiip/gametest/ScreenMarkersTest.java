package phelms.eiip.gametest;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTabs;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.Display;
import phelms.eiip.config.ModConfig;
import phelms.eiip.rules.FilterEntry;
import phelms.eiip.rules.FilterMatcher;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Role;

/** The design's real-client check 16 in inventory screens. Slot n holds n + 1 stone, and is found by that. */
public final class ScreenMarkersTest implements FabricClientGameTest {
	private static final int PICK = 0x55FF55;
	private static final int FILTER = 0x55AAFF;
	private static final int SOFT = 0xFFAA00;
	private static final int HARD = 0xFF5555;
	private static final int[] MARKERS = {PICK, FILTER, SOFT, HARD};
	/** By slot: soft, hard, Pick, filter, then Free. */
	private static final int[] COLORS = {SOFT, HARD, PICK, FILTER};
	private static final int LEFT = -8;
	private static final int UNDER = 9;

	private ClientGameTestContext context;
	private ModConfig config;
	private Screens screens;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		config = EverythingInItsPlaceClient.config();
		screens = new Screens(context);
		var profiles = config.profiles();
		Loadout before = profiles.active().loadout();
		Loadout loadout = before;
		List<Role> roles = List.of(Role.SOFT, Role.HARD, Role.PICK, Role.PICK);
		for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
			loadout = loadout.withRole(slot, slot < roles.size() ? roles.get(slot) : Role.FREE);
		}
		loadout = loadout.withFilter(3, new FilterMatcher(List.of(FilterEntry.parse("minecraft:stone").orElseThrow())));
		profiles.setLoadout(profiles.active().id(), loadout);
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			world.reset("survival");
			for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
				world.give(slot, "stone " + (slot + 1));
			}
			world.give(9, "stone 20");
			screens.open(options -> options.keyInventory);
			markers("inventory", true);
			carried();
			hidden(loadout);
			screens.close();

			world.placeLootChest();
			screens.open(options -> options.keyUse);
			markers("chest", true);
			screens.close();

			world.command("gamemode creative @a");
			context.waitFor(client -> client.player.hasInfiniteMaterials());
			screens.open(options -> options.keyInventory);
			screens.openCreativeTab(CreativeModeTabs.BUILDING_BLOCKS);
			markers("creative blocks", true);
			screens.openCreativeTab(CreativeModeTabs.INVENTORY);
			markers("creative inventory", true);
			screens.close();

			world.command("gamemode spectator @a");
			context.waitFor(client -> client.player.isSpectator());
			screens.open(options -> options.keyInventory);
			markers("spectator", false);
			screens.close();
		} finally {
			config.setDisplay(Display.DEFAULT);
			profiles.setLoadout(profiles.active().id(), before);
		}
	}

	/** A stack on the cursor covers the marker of the slot it is over. */
	private void carried() {
		screens.click(Screens.showing("stone 20"));
		double[] at = screens.center(slot(2));
		int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
		context.getInput().setCursorPos(at[0], at[1] + UNDER * scale);
		context.waitTicks(2);
		if (color(shot("screen-carried"), at, 0, UNDER) == PICK) {
			throw new AssertionError("a marker is drawn over the stack on the cursor");
		}
		context.getInput().setCursorPos(1, 1);
		context.waitTicks(2);
		if (color(shot("screen-carried-away"), at, 0, UNDER) != PICK) {
			throw new AssertionError("no marker once the cursor is away");
		}
		screens.click(slot -> slot.getContainerSlot() == 9 && slot.getItem().isEmpty());
	}

	private void hidden(Loadout loadout) {
		config.setDisplay(Display.DEFAULT.withScreens(false));
		markers("markers off", false);
		config.setDisplay(Display.DEFAULT.withMarkers(false));
		markers("all markers off", false);
		config.setDisplay(Display.DEFAULT.withHud(false));
		markers("only the hotbar's markers off", true);
		config.setDisplay(Display.DEFAULT);
		var profiles = config.profiles();
		profiles.setLoadout(profiles.active().id(), loadout.withEnabled(false));
		markers("mod off", false);
		profiles.setLoadout(profiles.active().id(), loadout);
	}

	private static Predicate<Slot> slot(int hotbar) {
		return Screens.showing("stone " + (hotbar + 1));
	}

	private void markers(String what, boolean shown) {
		context.getInput().setCursorPos(1, 1);
		context.waitTicks(2);
		BufferedImage shot = shot("screen-" + what.replaceAll("[^a-z]+", "-"));
		for (int hotbar = 0; hotbar < Loadout.HOTBAR_SIZE; hotbar++) {
			double[] at = screens.center(slot(hotbar));
			for (int marker : MARKERS) {
				boolean wanted = shown && hotbar < COLORS.length && COLORS[hotbar] == marker;
				expect(what + ", slot " + (hotbar + 1), shot, at, LEFT, UNDER, marker, wanted);
			}
		}
		expect(what + ", soft lock's icon", shot, screens.center(slot(0)), -4, -5, SOFT, shown);
		expect(what + ", hard lock's icon", shot, screens.center(slot(1)), -4, -5, HARD, shown);
		if (what.equals("inventory")) {
			for (int marker : MARKERS) {
				expect("a slot outside the hotbar", shot, screens.center(Screens.showing("stone 20")), LEFT, UNDER, marker, false);
			}
		}
	}

	private static void expect(String what, BufferedImage shot, double[] at, int x, int y, int color, boolean wanted) {
		int found = color(shot, at, x, y);
		if ((found == color) != wanted) {
			throw new AssertionError(String.format("%s: %s #%06X, found #%06X", what, wanted ? "wanted" : "didn't want",
					color, found));
		}
	}

	/** The colour this many GUI pixels from the middle of a slot. The test window has GUI scale 2. */
	private static int color(BufferedImage shot, double[] at, int x, int y) {
		return shot.getRGB((int) at[0] + x * 2 + 1, (int) at[1] + y * 2 + 1) & 0xFFFFFF;
	}

	private BufferedImage shot(String name) {
		int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
		if (scale != 2) {
			throw new AssertionError("wanted GUI scale 2, found " + scale);
		}
		try {
			return ImageIO.read(context.takeScreenshot(name).toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
