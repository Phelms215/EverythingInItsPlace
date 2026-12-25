package phelms.eiip.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import phelms.eiip.client.marker.ScreenMarkers;

/** Markers go over a slot's item, and under the stack on the cursor and the tooltips. */
@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin {
	@Shadow
	@Final
	private Slot slot;

	@Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
	private void eiip$drawMarker(GuiGraphicsExtractor graphics, CallbackInfo info) {
		if (slot.isActive()) {
			SlotWidget self = (SlotWidget) (Object) this;
			ScreenMarkers.draw(graphics, slot, self.getX() + 1, self.getY() + 1);
		}
	}
}
