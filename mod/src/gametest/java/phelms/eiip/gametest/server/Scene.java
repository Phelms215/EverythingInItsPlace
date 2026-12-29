package phelms.eiip.gametest.server;

import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Either;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import phelms.eiip.network.PullPayload;
import phelms.eiip.network.PullResultPayload.Status;
import phelms.eiip.server.ServerConfig;
import phelms.eiip.server.ShulkerPull;

/** One player looking at a stone block, with the pull they send. */
final class Scene {
	static final BlockPos STONE = new BlockPos(1, 1, 1);
	static final int TARGET = 3;

	final GameTestHelper test;
	private final GameProfile profile = new GameProfile(UUID.randomUUID(), "eiip-test");
	ServerPlayer player;
	ShulkerPull pull = new ShulkerPull(new ServerConfig(true, false, false, 0));
	PullPayload request;

	Scene(GameTestHelper test) {
		this.test = test;
		test.setBlock(STONE, Blocks.STONE);
		join();
		player.setGameMode(GameType.SURVIVAL);
		BlockPos feet = test.absolutePos(STONE);
		player.setPos(feet.getX() + 0.5, feet.getY() + 1, feet.getZ() + 0.5);
		player.getInventory().clearContent();
		request = new PullPayload(1, Either.left(feet), TARGET);
	}

	private void join() {
		var server = test.getLevel().getServer();
		var cookie = CommonListenerCookie.createInitial(profile, false);
		player = new ServerPlayer(server, test.getLevel(), profile, ClientInformation.createDefault());
		// As vanilla's PrepareSpawnTask does before placing the player.
		server.getPlayerList().loadPlayerData(new NameAndId(profile))
				.ifPresent(saved -> player.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), saved)));
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
	}

	/** Loses the connection, and joins again as the player that was saved. */
	void rejoin() {
		player.connection.onDisconnect(new DisconnectionDetails(Component.literal("Test")));
		join();
	}

	/** Clicks as the client does, through the server's packet handler. */
	void click(int slot, int button, ContainerInput input) {
		var menu = player.containerMenu;
		player.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(),
				(short) slot, (byte) button, input, Int2ObjectMaps.emptyMap(), HashedStack.EMPTY));
	}

	/** Vanilla's Pick Block on the stone. */
	void pick() {
		player.connection.handlePickItemFromBlock(new ServerboundPickItemFromBlockPacket(test.absolutePos(STONE), false));
	}

	void command(String command) {
		test.getLevel().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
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
		if (player.containerMenu != player.inventoryMenu) {
			add(all, player.containerMenu.getCarried());
		}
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

	static ItemStack box(ItemStack... contents) {
		ItemStack box = new ItemStack(Items.SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(contents)));
		return box;
	}

	static ItemStack stack(Item item, int count) {
		return new ItemStack(item, count);
	}

	static List<ItemStack> in(ItemStack box) {
		return box.get(DataComponents.CONTAINER).nonEmptyItemCopyStream().toList();
	}
}
