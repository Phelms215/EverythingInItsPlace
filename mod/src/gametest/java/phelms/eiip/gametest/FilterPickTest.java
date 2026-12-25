package phelms.eiip.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import phelms.eiip.rules.Role;

/** The design's real-client checks 11-13: slot 7 has a filter for stairs. Slots here are 0-8. */
public final class FilterPickTest implements FabricClientGameTest {
	private static final int SEVEN = 6;
	private static final String STAIRS = "#minecraft:stairs";

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			for (Role role : new Role[] {Role.FREE, Role.PICK}) {
				PickSettings.withFilter(SEVEN, role, STAIRS, () -> {
					stairsGoToSeven(world, role);
					nothingElseDoes(world, role);
					priority(world, role);
					creative(world, role);
				});
			}
			PickSettings.withFilter(SEVEN, Role.HARD, STAIRS, () -> hardLocked(context, world));
			PickSettings.withFilter(SEVEN, Role.FREE, STAIRS, () -> theServerChangesTheTag(context, singleplayer, world));
		}
	}

	/** Slots 4-6 hold dirt, clay and bricks; the blocks to pick are in the inventory. */
	private static void start(PickWorld world, String gameMode) {
		world.reset(gameMode);
		world.give(3, "dirt");
		world.give(4, "clay");
		world.give(5, "bricks");
		world.give(20, "oak_stairs 5");
		world.give(21, "birch_stairs 6");
		world.give(22, "stone");
		world.give(23, "oak_planks");
		world.give(24, "oak_log");
	}

	/** Check 11, first half: a match replaces what is in 7, even a sword, and nothing is lost. */
	private static void stairsGoToSeven(PickWorld world, Role role) {
		start(world, "survival");
		world.give(SEVEN, "iron_sword");
		world.pick(Blocks.OAK_STAIRS);
		world.expect("check 11, oak stairs, " + role, 7,
				"-", "-", "-", "dirt", "clay", "bricks", "oak_stairs", "-", "-");
		world.expectSlot("the sword went where the stairs were", 20, "iron_sword 1");
		world.pick(Blocks.BIRCH_STAIRS);
		world.expect("check 11, birch stairs, " + role, 7,
				"-", "-", "-", "dirt", "clay", "bricks", "birch_stairs", "-", "-");
		world.expectSlot("the oak stairs went back", 21, "oak_stairs 5");
	}

	/** Check 11, second half: 7 is empty, and four other blocks still go round 4-6. */
	private static void nothingElseDoes(PickWorld world, Role role) {
		start(world, "survival");
		for (Block block : new Block[] {Blocks.STONE, Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.DIRT}) {
			world.pick(block);
		}
		world.expect("check 11, other blocks, " + role, 4,
				"-", "-", "-", "dirt", "oak_planks", "oak_log", "-", "-", "-");
	}

	/** Check 13: the filter, then an empty pick slot, then the pick order. */
	private static void priority(PickWorld world, Role role) {
		start(world, "survival");
		world.give(4, "air");
		world.pick(Blocks.OAK_STAIRS);
		world.expect("check 13, a match, " + role, 7, "-", "-", "-", "dirt", "-", "bricks", "oak_stairs", "-", "-");
		world.pick(Blocks.STONE);
		world.expect("check 13, an empty slot, " + role, 5,
				"-", "-", "-", "dirt", "stone", "bricks", "oak_stairs", "-", "-");
		start(world, "survival");
		world.pick(Blocks.STONE);
		world.expect("check 13, no empty slot, " + role, 4, "-", "-", "-", "stone", "clay", "bricks", "-", "-", "-");
	}

	private static void creative(PickWorld world, Role role) {
		world.reset("creative");
		world.pick(Blocks.OAK_STAIRS);
		world.pick(Blocks.STONE);
		world.pick(Blocks.BIRCH_STAIRS);
		world.expect("creative, " + role, 7, "-", "-", "-", "stone", "-", "-", "birch_stairs", "-", "-");
	}

	/** Check 12. */
	private static void hardLocked(ClientGameTestContext context, PickWorld world) {
		start(world, "survival");
		world.pick(Blocks.OAK_STAIRS);
		world.expect("check 12, an empty slot", 7, "-", "-", "-", "dirt", "clay", "bricks", "oak_stairs", "-", "-");
		context.getInput().pressKey(options -> options.keyDrop);
		context.waitTicks(4);
		world.expectSlot("check 12, Q", SEVEN, "oak_stairs 5");

		world.pick(Blocks.BIRCH_STAIRS);
		world.expect("check 12, a full slot", 4,
				"-", "-", "-", "birch_stairs", "clay", "bricks", "oak_stairs", "-", "-");
	}

	/** A datapack takes the birch stairs out of the tag and puts stone in: the filter follows. */
	private static void theServerChangesTheTag(
			ClientGameTestContext context, TestSingleplayerContext singleplayer, PickWorld world) {
		singleplayer.getServer().runOnServer(server -> {
			Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("eiip");
			write(pack.resolve("pack.mcmeta"),
					"{\"pack\":{\"description\":\"\",\"min_format\":129,\"max_format\":129}}");
			write(pack.resolve("data/minecraft/tags/item/stairs.json"),
					"{\"replace\":true,\"values\":[\"minecraft:stone\"]}");
		});
		world.command("reload");
		TagKey<Item> stairs = TagKey.create(Registries.ITEM, Identifier.parse("minecraft:stairs"));
		context.waitFor(client -> Items.STONE.getDefaultInstance().is(stairs));
		start(world, "survival");
		world.pick(Blocks.STONE);
		world.expect("stone is in the tag now", 7, "-", "-", "-", "dirt", "clay", "bricks", "stone", "-", "-");
		world.pick(Blocks.BIRCH_STAIRS);
		world.expect("and birch stairs aren't", 4, "-", "-", "-", "birch_stairs", "clay", "bricks", "stone", "-", "-");
	}

	private static void write(Path file, String text) {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
