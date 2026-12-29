package phelms.eiip.server.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import phelms.eiip.server.OpenBoxMenu;

/**
 * Closes an open box while its player still has an inventory. Vanilla closes it after the death drops
 * or after saving, when the item on the cursor could be lost.
 */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@Inject(method = "die", at = @At("HEAD"))
	private void eiip$closeBoxBeforeDying(CallbackInfo callback) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		if (player.containerMenu instanceof OpenBoxMenu) {
			player.closeContainer();
		}
	}

	@Inject(method = "disconnect", at = @At("HEAD"))
	private void eiip$closeBoxBeforeSaving(CallbackInfo callback) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		if (player.containerMenu instanceof OpenBoxMenu) {
			player.doCloseContainer();
		}
	}
}
