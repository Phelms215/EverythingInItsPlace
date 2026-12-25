package phelms.eiip.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.level.block.Blocks;

/** The design's real-client checks 1-3, with the default settings. */
public final class SurvivalPickTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			toolsStayPut(context, world);
			vanillaTakesThePickaxe(context, world);
			roundRobin(world);
			alreadyInTheHotbar(world);
			alreadyInTheHand(world);
			nothingToFind(world);
			entities(world);
		}
	}

	private static void tools(PickWorld world) {
		world.reset("survival");
		world.give(0, "iron_axe");
		world.give(1, "iron_pickaxe");
		world.give(2, "iron_shovel");
	}

	/** The requester's case: a full hotbar, mining with the pickaxe in 2, stone in the inventory. */
	private static void miningWithAFullHotbar(ClientGameTestContext context, PickWorld world) {
		tools(world);
		world.give(3, "dirt 7");
		world.give(4, "clay");
		world.give(5, "bricks");
		world.give(6, "oak_planks");
		world.give(7, "torch");
		world.give(8, "bread");
		world.give(20, "stone 32");
		context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
	}

	/** Check 1: the stone goes to 4, the selector follows, and the pickaxe stays in 2. */
	private static void toolsStayPut(ClientGameTestContext context, PickWorld world) {
		miningWithAFullHotbar(context, world);
		world.pick(Blocks.STONE);
		world.expect("check 1", 4,
				"iron_axe", "iron_pickaxe", "iron_shovel", "stone", "clay", "bricks", "oak_planks", "torch", "bread");
		world.expectSlot("the whole stack moved", 3, "stone 32");
		world.expectSlot("and swapped places with the dirt", 20, "dirt 7");
		context.takeScreenshot("check-1-stone-in-slot-4");
	}

	/** The same with the mod off: vanilla swaps out the pickaxe, so check 1 really tests the mod. */
	private static void vanillaTakesThePickaxe(ClientGameTestContext context, PickWorld world) {
		miningWithAFullHotbar(context, world);
		PickSettings.withModOff(() -> world.pick(Blocks.STONE));
		world.expect("vanilla's own choice", 2,
				"iron_axe", "stone", "iron_shovel", "dirt", "clay", "bricks", "oak_planks", "torch", "bread");
	}

	/** Check 2: four blocks fill 4-7, and the fifth replaces the one in 4. */
	private static void roundRobin(PickWorld world) {
		tools(world);
		world.give(9, "stone");
		world.give(10, "dirt");
		world.give(11, "clay");
		world.give(12, "bricks");
		world.give(13, "oak_planks 5");
		world.pick(Blocks.STONE);
		world.pick(Blocks.DIRT);
		world.pick(Blocks.CLAY);
		world.pick(Blocks.BRICKS);
		world.expect("check 2, four blocks", 7,
				"iron_axe", "iron_pickaxe", "iron_shovel", "stone", "dirt", "clay", "bricks", "-", "-");
		world.pick(Blocks.OAK_PLANKS);
		world.expect("check 2, the fifth", 4,
				"iron_axe", "iron_pickaxe", "iron_shovel", "oak_planks", "dirt", "clay", "bricks", "-", "-");
		world.expectSlot("the replaced stone went where the planks were", 13, "stone 1");
	}

	/** Check 3: a block already in 6 is selected; nothing moves, even with more in the inventory. */
	private static void alreadyInTheHotbar(PickWorld world) {
		tools(world);
		world.give(5, "stone 3");
		world.give(20, "stone 64");
		world.pick(Blocks.STONE);
		world.expect("check 3", 6, "iron_axe", "iron_pickaxe", "iron_shovel", "-", "-", "stone", "-", "-", "-");
		world.expectSlot("the spare stack stayed", 20, "stone 64");
	}

	/** Stone in the hand: nothing happens, though 6 and the inventory have more. */
	private static void alreadyInTheHand(PickWorld world) {
		world.reset("survival");
		world.give(0, "stone 2");
		world.give(5, "stone 3");
		world.give(20, "stone 64");
		world.pick(Blocks.STONE);
		world.expect("stone in the hand", 1, "stone", "-", "-", "-", "-", "stone", "-", "-", "-");
		world.expectSlot("the spare stack stayed", 20, "stone 64");
	}

	private static void nothingToFind(PickWorld world) {
		tools(world);
		world.pick(Blocks.STONE);
		world.expect("a block the player doesn't have", 1,
				"iron_axe", "iron_pickaxe", "iron_shovel", "-", "-", "-", "-", "-", "-");
	}

	private static void entities(PickWorld world) {
		tools(world);
		world.give(20, "armor_stand");
		world.clearTarget();
		world.command("execute as @p at @s positioned ~2 ~ ~ run summon armor_stand ~ ~ ~ {NoGravity:1b,Tags:[\"eiip\"]}");
		world.pickEntity();
		world.expect("picking an entity", 4,
				"iron_axe", "iron_pickaxe", "iron_shovel", "armor_stand", "-", "-", "-", "-", "-");
		world.command("kill @e[tag=eiip]");
	}
}
