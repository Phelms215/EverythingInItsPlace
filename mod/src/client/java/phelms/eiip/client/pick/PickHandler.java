package phelms.eiip.client.pick;

import com.mojang.datafixers.util.Either;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import phelms.eiip.client.ServerSupport;
import phelms.eiip.client.mixin.MultiPlayerGameModeAccessor;
import phelms.eiip.network.PullPayload;
import phelms.eiip.network.PullResultPayload;
import phelms.eiip.network.PullResultPayload.Status;
import phelms.eiip.rules.ItemKey;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.PickPlan;
import phelms.eiip.rules.PickPlanner;
import phelms.eiip.rules.PickPlanner.GameMode;
import phelms.eiip.rules.PickPlanner.Pull;
import phelms.eiip.rules.RoundRobin;
import phelms.eiip.rules.TargetChooser.Target;
import phelms.eiip.server.CarriedBoxes;

/** Carries out Pick Block with packets a vanilla client may send (DESIGN.md 4.1 and 5.2). */
public final class PickHandler {
	private static final int COPY_WAIT_MILLIS = 1000;
	private static final int PULL_WAIT_MILLIS = 2000;

	private final Minecraft minecraft = Minecraft.getInstance();
	private final Supplier<Loadout> loadout;
	private final RoundRobin pointer;
	/** The emptied slot the server is about to fill with a Ctrl+pick, and when to stop waiting for it. */
	private int copySlot = PickPlan.NO_SLOT;
	private long copyDeadline;
	/** The slot of the last pick left to the server, and what it held then; null when there is none. */
	private Target serverTarget;
	private ItemKey serverTargetHeld;
	/** The shulker pull the server hasn't answered yet; null when there is none. */
	private Target pullTarget;
	private int pullId;
	private long pullDeadline;

	public PickHandler(Supplier<Loadout> loadout) {
		this.loadout = loadout;
		this.pointer = new RoundRobin(loadout.get().rotation());
	}

	/** Starts the pick order over: on joining a world, a profile change or an edited order. */
	public void resetPointer() {
		copySlot = PickPlan.NO_SLOT;
		serverTarget = null;
		pullTarget = null;
		pointer.reset(loadout.get().rotation());
	}

	/**
	 * Handles one press of Pick Block.
	 *
	 * @param from the block, or the id of the entity, that was picked
	 * @param picked the picked item, as far as the client knows it; empty or null when there is none
	 * @param copyData the press copies block data that only the server has
	 * @return whether the press is handled, so vanilla must not send its own packet
	 */
	public boolean pick(Either<BlockPos, Integer> from, ItemStack picked, boolean copyData) {
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.gameMode == null) {
			return false;
		}
		GameMode mode = switch (minecraft.gameMode.getPlayerMode()) {
			case SURVIVAL, ADVENTURE -> GameMode.SURVIVAL_OR_ADVENTURE;
			case CREATIVE -> GameMode.CREATIVE;
			case SPECTATOR -> GameMode.SPECTATOR;
		};
		settleServerPick(player);
		List<ItemKey> inventory = StackKey.of(player.getInventory().getNonEquipmentItems());
		PickPlan plan = PickPlanner.plan(loadout.get(), new PickPlanner.Request(
				mode, inventory, player.getInventory().getSelectedSlot(), StackKey.of(picked), copyData, isMoving(player), pull(player, picked)), pointer);
		if (plan instanceof PickPlan.Vanilla) {
			return false;
		}
		// A click on the player's inventory is only valid while no other menu is open.
		return player.containerMenu != player.inventoryMenu || awaitingCopy(player) || awaitingPull() || carryOut(plan, from, picked, player);
	}

	/** Returns whether that was all; false lets vanilla send its packet. */
	private boolean carryOut(PickPlan plan, Either<BlockPos, Integer> from, ItemStack picked, LocalPlayer player) {
		switch (plan) {
			case PickPlan.Select(int slot) -> select(player, slot);
			case PickPlan.SwapFromInventory(int stored, var target) -> {
				// Main inventory slots 9-35 have the same numbers in the inventory menu.
				minecraft.gameMode.handleContainerInput(
						player.inventoryMenu.containerId, stored, target.slot(), ContainerInput.SWAP, player);
				selectFilled(player, target);
			}
			case PickPlan.CreativePut(var target, int displacedTo) -> {
				// The server refuses items this world has switched off, so don't show one here.
				if (picked.isItemEnabled(player.level().enabledFeatures())) {
					moveAside(player, target.slot(), displacedTo);
					setCreativeSlot(player, target.slot(), picked);
					selectFilled(player, target);
				}
			}
			case PickPlan.CreativeCopyData(var target, int displacedTo) -> {
				moveAside(player, target.slot(), displacedTo);
				selectFilled(player, target);
				copySlot = target.slot();
				copyDeadline = Util.getMillis() + COPY_WAIT_MILLIS;
				// Vanilla's packet makes the server fill the first empty slot from the selected one: the target.
				return false;
			}
			case PickPlan.LetServerDecide(var target) -> {
				serverTarget = target;
				serverTargetHeld = StackKey.of(player.getInventory().getItem(target.slot()).copy());
				select(player, target.slot());
				// The server puts the item in the first empty slot from the selected one: the target.
				return false;
			}
			case PickPlan.PullFromShulker(var target) -> pull(from, target);
			case PickPlan.ServerCannotPull() -> player.sendOverlayMessage(
					Component.translatable("everything-in-its-place.server_cannot_pull"));
			case PickPlan.Nothing() -> { }
			case PickPlan.Vanilla() -> {
				return false;
			}
		}
		return true;
	}

	/**
	 * Vanilla's other use of Ctrl+pick: the server prints the profile of a player or mannequin for
	 * a creative operator. A server could still give an item for it, so this only asks from a slot
	 * that sends such an item to one of the rotation's slots. With no such slot it doesn't ask.
	 */
	public void askForProfile(Entity entity) {
		LocalPlayer player = minecraft.player;
		ItemStack picked = entity.getPickResult();
		if (!(entity instanceof Avatar) || picked != null && !picked.isEmpty()
				|| !player.canUseGameMasterBlocks() || awaitingCopy(player)) {
			return;
		}
		Inventory inventory = player.getInventory();
		int selected = inventory.getSelectedSlot();
		for (int i = 0; i < Loadout.HOTBAR_SIZE; i++) {
			// The selected slot first: then the server never sees another one.
			int from = (selected + i) % Loadout.HOTBAR_SIZE;
			inventory.setSelectedSlot(from);
			if (loadout.get().rotation().contains(inventory.getSuitableHotbarSlot())) {
				select(player, from);
				player.connection.send(new ServerboundPickItemFromEntityPacket(entity.getId(), true));
				break;
			}
		}
		select(player, selected);
	}

	/** The client sees into its own boxes, so it only asks for what is there. */
	private static Pull pull(LocalPlayer player, ItemStack picked) {
		boolean lacksMod = ServerSupport.state() == ServerSupport.State.NOT_INSTALLED;
		if (picked == null || picked.isEmpty() || !lacksMod && !ServerSupport.canPull()
				|| CarriedBoxes.find(player.getInventory().getNonEquipmentItems(), picked, PickPlan.NO_SLOT).isEmpty()) {
			return Pull.NO;
		}
		return lacksMod ? Pull.SERVER_LACKS_MOD : Pull.YES;
	}

	/** Shows nothing before the server has answered; its inventory update brings the item. */
	private void pull(Either<BlockPos, Integer> from, Target target) {
		pullTarget = target;
		pullDeadline = Util.getMillis() + PULL_WAIT_MILLIS;
		ClientPlayNetworking.send(new PullPayload(++pullId, from, target.slot()));
	}

	public void pullAnswered(PullResultPayload result) {
		if (pullTarget != null && result.requestId() == pullId) {
			if (result.status() == Status.OK && pullTarget.fromRotation()) {
				pointer.advancePast(pullTarget.slot());
			}
			pullTarget = null;
		}
	}

	/** One pull at a time: until the answer, the client doesn't know what its slots will hold. */
	private boolean awaitingPull() {
		if (pullTarget != null && Util.getMillis() >= pullDeadline) {
			pullTarget = null;
		}
		return pullTarget != null;
	}

	/**
	 * A pick left to the server uses up its turn only when something arrived. Otherwise each press
	 * on a block the player doesn't have would send the selector round the pick slots.
	 */
	private void settleServerPick(LocalPlayer player) {
		if (serverTarget != null && serverTarget.fromRotation() && !Objects.equals(
				serverTargetHeld, StackKey.of(player.getInventory().getItem(serverTarget.slot())))) {
			pointer.advancePast(serverTarget.slot());
		}
		serverTarget = null;
	}

	/**
	 * Whether a Ctrl+pick is still on its way. Until it lands, the client sees the target as
	 * empty while the server may have filled it, so another pick could end up in a locked slot.
	 */
	private boolean awaitingCopy(LocalPlayer player) {
		if (copySlot != PickPlan.NO_SLOT && (Util.getMillis() >= copyDeadline
				|| player.getInventory().getSelectedSlot() != copySlot
				|| !player.getInventory().getItem(copySlot).isEmpty())) {
			copySlot = PickPlan.NO_SLOT;
		}
		return copySlot != PickPlan.NO_SLOT;
	}

	/** Creative: moves a hotbar item to an empty main-inventory slot, if there is one to move it to. */
	private void moveAside(LocalPlayer player, int slot, int to) {
		if (to != PickPlan.NO_SLOT) {
			setCreativeSlot(player, to, player.getInventory().getItem(slot));
			setCreativeSlot(player, slot, ItemStack.EMPTY);
		}
	}

	private void setCreativeSlot(LocalPlayer player, int slot, ItemStack stack) {
		player.getInventory().setItem(slot, stack);
		int menuSlot = slot < Loadout.HOTBAR_SIZE ? InventoryMenu.USE_ROW_SLOT_START + slot : slot;
		// In singleplayer the packet hands this very stack to the server, so give it its own.
		minecraft.gameMode.handleCreativeModeItemAdd(stack.copy(), menuSlot);
	}

	private void selectFilled(LocalPlayer player, Target target) {
		if (target.fromRotation()) {
			pointer.advancePast(target.slot());
		}
		select(player, target.slot());
	}

	private void select(LocalPlayer player, int slot) {
		player.getInventory().setSelectedSlot(slot);
		((MultiPlayerGameModeAccessor) minecraft.gameMode).eiip$sendSelectedSlot();
	}

	private static boolean isMoving(LocalPlayer player) {
		return player.input.getMoveVector().lengthSquared() > 0
				|| player.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4
				|| !player.onGround();
	}
}
