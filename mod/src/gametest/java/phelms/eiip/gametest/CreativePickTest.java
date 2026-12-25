package phelms.eiip.gametest;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.PlayerPickItemEvents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** The design's real-client check 6, with the default settings. */
public final class CreativePickTest implements FabricClientGameTest {
	private static final String[] FULL_HOTBAR = {
			"iron_axe", "iron_pickaxe", "iron_shovel", "dirt", "clay", "bricks", "oak_planks", "torch", "bread"};

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder()
				.adjustSettings(settings -> settings.setAllowCommands(true)).create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			newItemGoesToAPickSlot(world);
			fullInventory(world);
			inventoryBeforeACopy(world);
			chestWithItsData(context, world);
			vanillaTakesTheAxe(world);
			chestWithNoRoom(world);
			twoCopiesAtOnce(world);
			ctrlOnAPlainBlock(world);
			profileOfAMannequin(context, world);
		}
	}

	private static void fullHotbar(PickWorld world) {
		world.reset("creative");
		for (int slot = 0; slot < FULL_HOTBAR.length; slot++) {
			world.give(slot, FULL_HOTBAR[slot]);
		}
	}

	private static void fillMainInventory(PickWorld world) {
		for (int slot = 9; slot < 36; slot++) {
			world.give(slot, "gravel");
		}
	}

	/** The full hotbar with this item in slot 4. */
	private static String[] inSlot4(String item) {
		String[] hotbar = FULL_HOTBAR.clone();
		hotbar[3] = item;
		return hotbar;
	}

	private static void newItemGoesToAPickSlot(PickWorld world) {
		fullHotbar(world);
		world.pick(Blocks.STONE);
		world.expect("check 6, a new item", 4, inSlot4("stone"));
		world.expectSlot("one copy", 3, "stone 1");
		world.expectSlot("the dirt moved up", 9, "dirt 1");
		world.pick(Blocks.SANDSTONE);
		world.expect("the next one goes to 5", 5,
				"iron_axe", "iron_pickaxe", "iron_shovel", "stone", "sandstone", "bricks", "oak_planks", "torch", "bread");
	}

	private static void fullInventory(PickWorld world) {
		fullHotbar(world);
		fillMainInventory(world);
		world.pick(Blocks.STONE);
		world.expect("with no room the old item is overwritten", 4, inSlot4("stone"));
		world.expectSlot("the main inventory is untouched", 9, "gravel 1");
	}

	private static void inventoryBeforeACopy(PickWorld world) {
		fullHotbar(world);
		world.give(20, "stone 32");
		world.pick(Blocks.STONE);
		world.expect("an item from the inventory", 4, inSlot4("stone"));
		world.expectSlot("is moved, not copied", 3, "stone 32");
		world.expectSlot("and swapped", 20, "dirt 1");
	}

	private static void chestWithItsData(ClientGameTestContext context, PickWorld world) {
		fullHotbar(world);
		world.placeLootChest();
		world.pressWithCtrl();
		world.expect("check 6, Ctrl+pick", 4, inSlot4("chest"));
		world.expectLoot("the copy has the chest's data", 3);
		world.expectSlot("the dirt moved up", 9, "dirt 1");
		context.takeScreenshot("check-6-chest-in-slot-4");
	}

	/** The same with the mod off: vanilla replaces the axe, so the check above really tests the mod. */
	private static void vanillaTakesTheAxe(PickWorld world) {
		fullHotbar(world);
		PickSettings.withModOff(world::pressWithCtrl);
		world.expect("vanilla's own choice", 1,
				"chest", "iron_pickaxe", "iron_shovel", "dirt", "clay", "bricks", "oak_planks", "torch", "bread");
	}

	private static void chestWithNoRoom(PickWorld world) {
		fullHotbar(world);
		fillMainInventory(world);
		world.pressWithCtrl();
		world.expect("Ctrl+pick with no room", 1, FULL_HOTBAR);
	}

	/** Slots 8 and 9 are empty here: a second copy sent too early would land in one of them. */
	private static void twoCopiesAtOnce(PickWorld world) {
		fullHotbar(world);
		world.command("item replace entity @a hotbar.7 with air");
		world.command("item replace entity @a hotbar.8 with air");
		world.placeLootChest();
		world.copyTargetAndBarrelAtOnce();
		world.expect("two Ctrl+picks in one tick", 4,
				"iron_axe", "iron_pickaxe", "iron_shovel", "chest", "clay", "bricks", "oak_planks", "-", "-");
		world.pick(Blocks.STONE);
		world.expect("and the next pick works again", 5,
				"iron_axe", "iron_pickaxe", "iron_shovel", "chest", "stone", "bricks", "oak_planks", "-", "-");
	}

	/**
	 * An operator's Ctrl+pick on a mannequin prints its profile. This server also gives a diamond
	 * for it: from slot 1 that would replace the axe, so it must go to a pick slot.
	 */
	private static void profileOfAMannequin(ClientGameTestContext context, PickWorld world) {
		AtomicInteger printed = new AtomicInteger();
		AtomicBoolean gives = new AtomicBoolean();
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (message.getContents() instanceof TranslatableContents text
					&& text.getKey().equals("commands.fetchprofile.entity.success")) {
				printed.incrementAndGet();
			}
		});
		PlayerPickItemEvents.ENTITY.register((player, entity, includeData) ->
				gives.get() && entity instanceof Mannequin ? Items.DIAMOND.getDefaultInstance() : null);
		fullHotbar(world);
		world.clearTarget();
		world.command("execute at @a run summon mannequin ~2 ~ ~ {NoGravity:1b,immovable:1b}");
		world.pickEntity();
		check("a normal pick prints nothing", printed.get() == 0);
		context.getInput().holdControl();
		world.pickEntity();
		check("Ctrl+pick prints the profile", printed.get() == 1);
		world.expect("and changes nothing", 1, FULL_HOTBAR);
		gives.set(true);
		world.pickEntity();
		context.getInput().releaseControl();
		world.expect("a server's item goes to a pick slot", 4, inSlot4("diamond"));
	}

	private static void check(String what, boolean holds) {
		if (!holds) {
			throw new AssertionError(what);
		}
	}

	/** Stone has no data to copy, so a held stone is selected and nothing moves. */
	private static void ctrlOnAPlainBlock(PickWorld world) {
		fullHotbar(world);
		world.give(5, "stone");
		world.copy(Blocks.STONE);
		world.expect("Ctrl+pick on stone", 6,
				"iron_axe", "iron_pickaxe", "iron_shovel", "dirt", "clay", "stone", "oak_planks", "torch", "bread");
	}
}
