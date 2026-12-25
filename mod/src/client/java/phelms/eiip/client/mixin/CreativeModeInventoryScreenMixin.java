package phelms.eiip.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import phelms.eiip.client.lock.HardLock;

/** Hard lock: the creative screen changes slots itself instead of sending container clicks. */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeModeInventoryScreenMixin {
	@Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
	private void eiip$click(SlotWidget widget, int slotId, int button, ContainerInput input, CallbackInfo ci) {
		if (!HardLock.allowsClick(widget == null ? null : widget.slot(), button, input)) {
			ci.cancel();
		}
	}

	/** Shift-click on the bin empties every slot except the hard-locked ones. */
	@WrapWithCondition(method = "slotClicked", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/inventory/Slot;set(Lnet/minecraft/world/item/ItemStack;)V"))
	private boolean eiip$clearSlot(Slot slot, ItemStack empty) {
		return !HardLock.holds(slot);
	}

	@WrapWithCondition(method = "slotClicked", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handleCreativeModeItemAdd(Lnet/minecraft/world/item/ItemStack;I)V"))
	private boolean eiip$sendClickedSlot(MultiPlayerGameMode gameMode, ItemStack stack, int menuSlot) {
		return HardLock.isInSlot(stack, menuSlot);
	}

	/** Loading a saved toolbar replaces every hotbar slot except the hard-locked ones. */
	@WrapWithCondition(method = "handleHotbarLoadOrSave", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Inventory;setItem(ILnet/minecraft/world/item/ItemStack;)V"))
	private static boolean eiip$loadSlot(Inventory inventory, int slot, ItemStack stack) {
		return !HardLock.holds(inventory, slot);
	}

	@WrapWithCondition(method = "handleHotbarLoadOrSave", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handleCreativeModeItemAdd(Lnet/minecraft/world/item/ItemStack;I)V"))
	private static boolean eiip$sendLoadedSlot(MultiPlayerGameMode gameMode, ItemStack stack, int menuSlot) {
		return HardLock.isInSlot(stack, menuSlot);
	}
}
