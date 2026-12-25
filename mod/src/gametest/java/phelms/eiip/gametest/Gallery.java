package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.rules.Role;

/** Not a test: records the pictures for the mod's page. Run it with {@code runClientGameTest -Pgallery}. */
public final class Gallery implements FabricClientGameTest {
	private static final String ON_OFF = "key.everything-in-its-place.on_off";
	private static final int TICKS_PER_FRAME = 2;
	/** Of a 960x720 window at GUI scale 3, the part from the top of an open inventory down. */
	private static final int WIDTH = 960;
	private static final int HEIGHT = 720;
	private static final int TOP = 108;
	/** The row of blocks to pick, left to right. */
	private static final String[] ROW = {"stone_bricks", "oak_planks", "bricks", "mossy_cobblestone", "spruce_planks"};
	private static final String[] STAIRS = {"oak_stairs", "stone_brick_stairs", "brick_stairs"};

	private final Path out = FabricLoader.getInstance().getGameDir().resolve("screenshots/gallery");
	private final List<BufferedImage> frames = new ArrayList<>();
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private BlockPos feet;
	/** The blocks standing in the row now. */
	private String[] targets = ROW;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		ProfileStore profiles = EverythingInItsPlaceClient.config().profiles();
		context.runOnClient(client -> {
			KeyMapping.get(ON_OFF).setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F6));
			KeyMapping.resetMapping();
		});
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			world = singleplayer;
			Files.createDirectories(out);
			feet = context.computeOnClient(client -> client.player.blockPosition());
			build();
			size(WIDTH, HEIGHT, 3);
			lockedSlot();
			turns();
			PickSettings.withFilter(7, Role.FREE, "#minecraft:stairs", this::stairs);
			shulkerBox();
			size(1920, 1080, 4);
			PickSettings.withRole(1, Role.HARD, () ->
					PickSettings.withFilter(7, Role.FREE, "#minecraft:stairs", this::stills));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			size(854, 480, 0);
			context.runOnClient(client -> {
				KeyMapping.get(ON_OFF).setKey(InputConstants.UNKNOWN);
				KeyMapping.resetMapping();
			});
			profiles.setLoadout(profiles.active().id(), profiles.active().loadout().withEnabled(true));
		}
	}

	// Scenes

	private void lockedSlot() {
		row(ROW);
		start("torch", "bread", "ladder", "oak_log");
		give(7, "arrow 16"); // vanilla would use an empty slot first
		look(2, 1);
		context.getInput().pressKey(KeyMapping.get(ON_OFF)); // off
		film(10);
		pick();
		film(24);
		start("torch", "bread", "ladder", "oak_log");
		give(7, "arrow 16");
		context.waitTicks(3);
		context.getInput().pressKey(KeyMapping.get(ON_OFF)); // on
		film(20);
		pick();
		film(32);
		save("locked-slot");
	}

	private void turns() {
		row(ROW);
		start("torch", "bread", "ladder", "oak_log");
		look(0, 1);
		film(12);
		for (int i = 0; i < ROW.length; i++) {
			look(i, 6);
			film(4);
			pick();
			film(i == ROW.length - 1 ? 24 : 6);
		}
		save("pick-slots-take-turns");
	}

	private void stairs() {
		row(STAIRS);
		start("torch", "bread", "ladder", "oak_log");
		look(0, 1);
		film(12);
		for (int i = 0; i < STAIRS.length; i++) {
			look(i, 6);
			film(6);
			pick();
			film(i == STAIRS.length - 1 ? 24 : 14);
		}
		save("filter");
	}

	private void shulkerBox() {
		row(ROW);
		start("torch", "bread", "ladder", "oak_log");
		for (int i = 0; i < 14; i++) {
			give(9 + i, "air");
		}
		give(22, "purple_shulker_box[container=[{slot:0,item:{id:\"minecraft:bricks\",count:64}},"
				+ "{slot:1,item:{id:\"minecraft:glass\",count:64}},{slot:2,item:{id:\"minecraft:lantern\",count:16}}]]");
		look(2, 1);
		film(8);
		context.runOnClient(client -> client.gui.setScreen(new InventoryScreen(client.player)));
		hover(22);
		film(36);
		context.runOnClient(client -> client.gui.setScreen(null));
		film(12);
		pick();
		film(40);
		save("shulker-box");
	}

	private void stills() {
		row(ROW);
		start("air", "stone_bricks", "oak_planks", "air");
		give(7, "oak_stairs 32");
		look(2, 1);
		context.waitTicks(60); // until the name of the held item is gone
		still("hotbar-markers");
		context.runOnClient(client -> client.gui.setScreen(new InventoryScreen(client.player)));
		context.getInput().setCursorPos(1, 1);
		context.waitTicks(4);
		still("inventory-markers");
		context.runOnClient(client -> client.gui.setScreen(EverythingInItsPlaceClient.settingsScreen(null)));
		context.getInput().setCursorPos(1, 1);
		context.waitTicks(60); // until "Saving world" is gone
		still("settings-slots");
		SettingsClicks clicks = new SettingsClicks(context);
		clicks.click("1", 0); // the only filter with an entry
		clicks.expectScreen("a filter button", "FilterScreen");
		context.getInput().setCursorPos(1, 1);
		context.waitTicks(4);
		still("settings-filter");
		context.runOnClient(client -> client.gui.setScreen(null));
	}

	// The world: a cottage with trees behind the blocks to pick. x points away from the player.

	private void build() {
		command("time set 4000");
		command("weather clear");
		command("gamerule show_advancement_messages false");
		fill(1, -1, -9, 24, -1, 9, "grass_block");
		fill(1, -1, 0, 8, -1, 0, "dirt_path");
		fill(9, 0, -3, 14, 0, 3, "cobblestone");
		fill(9, 1, -3, 14, 3, 3, "spruce_planks");
		for (int z : new int[] {-3, 3}) {
			fill(9, 0, z, 9, 3, z, "oak_log");
		}
		fill(9, 0, 0, 9, 0, 0, "oak_door[facing=west,half=lower]");
		fill(9, 1, 0, 9, 1, 0, "oak_door[facing=west,half=upper]");
		for (int z : new int[] {-2, 2}) {
			fill(9, 1, z, 9, 1, z, "glass");
			fill(8, 0, z, 8, 0, z, "flowering_azalea_leaves[persistent=true]");
		}
		for (int i = 0; i < 4; i++) {
			fill(8 + i, 4 + i, -4, 8 + i, 4 + i, 4, "dark_oak_stairs[facing=east]");
			fill(15 - i, 4 + i, -4, 15 - i, 4 + i, 4, "dark_oak_stairs[facing=west]");
			if (i > 0) {
				fill(8 + i, 3 + i, -3, 15 - i, 3 + i, 3, "spruce_planks");
			}
		}
		for (int[] tree : new int[][] {{13, -8}, {11, 7}, {18, -5}, {18, 9}, {21, 2}}) {
			command("place feature minecraft:oak " + at(tree[0], 0, tree[1]));
		}
		for (int[] flower : new int[][] {{5, -3}, {6, 3}, {4, 4}, {7, -4}, {5, 5}, {6, -6}}) {
			fill(flower[0], 0, flower[1], flower[0], 0, flower[1], flower[0] % 2 == 0 ? "poppy" : "dandelion");
		}
	}

	private void row(String[] blocks) {
		fill(3, 0, -2, 3, 0, 2, "air");
		for (int i = 0; i < blocks.length; i++) {
			BlockPos place = place(blocks, i);
			command("setblock " + place.getX() + " " + place.getY() + " " + place.getZ() + " " + blocks[i]
					+ (blocks[i].endsWith("_stairs") ? "[facing=east]" : ""));
		}
		context.waitTicks(4);
		targets = blocks;
	}

	private BlockPos place(String[] blocks, int index) {
		return feet.offset(3, 0, index - blocks.length / 2);
	}

	/** Tools in the locked slots, these four in the Pick slots, and one of every block in the inventory. */
	private void start(String... pickSlots) {
		command("gamemode survival @a");
		command("clear @a");
		command("tp @a " + (feet.getX() + 0.5) + " " + feet.getY() + " " + (feet.getZ() + 0.5));
		give(0, "iron_sword");
		give(1, "iron_pickaxe");
		give(2, "iron_axe");
		for (int i = 0; i < pickSlots.length; i++) {
			give(3 + i, pickSlots[i] + (pickSlots[i].equals("air") ? "" : " 16"));
		}
		give(8, "water_bucket");
		List<String> stored = new ArrayList<>(List.of(ROW));
		stored.addAll(List.of(STAIRS));
		for (int i = 0; i < stored.size(); i++) {
			give(9 + i, stored.get(i) + " 64");
		}
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		context.runOnClient(client -> {
			EverythingInItsPlaceClient.picks().resetPointer();
			ActionBar.clear(client);
		});
		context.waitTicks(20); // the hand comes up again
		context.runOnClient(client -> client.gui.toastManager().clear());
	}

	private void give(int slot, String item) {
		command("item replace entity @a " + (slot < 9 ? "hotbar." + slot : "inventory." + (slot - 9)) + " with " + item);
	}

	private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
		command("fill " + at(x1, y1, z1) + " " + at(x2, y2, z2) + " " + block);
	}

	private String at(int x, int y, int z) {
		return feet.getX() + x + " " + (feet.getY() + y) + " " + (feet.getZ() + z);
	}

	private void command(String command) {
		world.getServer().runCommand(command);
	}

	// The camera

	/** Turns to the middle of a block in the row, evenly over this many ticks, filming if it takes more than one. */
	private void look(int index, int ticks) {
		BlockPos block = place(targets, index);
		double x = block.getX() + 0.5 - (feet.getX() + 0.5);
		double z = block.getZ() + 0.5 - (feet.getZ() + 0.5);
		float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
		float pitch = (float) Math.toDegrees(Math.atan2(1.62 - 0.6, Math.hypot(x, z)));
		float[] from = context.computeOnClient(client -> new float[] {client.player.getYRot(), client.player.getXRot()});
		for (int i = 1; i <= ticks; i++) {
			float part = (float) i / ticks;
			context.runOnClient(client -> {
				client.player.setYRot(from[0] + (yaw - from[0]) * part);
				client.player.setXRot(from[1] + (pitch - from[1]) * part);
			});
			if (ticks == 1) {
				context.waitTicks(2);
			} else if (i % TICKS_PER_FRAME == 0) {
				film(TICKS_PER_FRAME);
			}
		}
	}

	private void pick() {
		context.getInput().pressKey(options -> options.keyPickItem);
	}

	/** Puts the mouse on this inventory slot (0-35) of the open inventory. */
	private void hover(int slot) {
		context.waitTicks(2);
		double[] at = context.computeOnClient(client -> {
			double scale = client.getWindow().getGuiScale();
			double left = (client.getWindow().getGuiScaledWidth() - 176) / 2.0;
			double top = (client.getWindow().getGuiScaledHeight() - 166) / 2.0;
			return new double[] {(left + 16 + slot % 9 * 18) * scale, (top + 92 + (slot / 9 - 1) * 18) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
	}

	private void size(int width, int height, int guiScale) {
		context.getInput().resizeWindow(width, height);
		context.runOnClient(client -> {
			client.options.guiScale().set(guiScale);
			client.resizeGui();
		});
		context.waitTicks(4);
	}

	private void film(int ticks) {
		for (int i = 0; i < ticks; i += TICKS_PER_FRAME) {
			context.waitTicks(TICKS_PER_FRAME);
			try {
				Path shot = context.takeScreenshot(TestScreenshotOptions.of("frame").withDestinationDir(out));
				frames.add(ImageIO.read(shot.toFile()).getSubimage(0, TOP, WIDTH, HEIGHT - TOP));
				Files.delete(shot);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	}

	private void save(String name) {
		try {
			LoopingGif.write(out.resolve(name + ".gif"), frames, TICKS_PER_FRAME * 5);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		frames.clear();
	}

	private void still(String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(out));
	}
}
