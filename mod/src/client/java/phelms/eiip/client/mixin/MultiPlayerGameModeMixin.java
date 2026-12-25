package phelms.eiip.client.mixin;

import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.client.lock.HardLock;

/** Pick block, dropping and container clicks: the mod acts before the packet is sent. */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "handlePickItemFromBlock", at = @At("HEAD"), cancellable = true)
	private void eiip$pickBlock(BlockPos pos, boolean includeData, CallbackInfo ci) {
		if (minecraft.level == null || minecraft.player == null) {
			return;
		}
		BlockState state = minecraft.level.getBlockState(pos);
		boolean withData = includeData && minecraft.player.hasInfiniteMaterials();
		// Only a block entity holds data the client doesn't have; the rest is in the block state.
		if (EverythingInItsPlaceClient.picks().pick(Either.left(pos),
				state.getCloneItemStack(minecraft.level, pos, withData), withData && state.hasBlockEntity())) {
			ci.cancel();
		}
	}

	/** Hard lock: Q and Ctrl+Q. The client takes the item out before it tells the server, so stop it first. */
	@Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
	private void eiip$dropItem(LocalPlayer player, boolean all, CallbackInfo ci) {
		if (HardLock.holdsSelected(player.getInventory())) {
			ci.cancel();
		}
	}

	/** Hard lock: clicks in every screen except the creative one. */
	@Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
	private void eiip$click(int containerId, int slotId, int button, ContainerInput input, Player player, CallbackInfo ci) {
		Slot slot = slotId >= 0 && slotId < player.containerMenu.slots.size() ? player.containerMenu.getSlot(slotId) : null;
		if (!HardLock.allowsClick(slot, button, input)) {
			ci.cancel();
		}
	}

	@Inject(method = "handlePickItemFromEntity", at = @At("HEAD"), cancellable = true)
	private void eiip$pickEntity(Entity entity, boolean includeData, CallbackInfo ci) {
		// The server gives the same item with or without Ctrl.
		if (EverythingInItsPlaceClient.picks().pick(Either.right(entity.getId()), entity.getPickResult(), false)) {
			if (includeData) {
				EverythingInItsPlaceClient.picks().askForProfile(entity);
			}
			ci.cancel();
		}
	}
}
