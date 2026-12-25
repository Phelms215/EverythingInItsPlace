package phelms.eiip.rules;

/** What a hotbar slot is for (DESIGN.md section 2). Every slot has exactly one. */
public enum Role {
	/** Pick block may put items here. */
	PICK,
	/** Pick block writes here only through a matching filter. */
	FREE,
	/** The mod never moves this slot's item out. */
	SOFT,
	/** Soft lock, plus the player can't drop or move the item out by accident. */
	HARD;

	public boolean isLocked() {
		return this == SOFT || this == HARD;
	}
}
