package phelms.eiip.client.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
	/** Tells the server the selected slot now, instead of on the next tick. */
	@Invoker("ensureHasSentCarriedItem")
	void eiip$sendSelectedSlot();
}
