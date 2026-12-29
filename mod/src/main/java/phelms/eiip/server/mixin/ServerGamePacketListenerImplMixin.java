package phelms.eiip.server.mixin;

import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import phelms.eiip.server.ServerPart;

/** What a client without the mod sends anyway: its clicks and its picks. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	/** After vanilla's checks of the click, before it does anything. */
	@Inject(method = "handleContainerClick", cancellable = true, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;suppressRemoteUpdates()V"))
	private void eiip$openBox(ServerboundContainerClickPacket packet, CallbackInfo callback) {
		if (ServerPart.open().click(player, packet.slotNum(), packet.buttonNum(), packet.containerInput())) {
			callback.cancel();
		}
	}

	/** Vanilla has already checked the distance and worked out the item. */
	@Inject(method = "tryPickItem", at = @At("HEAD"), cancellable = true)
	private void eiip$pull(ItemStack picked, CallbackInfo callback) {
		if (ServerPart.pullForVanilla(player, picked)) {
			callback.cancel();
		}
	}
}
