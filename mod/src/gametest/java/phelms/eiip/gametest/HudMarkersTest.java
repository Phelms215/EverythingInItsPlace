package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.Display;
import phelms.eiip.config.ModConfig;
import phelms.eiip.rules.FilterEntry;
import phelms.eiip.rules.FilterMatcher;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Role;

/** The design's real-client check 16 on the hotbar: reads the markers' pixels from screenshots. */
public final class HudMarkersTest implements FabricClientGameTest {
	private static final int PICK = 0x55FF55;
	private static final int FILTER = 0x55AAFF;
	private static final int SOFT = 0xFFAA00;
	private static final int HARD = 0xFF5555;
	/** By slot: soft, hard, Pick, filter, soft with a filter, then Free. */
	private static final int[] COLORS = {SOFT, HARD, PICK, FILTER, FILTER};
	private static final int NONE = -1;

	private ClientGameTestContext context;
	private ModConfig config;
	private boolean otherModHidesHotbar;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		config = EverythingInItsPlaceClient.config();
		var profiles = config.profiles();
		Loadout before = profiles.active().loadout();
		Loadout loadout = before;
		List<Role> roles = List.of(Role.SOFT, Role.HARD, Role.PICK, Role.PICK, Role.SOFT);
		for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
			loadout = loadout.withRole(slot, slot < roles.size() ? roles.get(slot) : Role.FREE);
		}
		FilterMatcher filter = new FilterMatcher(List.of(FilterEntry.parse("minecraft:stone").orElseThrow()));
		loadout = loadout.withFilter(3, filter).withFilter(4, filter);
		profiles.setLoadout(profiles.active().id(), loadout);
		context.runOnClient(client -> HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, this::hideable));
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			world.reset("creative");
			for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
				world.give(slot, "stone 64");
			}
			context.waitTicks(3);
			sizes();
			styles();
			hidden(world, loadout);
		} finally {
			context.runOnClient(client -> client.options.guiScale().set(0));
			context.getInput().resizeWindow(854, 480);
			config.setDisplay(Display.DEFAULT);
			profiles.setLoadout(profiles.active().id(), before);
		}
	}

	private HudElement hideable(HudElement hotbar) {
		return new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				hotbar.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				if (!otherModHidesHotbar) {
					hotbar.extractRenderState(graphics);
				}
			}
		};
	}

	/** GUI scales 1 to 4, in windows of an even and an odd width. */
	private void sizes() {
		for (int width : new int[] {1280, 1283}) {
			context.getInput().resizeWindow(width, 960);
			for (int scale = 1; scale <= 4; scale++) {
				int wanted = scale;
				context.runOnClient(client -> {
					client.options.guiScale().set(wanted);
					client.resizeGui();
				});
				context.waitTicks(2);
				int found = context.computeOnClient(client -> client.getWindow().getGuiScale());
				if (found != scale) {
					throw new AssertionError("wanted GUI scale " + scale + ", found " + found);
				}
				underlines("scale " + scale + ", width " + width, true);
			}
		}
		context.runOnClient(client -> {
			client.options.guiScale().set(2);
			client.resizeGui();
		});
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(2);
	}

	private void styles() {
		Shot plain = shot("hud-default");
		icons("by default", plain, true);
		plain.expect("no frame by default", 0, 8, -1, SOFT, false);
		int stone = plain.at(2, 8, 12);

		config.setDisplay(Display.DEFAULT.withIcon(false).withUnderline(false).withFrame(true).withTint(true));
		Shot other = shot("hud-frame-tint");
		icons("icons off", other, false);
		for (int slot = 0; slot < COLORS.length; slot++) {
			other.expect("frame, top", slot, 8, -1, COLORS[slot], true);
			other.expect("frame, bottom", slot, 8, 16, COLORS[slot], true);
			other.expect("frame, left", slot, -1, 8, COLORS[slot], true);
			other.expect("frame, right", slot, 16, 8, COLORS[slot], true);
			other.expect("underline off", slot, 8, 18, COLORS[slot], false);
		}
		if (other.at(2, 8, 12) == stone) {
			throw new AssertionError("no tint over the item");
		}
		if (other.at(5, 8, 12) != stone) {
			throw new AssertionError("a Free slot is tinted");
		}

		config.setDisplay(Display.DEFAULT.withColor(Display.Marker.SOFT, 0x123456));
		shot("hud-colour").expect("a changed colour", 0, 8, 18, 0x123456, true);
		config.setDisplay(Display.DEFAULT.withMarkerOpacity(50));
		shot("hud-half").expect("half opacity", 0, 8, 18, SOFT, false);
		config.setDisplay(Display.DEFAULT);
	}

	/** One body pixel of each icon, over a block. */
	private static void icons(String what, Shot shot, boolean shown) {
		shot.expect(what + ", soft lock", 0, 4, 3, SOFT, shown);
		shot.expect(what + ", hard lock", 1, 4, 3, HARD, shown);
		shot.expect(what + ", filter", 3, 13, 1, FILTER, shown);
		shot.expect(what + ", soft lock with a filter", 4, 4, 3, SOFT, shown);
		shot.expect(what + ", filter with a soft lock", 4, 13, 1, FILTER, shown);
	}

	private void hidden(PickWorld world, Loadout loadout) {
		context.getInput().pressKey(InputConstants.KEY_F1);
		underlines("F1", false);
		context.getInput().pressKey(InputConstants.KEY_F1);
		underlines("F1 again", true);

		otherModHidesHotbar = true;
		underlines("hotbar hidden by another mod", false);
		otherModHidesHotbar = false;

		config.setDisplay(Display.DEFAULT.withHud(false));
		underlines("markers off", false);
		config.setDisplay(Display.DEFAULT.withMarkers(false));
		underlines("all markers off", false);
		config.setDisplay(Display.DEFAULT);

		var profiles = config.profiles();
		profiles.setLoadout(profiles.active().id(), loadout.withEnabled(false));
		underlines("mod off", false);
		profiles.setLoadout(profiles.active().id(), loadout);

		world.command("gamemode spectator @a");
		context.waitFor(client -> client.player.isSpectator());
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		context.waitTicks(5);
		underlines("spectator", false);
		world.command("gamemode survival @a");
		context.waitFor(client -> !client.player.isSpectator());
		underlines("survival", true);
	}

	private void underlines(String what, boolean shown) {
		context.waitTicks(2);
		Shot shot = shot("hud-" + what.replaceAll("[^A-Za-z0-9]+", "-"));
		for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
			int color = slot < COLORS.length ? COLORS[slot] : NONE;
			for (int marker : new int[] {PICK, FILTER, SOFT, HARD}) {
				boolean wanted = shown && marker == color;
				shot.expect(what, slot, 0, 17, marker, wanted);
				shot.expect(what, slot, 15, 18, marker, wanted);
			}
			shot.expect(what + ", left of the slot", slot, -1, 17, color, false);
			shot.expect(what + ", right of the slot", slot, 16, 17, color, false);
		}
	}

	private Shot shot(String name) {
		var file = context.takeScreenshot(name);
		try {
			return new Shot(ImageIO.read(file.toFile()), context.computeOnClient(client -> client.getWindow().getGuiScale()),
					context.computeOnClient(client -> client.getWindow().getGuiScaledWidth()),
					context.computeOnClient(client -> client.getWindow().getGuiScaledHeight()));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private record Shot(BufferedImage image, int scale, int width, int height) {
		/** The colour at this point of a slot's item, in GUI pixels. Vanilla's item is at width / 2 - 88, height - 19. */
		int at(int slot, int x, int y) {
			return image.getRGB((width / 2 - 88 + slot * 20 + x) * scale + scale / 2,
					(height - 19 + y) * scale + scale / 2) & 0xFFFFFF;
		}

		void expect(String what, int slot, int x, int y, int color, boolean wanted) {
			int found = at(slot, x, y);
			if ((found == color) != wanted) {
				throw new AssertionError(String.format("%s, slot %d at %d,%d: %s #%06X, found #%06X", what, slot + 1, x, y,
						wanted ? "wanted" : "didn't want", color, found));
			}
		}
	}
}
