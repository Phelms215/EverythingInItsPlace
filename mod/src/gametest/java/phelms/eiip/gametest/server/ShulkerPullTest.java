package phelms.eiip.gametest.server;

import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Either;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.LockCode;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import phelms.eiip.network.PullPayload;
import phelms.eiip.network.PullResultPayload.Status;
import phelms.eiip.server.ServerConfig;
import phelms.eiip.server.ShulkerPull;

/** The anti-dupe cases of DESIGN.md 8, on a real server. No item may appear or vanish, whatever the answer. */
public final class ShulkerPullTest {
	private static final BlockPos STONE = new BlockPos(1, 1, 1);
	private static final int TARGET = 3;

	/** One player looking at a stone block, with the pull they send. */
	private static final class Scene {
		final GameTestHelper test;
		final ServerPlayer player;
		ShulkerPull pull = new ShulkerPull(new ServerConfig(true, false, 0));
		PullPayload request;

		Scene(GameTestHelper test) {
			this.test = test;
			test.setBlock(STONE, Blocks.STONE);
			var server = test.getLevel().getServer();
			var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "eiip-test"), false);
			player = new ServerPlayer(server, test.getLevel(), cookie.gameProfile(), ClientInformation.createDefault());
			Connection connection = new Connection(PacketFlow.SERVERBOUND);
			new EmbeddedChannel(connection);
			server.getPlayerList().placeNewPlayer(connection, player, cookie);
			player.setGameMode(GameType.SURVIVAL);
			BlockPos feet = test.absolutePos(STONE);
			player.setPos(feet.getX() + 0.5, feet.getY() + 1, feet.getZ() + 0.5);
			player.getInventory().clearContent();
			request = new PullPayload(1, Either.left(feet), TARGET);
		}

		void give(int slot, ItemStack stack) {
			player.getInventory().setItem(slot, stack);
		}

		ItemStack item(int slot) {
			return player.getInventory().getItem(slot);
		}

		/** Pulls, and checks the answer and that no item appeared or vanished. */
		void expect(String what, Status wanted) {
			Map<String, Integer> before = count();
			String slots = slots();
			Status found = pull.pull(player, request);
			test.assertValueEqual(found, wanted, what);
			test.assertValueEqual(count(), before, what + ": items");
			if (wanted != Status.OK) {
				test.assertValueEqual(slots(), slots, what + ": slots");
			}
		}

		String slots() {
			StringBuilder all = new StringBuilder();
			for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
				all.append(stack).append(stack.getComponentsPatch()).append(';');
			}
			return all.append(player.getInventory().getSelectedSlot()).toString();
		}

		Map<String, Integer> count() {
			Map<String, Integer> all = new TreeMap<>();
			for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
				add(all, item(slot));
			}
			add(all, player.inventoryMenu.getCarried());
			for (ItemEntity dropped : test.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8))) {
				add(all, dropped.getItem());
			}
			return all;
		}

		private static void add(Map<String, Integer> all, ItemStack stack) {
			if (!stack.isEmpty()) {
				all.merge(stack.getItem().toString(), stack.getCount(), Integer::sum);
				addContents(all, stack.get(DataComponents.CONTAINER));
			}
		}

		/** Not as stacks: those that vanilla doesn't allow would be missing. */
		private static void addContents(Map<String, Integer> all, ItemContainerContents contents) {
			if (contents != null) {
				contents.nonEmptyItems().forEach(inner -> {
					all.merge(inner.item().value().toString(), inner.count(), Integer::sum);
					addContents(all, inner.get(DataComponents.CONTAINER));
				});
			}
		}

		void done() {
			test.getLevel().getServer().getPlayerList().remove(player);
			test.succeed();
		}
	}

	private static ItemStack box(ItemStack... contents) {
		ItemStack box = new ItemStack(Items.SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(contents)));
		return box;
	}

	private static ItemStack stack(Item item, int count) {
		return new ItemStack(item, count);
	}

	private static List<ItemStack> in(ItemStack box) {
		return box.get(DataComponents.CONTAINER).nonEmptyItemCopyStream().toList();
	}

	@GameTest
	public void takesOneStackFromTheFirstBox(GameTestHelper test) {
		Scene scene = new Scene(test);
		scene.give(12, box(stack(Items.TORCH, 5), stack(Items.STONE, 40), stack(Items.STONE, 64)));
		scene.give(20, box(stack(Items.STONE, 64)));
		scene.give(TARGET, stack(Items.DIRT, 7));
		scene.expect("a pull", Status.OK);
		test.assertTrue(ItemStack.matches(scene.item(TARGET), stack(Items.STONE, 40)), "the first stone stack is in the target");
		test.assertTrue(ItemStack.matches(scene.item(9), stack(Items.DIRT, 7)), "the dirt is in the first empty slot");
		test.assertValueEqual(in(scene.item(12)).size(), 2, "stacks left in the first box");
		test.assertValueEqual(in(scene.item(20)).size(), 1, "stacks left in the second box");
		test.assertValueEqual(scene.player.getInventory().getSelectedSlot(), TARGET, "selected slot");
		scene.expect("a second pull (A9, A10)", Status.IN_INVENTORY);
		scene.done();
	}

	@GameTest
	public void theBoxMoves(GameTestHelper test) {
		Scene scene = new Scene(test);
		scene.give(12, box(stack(Items.STONE, 10)));
		scene.give(30, scene.item(12));
		scene.give(12, ItemStack.EMPTY);
		scene.expect("A1: moved", Status.OK);
		scene.give(TARGET, ItemStack.EMPTY);
		scene.give(30, box(stack(Items.STONE, 10)));
		test.getLevel().addFreshEntity(new ItemEntity(test.getLevel(), scene.player.getX(), scene.player.getY(), scene.player.getZ(),
				scene.item(30)));
		scene.give(30, ItemStack.EMPTY);
		scene.expect("A2: dropped", Status.NOT_FOUND);
		scene.done();
	}

	@GameTest
	public void boxesThatAreNotSearched(GameTestHelper test) {
		Scene scene = new Scene(test);
		scene.give(12, box(box(stack(Items.STONE, 10))));
		scene.expect("A4: a box in a box", Status.NOT_FOUND);

		ItemStack two = box(stack(Items.STONE, 10));
		two.set(DataComponents.MAX_STACK_SIZE, 2);
		two.setCount(2);
		scene.give(12, two);
		scene.expect("A5: two boxes in one slot", Status.NOT_FOUND);

		ItemStack locked = box(stack(Items.STONE, 10));
		locked.set(DataComponents.LOCK, LockCode.NO_LOCK);
		scene.give(12, locked);
		scene.expect("A6: a box with a lock", Status.NOT_FOUND);

		ItemStack loot = box(stack(Items.STONE, 10));
		loot.set(DataComponents.CONTAINER_LOOT, new SeededContainerLoot(BuiltInLootTables.SIMPLE_DUNGEON, 1));
		scene.give(12, loot);
		scene.expect("A6: a box with loot not rolled yet", Status.NOT_FOUND);

		scene.give(12, box(stack(Items.TORCH, 80), stack(Items.STONE, 10)));
		scene.expect("A13: a stack that is too large, which vanilla reads as empty", Status.NOT_FOUND);

		scene.give(12, ItemStack.EMPTY);
		scene.give(TARGET, box(stack(Items.STONE, 10)));
		scene.expect("A11: the box is in the target", Status.NOT_FOUND);
		scene.done();
	}

	@GameTest
	public void pickingABox(GameTestHelper test) {
		Scene scene = new Scene(test);
		test.setBlock(STONE, Blocks.SHULKER_BOX);
		scene.give(12, box(box()));
		scene.expect("A4: a shulker box block", Status.BAD_REQUEST);
		scene.done();
	}

	@GameTest
	public void aFullInventory(GameTestHelper test) {
		Scene scene = new Scene(test);
		for (int slot = 0; slot < 36; slot++) {
			scene.give(slot, stack(Items.DIRT, 64));
		}
		scene.give(12, box(stack(Items.TORCH, 1), stack(Items.STONE, 10)));
		scene.expect("the dirt goes into the box", Status.OK);
		test.assertTrue(ItemStack.matches(in(scene.item(12)).get(1), stack(Items.DIRT, 64)), "the dirt took the stone's place");

		scene.give(12, box(stack(Items.STONE, 10)));
		scene.give(TARGET, box(stack(Items.TORCH, 1)));
		scene.expect("A12: a box can't go into a box", Status.NO_ROOM);
		scene.done();
	}

	@GameTest
	public void aBoxWithMoreThan27Stacks(GameTestHelper test) {
		Scene scene = new Scene(test);
		ItemStack[] many = new ItemStack[40];
		Arrays.setAll(many, i -> stack(i == 1 ? Items.STONE : Items.TORCH, i + 1));
		scene.give(12, box(many));
		scene.expect("a box made by a command", Status.OK);
		scene.done();
	}

	@GameTest
	public void screens(GameTestHelper test) {
		Scene scene = new Scene(test);
		scene.give(12, box(stack(Items.STONE, 10)));
		scene.player.inventoryMenu.setCarried(stack(Items.DIRT, 1));
		scene.expect("A8: an item on the cursor", Status.SCREEN_OPEN);
		scene.player.inventoryMenu.setCarried(ItemStack.EMPTY);
		scene.player.openMenu(new SimpleMenuProvider((id, inventory, player) ->
				ChestMenu.threeRows(id, inventory, new SimpleContainer(27)), Component.literal("Test")));
		scene.expect("A7: another screen", Status.SCREEN_OPEN);
		scene.done();
	}

	@GameTest
	public void playersWhoMayNot(GameTestHelper test) {
		Scene scene = new Scene(test);
		scene.give(12, box(stack(Items.STONE, 10)));
		scene.pull = new ShulkerPull(new ServerConfig(false, false, 0));
		scene.expect("A18: switched off", Status.DISABLED);
		scene.pull = new ShulkerPull(new ServerConfig(true, true, 0));
		scene.expect("A18: no permission", Status.NO_PERMISSION);
		scene.pull = new ShulkerPull(new ServerConfig(true, false, 4));
		for (GameType mode : List.of(GameType.CREATIVE, GameType.SPECTATOR)) {
			scene.player.setGameMode(mode);
			scene.expect("A14: " + mode, Status.BAD_REQUEST);
		}
		scene.player.setGameMode(GameType.SURVIVAL);
		scene.player.setHealth(0);
		scene.expect("A14: dead", Status.BAD_REQUEST);
		scene.player.setHealth(20);
		scene.expect("alive", Status.OK);
		scene.expect("A9: at once again", Status.RATE_LIMITED);
		scene.done();
	}

	@GameTest
	public void forgedRequests(GameTestHelper test) {
		Scene scene = new Scene(test);
		scene.give(12, box(stack(Items.STONE, 10)));
		PullPayload good = scene.request;
		for (int slot : new int[] {-1, 9, 40, Integer.MIN_VALUE}) {
			scene.request = new PullPayload(1, good.target(), slot);
			scene.expect("A17: slot " + slot, Status.BAD_REQUEST);
		}
		BlockPos far = test.absolutePos(STONE).above(20);
		test.getLevel().setBlockAndUpdate(far, Blocks.STONE.defaultBlockState());
		scene.request = new PullPayload(1, Either.left(far), TARGET);
		scene.expect("A16: out of reach", Status.BAD_REQUEST);
		test.getLevel().setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());
		scene.request = new PullPayload(1, Either.left(new BlockPos(20_000_000, 64, 20_000_000)), TARGET);
		scene.expect("A16: not loaded", Status.BAD_REQUEST);
		scene.request = new PullPayload(1, Either.right(Integer.MAX_VALUE), TARGET);
		scene.expect("A16: no such entity", Status.BAD_REQUEST);
		scene.request = good;
		scene.expect("the real one", Status.OK);
		scene.done();
	}
}
