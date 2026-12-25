package phelms.eiip.gametest;

import static phelms.eiip.gametest.Screens.showing;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Blocks;
import phelms.eiip.rules.Role;

/** The design's real-client check 5: 10 torches in slot 1, clicked in every kind of screen. */
public final class HardLockScreenTest implements FabricClientGameTest {
	private static final String LOCKED = "torch 10";
	private ClientGameTestContext context;
	private PickWorld world;
	private Screens screens;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			this.context = context;
			world = new PickWorld(context, singleplayer);
			screens = new Screens(context);
			Runnable inventory = () -> screens.open(options -> options.keyInventory);
			everyClick("inventory", "survival", inventory);
			world.place(Blocks.CHEST);
			everyClick("chest", "survival", () -> screens.open(options -> options.keyUse));
			world.clearTarget();
			everyClick("creative inventory tab", "creative", () -> {
				inventory.run();
				screens.openCreativeTab(CreativeModeTabs.INVENTORY);
			});
			PickSettings.withRole(0, Role.HARD, () -> creativeItemTab(inventory));
			PickSettings.withRole(0, Role.HARD, () -> clearingAndToolbars(inventory));
		}
	}

	private void setUp(String gameMode, Runnable open) {
		world.reset(gameMode);
		world.give(0, LOCKED);
		world.give(9, "torch 5");
		world.give(10, "dirt 3");
		open.run();
	}

	private void everyClick(String where, String gameMode, Runnable open) {
		PickSettings.withRole(0, Role.HARD, () -> {
			setUp(gameMode, open);
			screens.click(showing(LOCKED));
			stays(where + ", click");
			screens.rightClick(showing(LOCKED));
			stays(where + ", right click");
			screens.shiftClick(showing(LOCKED));
			stays(where + ", shift-click");
			screens.key(showing(LOCKED), options -> options.keyHotbarSlots[4]);
			stays(where + ", number key away from it");
			screens.key(showing("dirt 3"), options -> options.keyHotbarSlots[0]);
			stays(where + ", number key onto it");
			screens.key(showing(LOCKED), options -> options.keySwapOffhand);
			stays(where + ", F");
			screens.key(showing(LOCKED), options -> options.keyDrop);
			stays(where + ", Q");
			context.takeScreenshot("check-5-" + where.replace(' ', '-'));
			screens.doubleClick(showing("torch 5"));
			stays(where + ", double-click collect");
			screens.expectCursor(where + ", only the loose torches", "torch 5");
			screens.click(showing(LOCKED));
			world.expectSlot(where + ", more of the same item goes in", 0, "torch 15");
			screens.close();
		});
		// Each of these works on a soft lock, so the ones above really reached the slot.
		softLock(gameMode, open, () -> {
			screens.click(showing(LOCKED));
			screens.expectCursor(where + ", soft lock, click", LOCKED);
		});
		softLock(gameMode, open, () -> {
			screens.rightClick(showing(LOCKED));
			screens.expectCursor(where + ", soft lock, right click", "torch 5");
		});
		softLock(gameMode, open, () -> {
			screens.shiftClick(showing(LOCKED));
			world.expectSlot(where + ", soft lock, shift-click", 0, "- 0");
		});
		softLock(gameMode, open, () -> {
			screens.key(showing(LOCKED), options -> options.keyHotbarSlots[4]);
			world.expectSlot(where + ", soft lock, number key away from it", 4, LOCKED);
			screens.key(showing("dirt 3"), options -> options.keyHotbarSlots[4]);
			world.expectSlot(where + ", soft lock, number key onto it", 4, "dirt 3");
			screens.key(showing(LOCKED), options -> options.keySwapOffhand);
			world.expectSlot(where + ", soft lock, F", Inventory.SLOT_OFFHAND, LOCKED);
		});
		softLock(gameMode, open, () -> {
			screens.key(showing(LOCKED), options -> options.keyDrop);
			world.expectSlot(where + ", soft lock, Q", 0, "torch 9");
		});
		softLock(gameMode, open, () -> {
			screens.doubleClick(showing("torch 5"));
			screens.expectCursor(where + ", soft lock, double-click collect", "torch 15");
		});
	}

	private void softLock(String gameMode, Runnable open, Runnable check) {
		PickSettings.withRole(0, Role.SOFT, () -> {
			setUp(gameMode, open);
			check.run();
			screens.close();
			world.command("kill @e[type=item]");
		});
	}

	private void stays(String what) {
		world.expectSlot(what, 0, LOCKED);
		world.expectSlot(what + ", the dirt", 10, "dirt 3");
	}

	private void creativeItemTab(Runnable open) {
		setUp("creative", open);
		screens.openCreativeTab(CreativeModeTabs.BUILDING_BLOCKS);
		screens.click(showing(LOCKED));
		stays("creative items, click");
		screens.shiftClick(showing(LOCKED));
		stays("creative items, shift-click");
		screens.key(showing(LOCKED), options -> options.keyDrop);
		stays("creative items, Q");
		screens.key(slot -> !(slot.container instanceof Inventory) && slot.hasItem(), options -> options.keyHotbarSlots[0]);
		stays("creative items, a new item with a number key");
		screens.key(slot -> !(slot.container instanceof Inventory) && slot.hasItem(), options -> options.keyHotbarSlots[1]);
		world.expectSlot("the same key works on another slot", 1, "oak_log 64");
		screens.close();
	}

	private void clearingAndToolbars(Runnable open) {
		setUp("creative", open);
		world.give(1, "clay");
		screens.openCreativeTab(CreativeModeTabs.INVENTORY);
		Object bin = context.computeOnClient(Screens::bin);
		screens.shiftClick(slot -> slot == bin);
		world.expect("clearing the inventory", 1, "torch", "-", "-", "-", "-", "-", "-", "-", "-");
		world.expectSlot("clears the rest", 10, "- 0");
		screens.close();

		world.give(1, "clay");
		context.waitTicks(2);
		context.runOnClient(client -> CreativeModeInventoryScreen.handleHotbarLoadOrSave(client, 0, true, false));
		context.waitTicks(4);
		world.expect("loading an empty toolbar", 1, "torch", "-", "-", "-", "-", "-", "-", "-", "-");
	}
}
