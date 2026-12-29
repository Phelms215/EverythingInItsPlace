package phelms.eiip.server;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.player.PlayerPickItemEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import phelms.eiip.EverythingInItsPlace;
import phelms.eiip.network.HelloPayload.Access;
import phelms.eiip.network.PullPayload;
import phelms.eiip.network.PullResultPayload.Status;
import phelms.eiip.server.CarriedBoxes.Found;

/**
 * Handles a pull from start to end in one step on the server thread, so nothing can come in between.
 * Everything is worked out before anything changes: a refusal changes nothing.
 */
public final class ShulkerPull {
	private static final Identifier PERMISSION = Identifier.fromNamespaceAndPath(EverythingInItsPlace.MOD_ID, "pull");
	private static final int FIRST_STORAGE_SLOT = 9;

	private final ServerConfig config;
	private final Map<ServerPlayer, Integer> lastPull = new WeakHashMap<>();

	public ShulkerPull(ServerConfig config) {
		this.config = config;
	}

	public int cooldownTicks() {
		return config.cooldownTicks();
	}

	/** Whether this player may pull, their own choice included. */
	public Access access(ServerPlayer player) {
		Access access = serverAccess(player);
		return access == Access.ALLOWED && PlayerChoices.pullOff(player) ? Access.PLAYER_OFF : access;
	}

	Access serverAccess(ServerPlayer player) {
		if (!config.allowPull()) {
			return Access.DISABLED;
		}
		// Without a permission mod, only operators have it.
		return config.requirePermission() && !player.checkPermission(PERMISSION, PermissionLevel.GAMEMASTERS)
				? Access.NO_PERMISSION
				: Access.ALLOWED;
	}

	/** A pull asked for by a client with the mod. */
	public Status pull(ServerPlayer player, PullPayload request) {
		int target = request.targetSlot();
		Status refusal = refusal(player, target);
		return refusal != null ? refusal
				: pull(player, request.target().map(pos -> picked(player, pos), id -> picked(player, id)), target);
	}

	/** A pick by a client without the mod, into the slot vanilla would use. */
	Status pullForVanilla(ServerPlayer player, ItemStack picked) {
		Inventory inventory = player.getInventory();
		if (inventory.findSlotMatchingItem(picked) != Inventory.NOT_FOUND_INDEX) {
			return Status.IN_INVENTORY; // Vanilla's to handle, so it doesn't count as a pull.
		}
		int target = inventory.getSuitableHotbarSlot();
		Status refusal = refusal(player, target);
		return refusal != null ? refusal : pull(player, picked, target);
	}

	/** Why this player can't pull now, or null. If they can, the wait for the next pull starts. */
	private Status refusal(ServerPlayer player, int target) {
		switch (access(player)) {
			case DISABLED:
				return Status.DISABLED;
			case NO_PERMISSION:
				return Status.NO_PERMISSION;
			case PLAYER_OFF:
				return Status.PLAYER_OFF;
			case ALLOWED:
				break;
		}
		GameType mode = player.gameMode();
		if (!Inventory.isHotbarSlot(target) || player.isDeadOrDying()
				|| mode != GameType.SURVIVAL && mode != GameType.ADVENTURE) {
			return Status.BAD_REQUEST;
		}
		if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) {
			return Status.SCREEN_OPEN;
		}
		int now = player.level().getServer().getTickCount();
		Integer last = lastPull.get(player);
		if (last != null && now - last < config.cooldownTicks()) {
			return Status.RATE_LIMITED;
		}
		lastPull.put(player, now);
		return null;
	}

	private static Status pull(ServerPlayer player, ItemStack wanted, int target) {
		if (wanted == null || wanted.isEmpty() || !wanted.isItemEnabled(player.level().enabledFeatures())
				|| !wanted.getItem().canFitInsideContainerItems()) {
			return Status.BAD_REQUEST;
		}
		Inventory inventory = player.getInventory();
		if (inventory.findSlotMatchingItem(wanted) != Inventory.NOT_FOUND_INDEX) {
			return Status.IN_INVENTORY;
		}
		Optional<Found> found = CarriedBoxes.find(inventory.getNonEquipmentItems(), wanted, target);
		return found.isEmpty() ? Status.NOT_FOUND : take(player, found.get(), target);
	}

	/** The item vanilla would pick, with vanilla's limits on how far away it may be. */
	private static ItemStack picked(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		if (!player.isWithinBlockInteractionRange(pos, 1.0) || !level.isLoaded(pos)) {
			return null;
		}
		BlockState state = level.getBlockState(pos);
		ItemStack changed = PlayerPickItemEvents.BLOCK.invoker().onPickItemFromBlock(player, pos, state, false);
		return changed != null ? changed : state.getCloneItemStack(level, pos, false);
	}

	private static ItemStack picked(ServerPlayer player, int entityId) {
		Entity entity = player.level().getEntityOrPart(entityId);
		if (entity == null || !player.isWithinEntityInteractionRange(entity, 3.0)) {
			return null;
		}
		ItemStack changed = PlayerPickItemEvents.ENTITY.invoker().onPickItemFromEntity(player, entity, false);
		return changed != null ? changed : entity.getPickResult();
	}

	private static Status take(ServerPlayer player, Found found, int target) {
		Inventory inventory = player.getInventory();
		ItemStack taken = found.contents().get(found.index());
		ItemStack left = ItemStack.EMPTY;
		ItemStack displaced = inventory.getItem(target);
		int displacedTo = displaced.isEmpty() ? Inventory.NOT_FOUND_INDEX : emptyStorageSlot(inventory);
		if (!displaced.isEmpty() && displacedTo == Inventory.NOT_FOUND_INDEX) {
			if (!displaced.getItem().canFitInsideContainerItems()) {
				return Status.NO_ROOM;
			}
			left = displaced;
		}
		found.contents().set(found.index(), left);
		ItemStack box = inventory.getItem(found.slot()).copy();
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(found.contents()));

		if (player.isUsingItem()) {
			player.stopUsingItem();
		}
		inventory.setItem(found.slot(), box);
		if (displacedTo != Inventory.NOT_FOUND_INDEX) {
			inventory.setItem(displacedTo, displaced);
		}
		inventory.setItem(target, taken);
		inventory.setSelectedSlot(target);
		player.connection.send(new ClientboundSetHeldSlotPacket(target));
		player.inventoryMenu.broadcastChanges();
		return Status.OK;
	}

	private static int emptyStorageSlot(Inventory inventory) {
		for (int slot = FIRST_STORAGE_SLOT; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (inventory.getItem(slot).isEmpty()) {
				return slot;
			}
		}
		return Inventory.NOT_FOUND_INDEX;
	}
}
