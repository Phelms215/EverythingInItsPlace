package phelms.eiip.rules;

import java.util.ArrayList;
import java.util.List;

/** The pointer into the pick order (DESIGN.md 4.2). Lives as long as the world; never saved. */
public final class RoundRobin {
	private List<Integer> order;
	private int next;

	public RoundRobin(List<Integer> order) {
		reset(order);
	}

	/** Back to the first slot: on world join, a profile change or an edited order. */
	public void reset(List<Integer> newOrder) {
		order = List.copyOf(newOrder);
		next = 0;
	}

	/** The pick order starting at the pointer and wrapping around. */
	public List<Integer> fromPointer() {
		List<Integer> rotated = new ArrayList<>(order.subList(next, order.size()));
		rotated.addAll(order.subList(0, next));
		return rotated;
	}

	/** Moves the pointer to the slot after the one just filled. */
	public void advancePast(int slot) {
		int index = order.indexOf(slot);
		if (index >= 0) {
			next = (index + 1) % order.size();
		}
	}
}
