package phelms.eiip.server;

import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** Reads the shulker boxes a player carries. Changes nothing. */
public final class CarriedBoxes {
	/**
	 * @param slot the inventory slot (0-35) of the box
	 * @param contents a copy of what is in the box
	 * @param index where in the contents the item is
	 */
	public record Found(int slot, NonNullList<ItemStack> contents, int index) {}

	private CarriedBoxes() {}

	/** @param except an inventory slot whose box is not searched, or a negative number */
	public static Optional<Found> find(List<ItemStack> inventory, ItemStack wanted, int except) {
		for (int slot = 0; slot < inventory.size(); slot++) {
			ItemStack box = inventory.get(slot);
			if (slot == except || !isOpenBox(box)) {
				continue;
			}
			NonNullList<ItemStack> contents = contents(box);
			if (!isComplete(contents, box)) {
				continue;
			}
			for (int index = 0; index < contents.size(); index++) {
				if (ItemStack.isSameItemSameComponents(contents.get(index), wanted)) {
					return Optional.of(new Found(slot, contents, index));
				}
			}
		}
		return Optional.empty();
	}

	/** A copy of what is in this box, or empty when it isn't one that can be opened and written back whole. */
	static Optional<NonNullList<ItemStack>> openable(ItemStack box) {
		if (!isOpenBox(box)) {
			return Optional.empty();
		}
		NonNullList<ItemStack> contents = contents(box);
		return contents.size() == ShulkerBoxBlockEntity.CONTAINER_SIZE && isComplete(contents, box)
				? Optional.of(contents) : Optional.empty();
	}

	/** Changing one box of a stack would change them all, and unrolled loot isn't there yet. */
	static boolean isOpenBox(ItemStack stack) {
		return stack.getCount() == 1
				&& stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock
				&& stack.has(DataComponents.CONTAINER)
				&& !stack.has(DataComponents.CONTAINER_LOOT)
				&& !stack.has(DataComponents.LOCK);
	}

	/** A box made by a command can hold more than 27 stacks. All are kept, or writing it back would lose them. */
	private static NonNullList<ItemStack> contents(ItemStack box) {
		ItemContainerContents saved = box.get(DataComponents.CONTAINER);
		NonNullList<ItemStack> contents = NonNullList.withSize(
				Math.max(ShulkerBoxBlockEntity.CONTAINER_SIZE, saved.size()), ItemStack.EMPTY);
		saved.copyInto(contents);
		return contents;
	}

	/** Vanilla reads a stack it doesn't allow, such as 80 stone, as empty. Writing the box back would delete it. */
	private static boolean isComplete(List<ItemStack> contents, ItemStack box) {
		long saved = StreamSupport.stream(box.get(DataComponents.CONTAINER).nonEmptyItems().spliterator(), false).count();
		return contents.stream().filter(stack -> !stack.isEmpty()).count() == saved;
	}
}
