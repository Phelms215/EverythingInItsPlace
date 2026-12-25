package phelms.eiip.gametest;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import phelms.eiip.client.EverythingInItsPlaceClient;

/** A singleplayer world with a block in front of the player to pick. Slots are inventory indices. */
final class PickWorld {
	private final ClientGameTestContext context;
	private final TestSingleplayerContext world;
	private final BlockPos target;

	PickWorld(ClientGameTestContext context, TestSingleplayerContext world) {
		this.context = context;
		this.world = world;
		BlockPos feet = world.getServer().computeOnServer(server -> player(server).blockPosition());
		target = feet.offset(2, 1, 0);
	}

	static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	void command(String command) {
		world.getServer().runCommand(command);
	}

	/** Back at the start, an empty inventory in this game mode, slot 1 selected, and the pick order started over. */
	void reset(String gameMode) {
		command("gamemode " + gameMode + " @a");
		command("clear @a");
		command("tp @a " + (target.getX() - 1.5) + " " + (target.getY() - 1) + " " + (target.getZ() + 0.5));
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		context.runOnClient(client -> EverythingInItsPlaceClient.picks().resetPointer());
		context.waitTicks(3);
	}

	void give(int slot, String item) {
		command("item replace entity @a " + (slot < 9 ? "hotbar." + slot : "inventory." + (slot - 9)) + " with " + item);
	}

	/** Looks at a block of this kind and presses Pick Block. It floats, so not sand or gravel. */
	void pick(Block block) {
		place(block);
		press();
	}

	/** The same with Ctrl held. */
	void copy(Block block) {
		place(block);
		pressWithCtrl();
	}

	/** Places a chest named "Loot" with 5 diamonds in it and looks at it. */
	void placeLootChest() {
		clearTarget();
		command("setblock " + target.getX() + " " + target.getY() + " " + target.getZ()
				+ " chest{CustomName:\"Loot\",Items:[{Slot:0b,id:\"minecraft:diamond\",count:5}]}");
		context.waitFor(client -> client.level.getBlockState(target).is(Blocks.CHEST));
		aim();
	}

	/** Gives the client time to hear about the inventory first. */
	void pressWithCtrl() {
		context.waitTicks(2);
		context.getInput().holdControl();
		press();
		context.getInput().releaseControl();
	}

	/**
	 * Ctrl+picks the target and a barrel above it in one tick, so the second pick comes before the
	 * server's answer to the first. A second chest like the first would only be selected.
	 */
	void copyTargetAndBarrelAtOnce() {
		BlockPos barrel = target.above();
		world.getServer().runOnServer(server ->
				player(server).level().setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState()));
		context.waitFor(client -> client.level.getBlockState(barrel).is(Blocks.BARREL));
		context.waitTicks(2);
		context.runOnClient(client -> {
			client.gameMode.handlePickItemFromBlock(target, true);
			client.gameMode.handlePickItemFromBlock(barrel, true);
		});
		context.waitTicks(4);
	}

	/**
	 * Picks one of these blocks every tick, in a fixed jumbled order, while jumping. They stand
	 * around the target.
	 */
	void pickEveryTick(int ticks, Block... blocks) {
		List<BlockPos> places = new ArrayList<>();
		for (int i = 0; i < blocks.length; i++) {
			BlockPos place = target.offset(0, 0, i - 1);
			places.add(place);
			Block block = blocks[i];
			world.getServer().runOnServer(server -> player(server).level().setBlockAndUpdate(place, block.defaultBlockState()));
			context.waitFor(client -> client.level.getBlockState(place).is(block));
		}
		context.getInput().holdKey(options -> options.keyJump);
		for (int tick = 0; tick < ticks; tick++) {
			BlockPos place = places.get(tick * 7 % 11 % places.size());
			context.runOnClient(client -> client.gameMode.handlePickItemFromBlock(place, false));
			context.waitTick();
		}
		context.getInput().releaseKey(options -> options.keyJump);
		context.waitTicks(20);
		for (BlockPos place : places) {
			world.getServer().runOnServer(server -> player(server).level().setBlockAndUpdate(place, Blocks.AIR.defaultBlockState()));
		}
	}

	/** Every slot of the inventory with what is in the boxes, which must be the same on both sides. */
	List<String> everything(String what) {
		context.waitTicks(4);
		List<String> client = context.computeOnClient(c -> all(c.player.getInventory()));
		List<String> server = world.getServer().computeOnServer(s -> all(player(s).getInventory()));
		if (!client.equals(server)) {
			throw new AssertionError(what + ": out of step\n  client " + client + "\n  server " + server);
		}
		return server;
	}

	private static List<String> all(Inventory inventory) {
		List<String> all = new ArrayList<>();
		for (ItemStack stack : inventory.getNonEquipmentItems()) {
			StringBuilder text = new StringBuilder(name(stack) + " " + stack.getCount());
			stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream()
					.forEach(inner -> text.append(" + ").append(name(inner)).append(' ').append(inner.getCount()));
			all.add(text.toString());
		}
		return all;
	}

	void place(Block block) {
		setTarget(block);
		context.waitFor(client -> client.level.getBlockState(target).is(block));
		aim();
	}

	private void aim() {
		context.getInput().lookAt(target);
		context.waitTicks(2);
	}

	/** Waits until the crosshair is on an entity, then presses Pick Block. */
	void pickEntity() {
		context.waitFor(client -> client.hitResult != null && client.hitResult.getType() == HitResult.Type.ENTITY);
		press();
	}

	void press() {
		context.getInput().pressKey(options -> options.keyPickItem);
		context.waitTicks(4);
	}

	void clearTarget() {
		setTarget(Blocks.AIR);
	}

	/** Empties a chest first, or its items would drop and the player would pick them up. */
	private void setTarget(Block block) {
		world.getServer().runOnServer(server -> {
			if (player(server).level().getBlockEntity(target) instanceof Clearable container) {
				container.clearContent();
			}
			player(server).level().setBlockAndUpdate(target, block.defaultBlockState());
		});
	}

	/** Checks slots 1-9 (- for empty) and the selected slot (1-9), on the client and on the server. */
	void expect(String what, int selected, String... hotbar) {
		String wanted = selected + " " + List.of(hotbar);
		String client = context.computeOnClient(c -> describe(c.player.getInventory()));
		String server = world.getServer().computeOnServer(s -> describe(player(s).getInventory()));
		if (!client.equals(wanted) || !server.equals(wanted)) {
			throw new AssertionError(what + "\n  wanted " + wanted + "\n  client " + client + "\n  server " + server);
		}
	}

	/** Checks one slot's item and count on the server. */
	void expectSlot(String what, int slot, String wanted) {
		String found = world.getServer().computeOnServer(s -> {
			ItemStack stack = player(s).getInventory().getItem(slot);
			return name(stack) + " " + stack.getCount();
		});
		if (!found.equals(wanted)) {
			throw new AssertionError(what + ": wanted " + wanted + ", found " + found);
		}
	}

	/** Checks that a slot holds the loot chest with its name and its diamonds, on both sides. */
	void expectLoot(String what, int slot) {
		String wanted = "Loot, 5 diamond";
		String client = context.computeOnClient(c -> loot(c.player.getInventory().getItem(slot)));
		String server = world.getServer().computeOnServer(s -> loot(player(s).getInventory().getItem(slot)));
		if (!client.equals(wanted) || !server.equals(wanted)) {
			throw new AssertionError(what + ": wanted " + wanted + ", client " + client + ", server " + server);
		}
	}

	private static String loot(ItemStack chest) {
		ItemStack first = chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne();
		return chest.getHoverName().getString() + ", " + first.getCount() + " " + name(first);
	}

	private static String describe(Inventory inventory) {
		List<String> names = new ArrayList<>();
		for (int slot = 0; slot < 9; slot++) {
			names.add(name(inventory.getItem(slot)));
		}
		return inventory.getSelectedSlot() + 1 + " " + names;
	}

	static String name(ItemStack stack) {
		return stack.isEmpty() ? "-" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}
}
