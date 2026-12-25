package phelms.eiip.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.PlayerPickItemEvents;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import phelms.eiip.rules.Loadout.ServerSafe;

/** The Server-safe picks modes, and the design's real-client check 17: Let the server decide. */
public final class ServerRulesTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// Like a custom-block plugin: a gold block picks a diamond, which only the server knows.
		PlayerPickItemEvents.BLOCK.register((player, pos, state, includeData) ->
				state.is(Blocks.GOLD_BLOCK) ? Items.DIAMOND.getDefaultInstance() : null);
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			for (ServerSafe mode : ServerSafe.values()) {
				PickSettings.withServerRules(mode, false, () -> stoneInTheInventory(context, world, mode));
			}
			PickSettings.withServerRules(ServerSafe.OFF, false, () -> theServerIsNotAsked(world));
			for (ServerSafe mode : ServerSafe.values()) {
				PickSettings.withServerRules(mode, true, () -> theServerDecides(world, mode));
			}
			PickSettings.withServerRules(ServerSafe.OFF, true, () -> missesKeepOneSlot(world));
		}
	}

	private static void stoneInTheInventory(ClientGameTestContext context, PickWorld world, ServerSafe mode) {
		world.reset("survival");
		world.give(20, "stone 32");
		world.pick(Blocks.STONE);
		stoneMoved(world, mode + ", standing still", mode != ServerSafe.SELECT_ONLY);

		world.reset("survival");
		world.give(20, "stone 32");
		world.place(Blocks.STONE);
		context.getInput().holdKey(options -> options.keyDown);
		context.waitTicks(2);
		world.press();
		context.getInput().releaseKey(options -> options.keyDown);
		stoneMoved(world, mode + ", walking", mode == ServerSafe.OFF);

		world.reset("survival");
		world.give(5, "stone");
		world.pick(Blocks.STONE);
		world.expect(mode + ", in the hotbar", 6, "-", "-", "-", "-", "-", "stone", "-", "-", "-");
	}

	private static void stoneMoved(PickWorld world, String what, boolean moved) {
		world.expect(what, moved ? 4 : 1, "-", "-", "-", moved ? "stone" : "-", "-", "-", "-", "-", "-");
		world.expectSlot(what + ", the inventory", 20, moved ? "- 0" : "stone 32");
	}

	private static void diamondsAndTools(PickWorld world) {
		world.reset("survival");
		world.give(0, "iron_axe");
		world.give(3, "dirt");
		world.give(20, "diamond 3");
	}

	private static void theServerIsNotAsked(PickWorld world) {
		diamondsAndTools(world);
		world.pick(Blocks.GOLD_BLOCK);
		world.expect("check 17, off", 1, "iron_axe", "-", "-", "dirt", "-", "-", "-", "-", "-");
	}

	/** Slots 2 and 3 are empty too, and vanilla alone would have used 2. */
	private static void theServerDecides(PickWorld world, ServerSafe mode) {
		diamondsAndTools(world);
		world.pick(Blocks.GOLD_BLOCK);
		world.expect("check 17, " + mode, 5, "iron_axe", "-", "-", "dirt", "diamond", "-", "-", "-", "-");
	}

	/** Blocks the player doesn't have: 4 stays selected. A diamond that arrives uses up the turn. */
	private static void missesKeepOneSlot(PickWorld world) {
		world.reset("survival");
		for (int slot = 3; slot < 7; slot++) {
			world.give(slot, "dirt " + (slot + 1));
		}
		for (int slot = 7; slot < 9; slot++) {
			world.give(slot, "torch");
		}
		for (int slot = 0; slot < 3; slot++) {
			world.give(slot, "iron_axe");
		}
		world.pick(Blocks.CLAY);
		world.pick(Blocks.BRICKS);
		world.expect("two misses", 4, "iron_axe", "iron_axe", "iron_axe", "dirt", "dirt", "dirt", "dirt", "torch", "torch");
		world.give(20, "diamond");
		world.give(21, "stone");
		world.pick(Blocks.GOLD_BLOCK);
		world.pick(Blocks.STONE);
		world.expect("the diamond took the turn", 5,
				"iron_axe", "iron_axe", "iron_axe", "diamond", "stone", "dirt", "dirt", "torch", "torch");
	}
}
