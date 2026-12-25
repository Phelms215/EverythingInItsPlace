package phelms.eiip.client.pick;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import phelms.eiip.rules.ItemKey;

/** An item stack as the rules see it: equal when the item and its components are the same. */
public final class StackKey implements ItemKey {
	private final ItemStack stack;

	private StackKey(ItemStack stack) {
		this.stack = stack;
	}

	/** Null for an empty stack, which is how the rules write "nothing here". */
	public static StackKey of(ItemStack stack) {
		return stack == null || stack.isEmpty() ? null : new StackKey(stack);
	}

	/** One key for each stack, in the same order. */
	public static List<ItemKey> of(List<ItemStack> stacks) {
		List<ItemKey> keys = new ArrayList<>();
		for (ItemStack stack : stacks) {
			keys.add(of(stack));
		}
		return keys;
	}

	@Override
	public String id() {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	@Override
	public boolean hasTag(String tagId) {
		return stack.is(TagKey.create(Registries.ITEM, Identifier.parse(tagId)));
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof StackKey key && ItemStack.isSameItemSameComponents(stack, key.stack);
	}

	@Override
	public int hashCode() {
		return ItemStack.hashItemAndComponents(stack);
	}
}
