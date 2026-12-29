package phelms.eiip.gametest;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import phelms.eiip.client.ServerSupport;
import phelms.eiip.rules.Role;
import phelms.eiip.server.ServerConfig;
import phelms.eiip.server.ServerPart;

/** The design's real-client checks 7 and 10: Pick Block takes a stack out of a carried shulker box. And one that is opened. */
public final class ShulkerPullClientTest implements FabricClientGameTest {
	private static final int BOX = 20;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			world.reset("survival");
			world.give(BOX, box("stone", 40, "clay", 10, "oak_stairs", 5));
			world.give(3, "dirt 7");
			world.pick(Blocks.STONE);
			world.expect("5 is the first empty pick slot", 5, "-", "-", "-", "dirt", "stone", "-", "-", "-", "-");
			world.pick(Blocks.CLAY);
			world.expect("the next one", 6, "-", "-", "-", "dirt", "stone", "clay", "-", "-", "-");
			expect(world.everything("after two pulls").get(BOX), "shulker_box 1 + oak_stairs 5");
			context.takeScreenshot("check-7-two-pulls");

			PickSettings.withFilter(8, Role.FREE, "#minecraft:stairs", () -> world.pick(Blocks.OAK_STAIRS));
			world.expect("a filter's slot", 9, "-", "-", "-", "dirt", "stone", "clay", "-", "-", "oak_stairs");

			world.reset("survival");
			for (int slot = 3; slot < 7; slot++) {
				world.give(slot, "torch " + slot);
			}
			world.give(BOX, box("stone", 40, "clay", 10));
			world.pick(Blocks.STONE);
			world.pick(Blocks.CLAY);
			world.expect("full pick slots take turns", 5, "-", "-", "-", "stone", "clay", "torch", "torch", "-", "-");

			world.reset("survival");
			world.give(BOX, box("stone", 40));
			PickSettings.withoutShulkerPull(() -> world.pick(Blocks.STONE));
			world.expect("switched off in the profile", 1, "-", "-", "-", "-", "-", "-", "-", "-", "-");
			world.pick(Blocks.CLAY);
			world.expect("not in the box", 1, "-", "-", "-", "-", "-", "-", "-", "-", "-");

			withoutTheMod(context, world);
			opening(context, singleplayer, world);
			manyPicks(world);
		}
	}

	/** What the player sees of a box that the server opens: the client first picks it up by itself. */
	private static void opening(ClientGameTestContext context, TestSingleplayerContext singleplayer, PickWorld world) {
		Screens screens = new Screens(context);
		world.reset("survival");
		world.give(BOX, box("stone", 40));
		world.give(3, "dirt 7");
		singleplayer.getServer().runOnServer(server -> ServerPart.use(new ServerConfig(true, true, false, 4)));
		try {
			screens.open(options -> options.keyInventory);
			screens.rightClick(Screens.showing("shulker_box 1"));
			context.waitFor(client -> client.gui.screen() instanceof ShulkerBoxScreen);
			context.takeScreenshot("open-box");
			screens.expectCursor("the box opened", "- 0");
			screens.shiftClick(Screens.showing("dirt 7"));
			expect(world.everything("dirt put into the open box").get(BOX), "shulker_box 1 + stone 40 + dirt 7");
			screens.click(Screens.showing("shulker_box 1"));
			screens.expectCursor("a click on the open box", "- 0");
			screens.shiftClick(Screens.showing("stone 40"));
			screens.close();
			expect(world.everything("stone taken out, and closed").get(BOX), "shulker_box 1 + dirt 7");
		} finally {
			singleplayer.getServer().runOnServer(server -> ServerPart.use(ServerConfig.DEFAULT));
		}
	}

	/** A server that never said hello is one without the mod. */
	private static void withoutTheMod(ClientGameTestContext context, PickWorld world) {
		String told = "It's in a shulker box, but this server doesn't have the mod";
		world.reset("survival");
		world.give(BOX, box("stone", 40));
		Object greeted = context.computeOnClient(client -> greeted(new WeakReference<>(null)));
		try {
			says(context, world, Blocks.STONE, told);
			says(context, world, Blocks.CLAY, "");
			PickSettings.withoutShulkerPull(() -> says(context, world, Blocks.STONE, ""));
			PickSettings.withModOff(() -> says(context, world, Blocks.STONE, ""));
			world.expect("nothing was pulled", 1, "-", "-", "-", "-", "-", "-", "-", "-", "-");
		} finally {
			context.runOnClient(client -> greeted(greeted));
		}
		says(context, world, Blocks.STONE, "");
		world.expect("the server has the mod", 4, "-", "-", "-", "stone", "-", "-", "-", "-", "-");
	}

	private static void says(ClientGameTestContext context, PickWorld world, Block block, String wanted) {
		context.runOnClient(ActionBar::clear);
		world.pick(block);
		expect(context.computeOnClient(ActionBar::text), wanted);
	}

	/** Replaces the connection the hello came from, and returns the one before. */
	private static Object greeted(Object connection) {
		try {
			Field field = ServerSupport.class.getDeclaredField("greeted");
			field.setAccessible(true);
			Object before = field.get(null);
			field.set(null, connection);
			return before;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** Blocks in boxes, in the inventory and in both, with the pick slots full. */
	private static void manyPicks(PickWorld world) {
		world.reset("survival");
		for (int slot = 0; slot < 9; slot++) {
			world.give(slot, "torch " + (slot + 1));
		}
		for (int slot = 9; slot < 34; slot++) {
			world.give(slot, slot % 3 == 0 ? box("stone", slot, "clay", slot + 1, "bricks", slot + 2) : "clay " + slot);
		}
		Map<String, Integer> before = count(world.everything("before"));
		world.pickEveryTick(200, Blocks.STONE, Blocks.CLAY, Blocks.BRICKS);
		List<String> after = world.everything("after 200 picks");
		if (!count(after).equals(before)) {
			throw new AssertionError("200 picks changed how many items there are\n  from " + before + "\n  to   " + count(after));
		}
		if (after.stream().noneMatch(slot -> slot.startsWith("bricks"))) {
			throw new AssertionError("nothing was pulled: " + after);
		}
	}

	private static Map<String, Integer> count(List<String> slots) {
		Map<String, Integer> all = new TreeMap<>();
		for (String slot : slots) {
			for (String stack : slot.split(" \\+ ")) {
				all.merge(stack.split(" ")[0], Integer.valueOf(stack.split(" ")[1]), Integer::sum);
			}
		}
		all.remove("-"); // empty slots
		return all;
	}

	/** The item to give for a shulker box with these items and counts. */
	private static String box(Object... contents) {
		StringBuilder slots = new StringBuilder();
		for (int i = 0; i < contents.length; i += 2) {
			slots.append(i == 0 ? "" : ",").append("{slot:").append(i / 2).append(",item:{id:\"minecraft:").append(contents[i])
					.append("\",count:").append(contents[i + 1]).append("}}");
		}
		return "shulker_box[container=[" + slots + "]]";
	}

	private static void expect(String found, String wanted) {
		if (!found.equals(wanted)) {
			throw new AssertionError("wanted " + wanted + ", found " + found);
		}
	}
}
