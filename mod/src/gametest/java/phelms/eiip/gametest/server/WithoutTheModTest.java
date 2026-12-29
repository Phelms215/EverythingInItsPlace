package phelms.eiip.gametest.server;

import static phelms.eiip.gametest.server.Scene.STONE;
import static phelms.eiip.gametest.server.Scene.box;
import static phelms.eiip.gametest.server.Scene.in;
import static phelms.eiip.gametest.server.Scene.stack;

import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.LockCode;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import phelms.eiip.server.OpenBoxMenu;
import phelms.eiip.server.ServerConfig;
import phelms.eiip.server.ServerPart;

/** A player whose client hasn't the mod: only packets that vanilla sends (DESIGN.md 6.4, 6.5 and 8). */
public final class WithoutTheModTest {
	private static final int LEFT = 0;
	private static final int RIGHT = 1;
	/** The box, in the main inventory, where the inventory's own menu has the same numbers. */
	private static final int BOX = 12;
	/** What the open box's menu adds to a main inventory slot: its 27 slots come first, and 9-35 follow. */
	private static final int SHIFT = 27 - 9;

	private static Scene scene(GameTestHelper test, boolean allowPull, boolean allowOpen) {
		ServerPart.use(new ServerConfig(allowPull, allowOpen, false, 0));
		return new Scene(test);
	}

	/** Opens a box with 40 stone in its first slot. */
	private static Scene opened(GameTestHelper test) {
		Scene scene = scene(test, true, true);
		scene.give(BOX, box(stack(Items.STONE, 40)));
		scene.click(BOX, RIGHT, ContainerInput.PICKUP);
		expectOpen(scene, true, "after a right-click");
		return scene;
	}

	private static void expectOpen(Scene scene, boolean open, String when) {
		scene.test.assertValueEqual(scene.player.containerMenu instanceof OpenBoxMenu, open, "open " + when);
	}

	private static void expectItems(Scene scene, Map<String, Integer> wanted, String when) {
		scene.test.assertValueEqual(scene.count(), wanted, "items " + when);
	}

	@GameTest
	public void everyChangeIsInTheBoxAtOnce(GameTestHelper test) {
		Scene scene = opened(test);
		scene.give(20, stack(Items.DIRT, 7));
		scene.give(21, box());
		Map<String, Integer> before = scene.count();
		scene.click(20 + SHIFT, LEFT, ContainerInput.QUICK_MOVE);
		test.assertValueEqual(in(scene.item(BOX)).size(), 2, "stacks in the box after a shift-click");
		scene.click(21 + SHIFT, LEFT, ContainerInput.QUICK_MOVE);
		test.assertTrue(scene.item(21).is(Items.SHULKER_BOX), "a box stays out of a box");
		scene.click(0, LEFT, ContainerInput.PICKUP);
		test.assertValueEqual(in(scene.item(BOX)).size(), 1, "stacks in the box with the stone on the cursor");
		scene.click(5, LEFT, ContainerInput.PICKUP);
		scene.click(5, LEFT, ContainerInput.QUICK_MOVE);
		expectItems(scene, before, "after moving them about");
		scene.player.closeContainer();
		expectItems(scene, before, "after closing");
		scene.click(BOX, RIGHT, ContainerInput.PICKUP);
		scene.click(1, RIGHT, ContainerInput.PICKUP);
		expectItems(scene, before, "opened again");
		scene.done();
	}

	@GameTest
	public void theOpenBoxStaysWhereItIs(GameTestHelper test) {
		for (int slot : new int[] {BOX, 3, 40}) {
			Scene scene = scene(test, true, true);
			scene.give(slot, box(stack(Items.STONE, 40)));
			scene.give(5, stack(Items.DIRT, 7));
			ItemStack box = scene.item(slot);
			int before = slot == 40 ? 45 : slot < 9 ? 36 + slot : slot;
			scene.click(before, RIGHT, ContainerInput.PICKUP);
			expectOpen(scene, true, "in slot " + slot);
			Map<String, Integer> items = scene.count();
			int own = slot < 9 ? 54 + slot : slot + SHIFT;
			for (ContainerInput input : ContainerInput.values()) {
				for (int button : new int[] {LEFT, RIGHT, 5, 40}) {
					if (slot != 40) {
						scene.click(own, button, input);
					}
				}
			}
			if (slot != BOX) {
				scene.click(0, slot, ContainerInput.SWAP);
				scene.click(54 + 5, slot, ContainerInput.SWAP);
			}
			test.assertTrue(scene.item(slot) == box, "the box is still in slot " + slot);
			expectOpen(scene, true, "after every click on slot " + slot);
			expectItems(scene, items, "after every click on slot " + slot);
			test.getLevel().getServer().getPlayerList().remove(scene.player);
		}
		test.succeed();
	}

	/** By a command, a plugin or a forged packet, as the menu refuses it. */
	@GameTest
	public void theOpenBoxIsTakenAway(GameTestHelper test) {
		Scene scene = opened(test);
		ItemStack box = scene.item(BOX);
		scene.give(BOX, ItemStack.EMPTY);
		scene.click(0, LEFT, ContainerInput.QUICK_MOVE);
		test.assertTrue(scene.item(8).isEmpty(), "nothing comes out of a box that is gone");
		scene.player.containerMenu.getSlot(0).set(ItemStack.EMPTY);
		test.assertValueEqual(in(box).size(), 1, "stacks in the box that was taken away");
		scene.player.tick();
		expectOpen(scene, false, "a tick later");
		scene.done();
	}

	@GameTest
	public void dyingWithABoxOpen(GameTestHelper test) {
		Scene scene = opened(test);
		scene.give(20, stack(Items.DIRT, 7));
		scene.click(20 + SHIFT, LEFT, ContainerInput.QUICK_MOVE);
		Map<String, Integer> before = scene.count();
		scene.click(0, RIGHT, ContainerInput.PICKUP);
		scene.player.setHealth(0);
		scene.player.die(test.getLevel().damageSources().generic());
		test.assertTrue(scene.item(BOX).isEmpty(), "the box dropped");
		expectItems(scene, before, "after dying");
		scene.done();
	}

	@GameTest
	public void leavingWithABoxOpen(GameTestHelper test) {
		Scene scene = opened(test);
		scene.give(20, stack(Items.DIRT, 7));
		scene.click(20 + SHIFT, LEFT, ContainerInput.QUICK_MOVE);
		Map<String, Integer> before = scene.count();
		scene.click(0, RIGHT, ContainerInput.PICKUP);
		scene.rejoin();
		expectItems(scene, before, "after a rejoin");
		test.assertValueEqual(in(scene.item(BOX)).size(), 2, "stacks in the box after a rejoin");
		scene.done();
	}

	@GameTest
	public void clicksThatOpenNothing(GameTestHelper test) {
		Scene scene = scene(test, true, false);
		scene.give(BOX, box(stack(Items.STONE, 40)));
		staysVanilla(scene, "not allowed by the server");

		ServerPart.use(new ServerConfig(true, true, false, 0));
		scene.click(BOX, LEFT, ContainerInput.PICKUP);
		expectOpen(scene, false, "after a left-click");
		scene.click(BOX, RIGHT, ContainerInput.PICKUP);
		test.assertTrue(scene.item(BOX).is(Items.SHULKER_BOX), "a right-click puts the box back");
		expectOpen(scene, false, "with an item on the cursor");

		scene.item(BOX).set(DataComponents.LOCK, LockCode.NO_LOCK);
		staysVanilla(scene, "a lock");
		scene.item(BOX).remove(DataComponents.LOCK);
		scene.item(BOX).set(DataComponents.CONTAINER_LOOT, new SeededContainerLoot(BuiltInLootTables.SIMPLE_DUNGEON, 1));
		staysVanilla(scene, "loot not rolled yet");
		scene.item(BOX).remove(DataComponents.CONTAINER_LOOT);

		scene.command("eiip open off");
		scene.rejoin();
		staysVanilla(scene, "turned off by the player, before a rejoin");
		scene.command("eiip open on");
		scene.click(BOX, RIGHT, ContainerInput.PICKUP);
		expectOpen(scene, true, "turned on again");
		scene.done();
	}

	/** The right-click takes the box on the cursor, as ever. Puts it back. */
	private static void staysVanilla(Scene scene, String why) {
		scene.click(BOX, RIGHT, ContainerInput.PICKUP);
		expectOpen(scene, false, why);
		scene.test.assertTrue(scene.player.inventoryMenu.getCarried().is(Items.SHULKER_BOX), "the box is on the cursor: " + why);
		scene.click(BOX, LEFT, ContainerInput.PICKUP);
	}

	@GameTest
	public void pickBlockPulls(GameTestHelper test) {
		Scene scene = scene(test, true, false);
		scene.give(BOX, box(stack(Items.STONE, 40), stack(Items.TORCH, 5)));
		scene.give(0, stack(Items.DIRT, 7));
		Map<String, Integer> before = scene.count();

		scene.command("eiip pull off");
		scene.rejoin();
		scene.pick();
		test.assertTrue(scene.item(1).isEmpty(), "nothing is pulled when the player turned it off");
		scene.command("eiip pull on");
		ServerPart.use(new ServerConfig(false, false, false, 0));
		scene.pick();
		test.assertTrue(scene.item(1).isEmpty(), "nothing is pulled when the server doesn't allow it");

		ServerPart.use(new ServerConfig(true, false, false, 0));
		scene.pick();
		test.assertTrue(ItemStack.matches(scene.item(1), stack(Items.STONE, 40)), "the stone is in vanilla's slot");
		test.assertValueEqual(scene.player.getInventory().getSelectedSlot(), 1, "selected slot");
		expectItems(scene, before, "after a pull");

		scene.player.getInventory().setSelectedSlot(5);
		scene.pick();
		test.assertValueEqual(scene.player.getInventory().getSelectedSlot(), 1, "selected by vanilla, as it is in the hotbar");
		test.setBlock(STONE, Blocks.CLAY);
		String slots = scene.slots();
		scene.pick();
		test.assertValueEqual(scene.slots(), slots, "slots after picking what the player doesn't have");
		scene.done();
	}
}
