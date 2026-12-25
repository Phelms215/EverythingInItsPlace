package phelms.eiip.rules;

/**
 * An item as the rules see it. {@code equals} must mean "same item and same components",
 * which is how vanilla pick block matches stacks. Filters use only the id and tags.
 */
public interface ItemKey {
	/** Full item id, e.g. {@code minecraft:stone}. */
	String id();

	/** Whether the item is in this tag now; the id has no leading {@code #}. */
	boolean hasTag(String tagId);
}
